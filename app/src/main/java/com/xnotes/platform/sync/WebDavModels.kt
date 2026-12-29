package com.xnotes.platform.sync

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/**
 * A user-configured generic WebDAV cloud account (e.g. Nutstore/坚果云, InfiniCLOUD, Koofr, AList, NAS).
 * Stored in `noBackupFilesDir/sync/webdav_accounts.json` so credentials stay out of settings backups.
 */
data class WebDavAccount(
    val id: String = UUID.randomUUID().toString().take(12),
    val name: String,
    val serverUrl: String,
    val username: String,
    val password: String,
    val remotePath: String = "xnotes",
    val enabled: Boolean = true,
    val autoEnabled: Boolean = true,
    val downloadMode: String = "open",
    val intervalMinutes: Int = 3,
) {
    /** Normalized base URL without trailing slash. */
    val cleanServerUrl: String
        get() = serverUrl.trim().trimEnd('/')

    /** Normalized relative remote directory without leading or trailing slash. */
    val cleanRemotePath: String
        get() = remotePath.trim().trim('/')

    companion object {
        data class Preset(val label: String, val serverUrl: String, val remotePath: String)

        val PRESETS = listOf(
            Preset("坚果云", "https://dav.jianguoyun.com/dav/", "xnotes"),
            Preset("InfiniCLOUD", "https://teracloud.jp/dav/", "xnotes"),
            Preset("Koofr", "https://app.koofr.net/dav/Koofr/", "xnotes"),
        )
    }
}

data class WebDavLogEntry(
    val timeMs: Long,
    val note: String,
    val summary: String,
    val error: Boolean = false,
)

data class WebDavFileRecord(
    val path: String,
    val size: Long,
    val localModified: Long,
    val remoteEtag: String = "",
    val remoteModified: Long = 0L,
)

data class WebDavAccountState(
    val accountId: String,
    val syncing: Boolean = false,
    val lastChecked: Long = 0L,
    val nextCheck: Long = 0L,
    val lastUpdatedNote: String = "",
    val lastUpdatedAt: Long = 0L,
    val error: String? = null,
    val selectedPaths: Set<String> = emptySet(),
    val syncedPaths: Set<String> = emptySet(),
    val log: List<WebDavLogEntry> = emptyList(),
)

internal class WebDavAccountsStore(context: Context) {
    private val dir = File(context.noBackupFilesDir, "sync").apply { mkdirs() }
    private val file = File(dir, "webdav_accounts.json")

    fun load(): List<WebDavAccount> = runCatching {
        if (!file.exists()) return emptyList()
        val arr = JSONArray(file.readText())
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val name = o.optString("name", "").trim()
            val url = o.optString("server_url", "").trim()
            if (name.isEmpty() || url.isEmpty()) return@mapNotNull null
            WebDavAccount(
                id = o.optString("id", UUID.randomUUID().toString().take(12)),
                name = name,
                serverUrl = url,
                username = o.optString("username", ""),
                password = o.optString("password", ""),
                remotePath = o.optString("remote_path", "xnotes"),
                enabled = o.optBoolean("enabled", true),
                autoEnabled = o.optBoolean("auto_enabled", true),
                downloadMode = o.optString("download_mode", "open").takeIf { it == "open" || it == "auto" } ?: "open",
                intervalMinutes = o.optInt("interval_minutes", 3),
            )
        }
    }.getOrDefault(emptyList())

    fun save(accounts: List<WebDavAccount>) {
        val arr = JSONArray()
        for (a in accounts) {
            arr.put(
                JSONObject()
                    .put("id", a.id)
                    .put("name", a.name)
                    .put("server_url", a.serverUrl)
                    .put("username", a.username)
                    .put("password", a.password)
                    .put("remote_path", a.remotePath)
                    .put("enabled", a.enabled)
                    .put("auto_enabled", a.autoEnabled)
                    .put("download_mode", a.downloadMode)
                    .put("interval_minutes", a.intervalMinutes),
            )
        }
        val tmp = File(dir, "webdav_accounts.json.tmp")
        tmp.writeText(arr.toString())
        tmp.renameTo(file)
    }

    fun accountDir(accountId: String): File = File(dir, "webdav/$accountId").apply { mkdirs() }
}
