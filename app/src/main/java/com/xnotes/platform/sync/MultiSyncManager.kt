package com.xnotes.platform.sync

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import com.xnotes.core.sync.Direction
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

/**
 * Manages multiple simultaneous WebDAV sync accounts alongside the existing Google Drive [SyncEngine].
 *
 * Each account independently tracks its own `selectedPaths` and `syncedPaths`, allowing:
 * - A single note to sync to both Cloud A and Cloud B;
 * - Different notes to sync exclusively to Cloud A or Cloud B;
 * - Independent Push-only, Pull-only, and two-way Sync per account.
 */
object MultiSyncManager {
    private const val MAX_LOG = 80
    private val worker = Executors.newSingleThreadExecutor { r -> Thread(r, "xnotes-webdav").apply { isDaemon = true } }
    private val timer = Executors.newSingleThreadScheduledExecutor { r -> Thread(r, "xnotes-webdav-timer").apply { isDaemon = true } }

    @Volatile
    private var initialized = false
    private lateinit var app: Context
    private lateinit var store: WebDavAccountsStore
    private var rootProvider: () -> Uri? = { null }

    private var autoEnabled = true
    private var fetchAll = false
    private var intervalMinutes = 3
    private var wifiOnly = false
    private val periodicByAccount = mutableMapOf<String, ScheduledFuture<*>>()

    private val _accounts = MutableStateFlow<List<WebDavAccount>>(emptyList())
    val accounts: StateFlow<List<WebDavAccount>> = _accounts.asStateFlow()

    private val _states = MutableStateFlow<Map<String, WebDavAccountState>>(emptyMap())
    val states: StateFlow<Map<String, WebDavAccountState>> = _states.asStateFlow()

    private val recordsByAccount = mutableMapOf<String, MutableMap<String, WebDavFileRecord>>()

    fun init(context: Context, rootUri: () -> Uri?) {
        rootProvider = rootUri
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            app = context.applicationContext
            store = WebDavAccountsStore(app)
            val loaded = store.load()
            _accounts.value = loaded
            val map = LinkedHashMap<String, WebDavAccountState>()
            for (acc in loaded) {
                map[acc.id] = loadAccountState(acc.id)
            }
            _states.value = map
            initialized = true
            scheduleTimer()
        }
    }

    fun configure(autoEnabled: Boolean, fetchAll: Boolean, intervalMinutes: Int, wifiOnly: Boolean) {
        val changed = this.autoEnabled != autoEnabled ||
            this.intervalMinutes != intervalMinutes ||
            this.wifiOnly != wifiOnly ||
            this.fetchAll != fetchAll
        this.autoEnabled = autoEnabled
        this.fetchAll = fetchAll
        this.intervalMinutes = intervalMinutes
        this.wifiOnly = wifiOnly
        if (initialized && changed) scheduleTimer()
    }

    fun addAccount(account: WebDavAccount) {
        if (!initialized) return
        val next = _accounts.value + account
        _accounts.value = next
        store.save(next)
        updateState(account.id) { loadAccountState(account.id) }
        scheduleTimer()
    }

    fun updateAccount(account: WebDavAccount) {
        if (!initialized) return
        val next = _accounts.value.map { if (it.id == account.id) account else it }
        _accounts.value = next
        store.save(next)
        scheduleTimer()
    }

    fun updateAccountSettings(accountId: String, autoEnabled: Boolean, downloadMode: String, intervalMinutes: Int) {
        val acc = _accounts.value.firstOrNull { it.id == accountId } ?: return
        val updated = acc.copy(
            autoEnabled = autoEnabled,
            downloadMode = downloadMode,
            intervalMinutes = intervalMinutes,
        )
        updateAccount(updated)
    }

    fun deleteAccount(accountId: String) {
        if (!initialized) return
        val next = _accounts.value.filterNot { it.id == accountId }
        _accounts.value = next
        store.save(next)
        recordsByAccount.remove(accountId)
        periodicByAccount.remove(accountId)?.cancel(false)
        _states.value = _states.value - accountId
        runCatching { store.accountDir(accountId).deleteRecursively() }
        scheduleTimer()
    }

    fun testAccount(account: WebDavAccount, onResult: (Result<String>) -> Unit) {
        worker.execute {
            val res = WebDavCloud(account).testConnection()
            onResult(res)
        }
    }

    /** Assign a local note path to sync with [accountId] (does not affect other clouds). */
    fun addNote(accountId: String, path: String) {
        if (!initialized) return
        val clean = path.trim().trimStart('/')
        if (clean.isEmpty()) return
        val cur = _states.value[accountId] ?: loadAccountState(accountId)
        if (clean in cur.selectedPaths) return
        val updated = cur.copy(selectedPaths = cur.selectedPaths + clean)
        putState(accountId, updated)
        saveAccountState(accountId, updated)
        val acc = _accounts.value.firstOrNull { it.id == accountId }
        if (acc?.autoEnabled == true) sync(accountId, Direction.SYNC)
    }

    /** Unassign a note from [accountId] only; local file and other clouds stay untouched. */
    fun removeNote(accountId: String, path: String) {
        if (!initialized) return
        val cur = _states.value[accountId] ?: return
        val updated = cur.copy(
            selectedPaths = cur.selectedPaths - path,
            syncedPaths = cur.syncedPaths - path,
        )
        recordsByAccount[accountId]?.remove(path)
        putState(accountId, updated)
        saveAccountState(accountId, updated)
    }

    fun clearLog(accountId: String) {
        if (!initialized) return
        val cur = _states.value[accountId] ?: return
        val updated = cur.copy(log = emptyList())
        putState(accountId, updated)
        saveAccountState(accountId, updated)
    }

    /** Returns true if [path] is synced on Google Drive OR any configured WebDAV account. */
    fun isSyncedAnywhere(path: String): Boolean {
        if (SyncEngine.state.value.synced.contains(path)) return true
        return _states.value.values.any { path in it.syncedPaths }
    }

    fun syncAll(direction: Direction = Direction.SYNC) {
        if (!initialized) return
        for (acc in _accounts.value) {
            if (acc.enabled) sync(acc.id, direction)
        }
    }

    fun sync(accountId: String, direction: Direction = Direction.SYNC) {
        if (!initialized) return
        val account = _accounts.value.firstOrNull { it.id == accountId } ?: return
        if (_states.value[accountId]?.syncing == true) return
        updateState(accountId) { it.copy(syncing = true, error = null) }
        worker.execute {
            runPass(account, direction)
        }
    }

    private fun runPass(account: WebDavAccount, direction: Direction) {
        val id = account.id
        val now = System.currentTimeMillis()
        try {
            if (!networkAllowed()) {
                val msg = if (wifiOnly) "等待 Wi-Fi 连接" else "当前无网络连接"
                updateState(id) { it.copy(syncing = false, error = msg, lastChecked = now) }
                return
            }
            val rootUri = rootProvider()
            if (rootUri == null) {
                updateState(id) { it.copy(syncing = false, error = "未设置笔记根目录", lastChecked = now) }
                return
            }
            val tree = LocalTree(app, rootUri.toString())
            val cloud = WebDavCloud(account)
            cloud.ensureFolderChain(account.cleanRemotePath)

            val localRows = tree.scan().items.filter { !it.folder }.associateBy { it.path }
            val remoteEntries = cloud.list("", recursive = true).filter { !it.isDir }.associateBy { it.path }
            val recs = recordsByAccount.getOrPut(id) { mutableMapOf() }

            val curState = _states.value[id] ?: loadAccountState(id)
            val selected = curState.selectedPaths.toMutableSet()
            val synced = curState.syncedPaths.toMutableSet()
            val newLogs = mutableListOf<WebDavLogEntry>()
            var lastNote = curState.lastUpdatedNote
            var lastAt = curState.lastUpdatedAt

            val doPush = direction == Direction.SYNC || direction == Direction.PUSH
            val doPull = direction == Direction.SYNC || direction == Direction.PULL

            // Consider all explicitly selected local notes, plus any remote notes present if pulling with auto-download.
            val autoDownload = account.downloadMode == "auto"
            val paths = LinkedHashSet<String>().apply {
                addAll(selected)
                if (doPull && autoDownload) addAll(remoteEntries.keys)
            }

            var uploaded = 0
            var downloaded = 0
            for (path in paths) {
                val local = localRows[path]
                val remote = remoteEntries[path]
                val rec = recs[path]

                when {
                    // Local exists, remote missing -> upload if pushing.
                    local != null && remote == null && doPush -> {
                        val tmp = File.createTempFile("wd-up-", ".tmp", app.cacheDir)
                        try {
                            val snap = tree.snapshot(path, tmp) ?: continue
                            val etag = snap.file.inputStream().use { cloud.upload(path, it, snap.size) }
                            recs[path] = WebDavFileRecord(path, snap.size, snap.modified, etag, System.currentTimeMillis())
                            synced.add(path)
                            uploaded++
                            lastNote = path.substringAfterLast('/')
                            lastAt = System.currentTimeMillis()
                            newLogs.add(WebDavLogEntry(lastAt, lastNote, "已上传至 ${account.name}"))
                        } finally {
                            tmp.delete()
                        }
                    }

                    // Remote exists, local missing -> download if pulling.
                    local == null && remote != null && doPull -> {
                        val tmp = File.createTempFile("wd-dn-", ".tmp", app.cacheDir)
                        try {
                            FileOutputStream(tmp).use { cloud.download(path, it) }
                            tree.create(path, tmp) ?: continue
                            val after = tree.scan().items.firstOrNull { !it.folder && it.path == path }
                            recs[path] = WebDavFileRecord(path, after?.size ?: remote.size, after?.modified ?: remote.modifiedMs, remote.etag, remote.modifiedMs)
                            selected.add(path)
                            synced.add(path)
                            downloaded++
                            lastNote = path.substringAfterLast('/')
                            lastAt = System.currentTimeMillis()
                            newLogs.add(WebDavLogEntry(lastAt, lastNote, "已从 ${account.name} 下载"))
                        } finally {
                            tmp.delete()
                        }
                    }

                    // Both exist -> compare timestamps/sizes/etags.
                    local != null && remote != null -> {
                        val localChanged = rec == null || local.size != rec.size || local.modified != rec.localModified
                        val remoteChanged = rec == null || (remote.etag.isNotEmpty() && remote.etag != rec.remoteEtag) ||
                            (remote.etag.isEmpty() && remote.modifiedMs > rec.remoteModified)

                        val shouldPush = doPush && (
                            direction == Direction.PUSH ||
                                (localChanged && !remoteChanged) ||
                                (localChanged && remoteChanged && local.modified >= remote.modifiedMs)
                            )
                        val shouldPull = doPull && !shouldPush && (
                            direction == Direction.PULL ||
                                (remoteChanged && !localChanged) ||
                                (localChanged && remoteChanged && remote.modifiedMs > local.modified)
                            )

                        if (shouldPush) {
                            val tmp = File.createTempFile("wd-up-", ".tmp", app.cacheDir)
                            try {
                                val snap = tree.snapshot(path, tmp) ?: continue
                                val etag = snap.file.inputStream().use { cloud.upload(path, it, snap.size) }
                                recs[path] = WebDavFileRecord(path, snap.size, snap.modified, etag, System.currentTimeMillis())
                                synced.add(path)
                                uploaded++
                                lastNote = path.substringAfterLast('/')
                                lastAt = System.currentTimeMillis()
                                newLogs.add(WebDavLogEntry(lastAt, lastNote, "已推送更新"))
                            } finally {
                                tmp.delete()
                            }
                        } else if (shouldPull) {
                            val tmp = File.createTempFile("wd-dn-", ".tmp", app.cacheDir)
                            try {
                                FileOutputStream(tmp).use { cloud.download(path, it) }
                                if (!tree.overwrite(path, tmp)) continue
                                recs[path] = WebDavFileRecord(path, remote.size, System.currentTimeMillis(), remote.etag, remote.modifiedMs)
                                synced.add(path)
                                downloaded++
                                lastNote = path.substringAfterLast('/')
                                lastAt = System.currentTimeMillis()
                                newLogs.add(WebDavLogEntry(lastAt, lastNote, "已拉取更新"))
                            } finally {
                                tmp.delete()
                            }
                        } else {
                            synced.add(path)
                        }
                    }
                }
            }

            if (uploaded == 0 && downloaded == 0 && direction != Direction.SYNC) {
                newLogs.add(WebDavLogEntry(System.currentTimeMillis(), "", "无变更"))
            }
            val mergedLog = (newLogs.asReversed() + curState.log).take(MAX_LOG)
            val nextAt = nextCheckTime(account)
            val updated = curState.copy(
                syncing = false,
                lastChecked = System.currentTimeMillis(),
                nextCheck = nextAt,
                lastUpdatedNote = lastNote,
                lastUpdatedAt = lastAt,
                error = null,
                selectedPaths = selected,
                syncedPaths = synced,
                log = mergedLog,
            )
            putState(id, updated)
            saveAccountState(id, updated)
        } catch (e: Exception) {
            val curState = _states.value[id] ?: loadAccountState(id)
            val errMsg = e.message ?: e.javaClass.simpleName
            val errEntry = WebDavLogEntry(System.currentTimeMillis(), "", "同步失败: $errMsg", error = true)
            val updated = curState.copy(
                syncing = false,
                lastChecked = System.currentTimeMillis(),
                nextCheck = nextCheckTime(account),
                error = errMsg,
                log = (listOf(errEntry) + curState.log).take(MAX_LOG),
            )
            putState(id, updated)
            saveAccountState(id, updated)
        }
    }

    private fun networkAllowed(): Boolean {
        val cm = app.getSystemService(ConnectivityManager::class.java) ?: return true
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) return false
        if (wifiOnly && !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)) return false
        return true
    }

    private fun nextCheckTime(acc: WebDavAccount): Long =
        if (acc.enabled && acc.autoEnabled && acc.intervalMinutes > 0) {
            System.currentTimeMillis() + acc.intervalMinutes * 60_000L
        } else 0L

    private fun scheduleTimer() {
        periodicByAccount.values.forEach { it.cancel(false) }
        periodicByAccount.clear()
        val updated = _states.value.toMutableMap()
        for (acc in _accounts.value) {
            val cur = updated[acc.id] ?: WebDavAccountState(acc.id)
            if (acc.enabled && acc.autoEnabled && acc.intervalMinutes > 0) {
                val ms = acc.intervalMinutes * 60_000L
                val nextAt = System.currentTimeMillis() + ms
                updated[acc.id] = cur.copy(nextCheck = nextAt)
                val future = timer.scheduleAtFixedRate(
                    {
                        val live = _accounts.value.firstOrNull { it.id == acc.id }
                        if (live != null && live.enabled && live.autoEnabled) sync(acc.id, Direction.SYNC)
                    },
                    ms,
                    ms,
                    TimeUnit.MILLISECONDS,
                )
                periodicByAccount[acc.id] = future
            } else {
                updated[acc.id] = cur.copy(nextCheck = 0L)
            }
        }
        _states.value = updated
    }

    private fun updateState(accountId: String, transform: (WebDavAccountState) -> WebDavAccountState) {
        val cur = _states.value[accountId] ?: WebDavAccountState(accountId)
        putState(accountId, transform(cur))
    }

    private fun putState(accountId: String, state: WebDavAccountState) {
        _states.value = _states.value + (accountId to state)
    }

    private fun loadAccountState(accountId: String): WebDavAccountState {
        val file = File(store.accountDir(accountId), "state.json")
        if (!file.exists()) return WebDavAccountState(accountId)
        return runCatching {
            val o = JSONObject(file.readText())
            val selected = o.optJSONArray("selected")?.let { a ->
                (0 until a.length()).mapNotNull { a.optString(it).takeIf(String::isNotEmpty) }.toSet()
            }.orEmpty()
            val synced = o.optJSONArray("synced")?.let { a ->
                (0 until a.length()).mapNotNull { a.optString(it).takeIf(String::isNotEmpty) }.toSet()
            }.orEmpty()
            val recMap = mutableMapOf<String, WebDavFileRecord>()
            o.optJSONArray("records")?.let { a ->
                for (i in 0 until a.length()) {
                    val r = a.optJSONObject(i) ?: continue
                    val p = r.optString("path", "").ifEmpty { continue }
                    recMap[p] = WebDavFileRecord(
                        path = p,
                        size = r.optLong("size", 0L),
                        localModified = r.optLong("local_modified", 0L),
                        remoteEtag = r.optString("etag", ""),
                        remoteModified = r.optLong("remote_modified", 0L),
                    )
                }
            }
            recordsByAccount[accountId] = recMap
            val logs = o.optJSONArray("log")?.let { a ->
                (0 until a.length()).mapNotNull { i ->
                    val l = a.optJSONObject(i) ?: return@mapNotNull null
                    WebDavLogEntry(
                        timeMs = l.optLong("time", 0L),
                        note = l.optString("note", ""),
                        summary = l.optString("summary", ""),
                        error = l.optBoolean("error", false),
                    )
                }
            }.orEmpty()
            WebDavAccountState(
                accountId = accountId,
                lastChecked = o.optLong("last_checked", 0L),
                lastUpdatedNote = o.optString("last_updated_note", ""),
                lastUpdatedAt = o.optLong("last_updated_at", 0L),
                selectedPaths = selected,
                syncedPaths = synced,
                log = logs,
            )
        }.getOrDefault(WebDavAccountState(accountId))
    }

    private fun saveAccountState(accountId: String, st: WebDavAccountState) {
        val dir = store.accountDir(accountId)
        val file = File(dir, "state.json")
        val tmp = File(dir, "state.json.tmp")
        val o = JSONObject()
            .put("last_checked", st.lastChecked)
            .put("last_updated_note", st.lastUpdatedNote)
            .put("last_updated_at", st.lastUpdatedAt)
            .put("selected", JSONArray().apply { st.selectedPaths.forEach(::put) })
            .put("synced", JSONArray().apply { st.syncedPaths.forEach(::put) })
            .put("records", JSONArray().apply {
                recordsByAccount[accountId]?.values?.forEach { r ->
                    put(
                        JSONObject()
                            .put("path", r.path)
                            .put("size", r.size)
                            .put("local_modified", r.localModified)
                            .put("etag", r.remoteEtag)
                            .put("remote_modified", r.remoteModified),
                    )
                }
            })
            .put("log", JSONArray().apply {
                st.log.forEach { l ->
                    put(
                        JSONObject()
                            .put("time", l.timeMs)
                            .put("note", l.note)
                            .put("summary", l.summary)
                            .put("error", l.error),
                    )
                }
            })
        runCatching {
            tmp.writeText(o.toString())
            tmp.renameTo(file)
        }
    }
}
