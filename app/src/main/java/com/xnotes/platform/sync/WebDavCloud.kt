package com.xnotes.platform.sync

import android.util.Base64
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLDecoder
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/**
 * Minimal, dependency-free WebDAV client over [HttpURLConnection] with Basic Auth.
 * Supports PROPFIND (Depth 0/1), MKCOL, PUT, GET, DELETE, and HEAD across
 * Nutstore (坚果云), InfiniCLOUD, Koofr, AList, Nextcloud, and NAS servers.
 */
class WebDavCloud(private val account: WebDavAccount) {
    data class RemoteEntry(
        val path: String,
        val isDir: Boolean,
        val size: Long,
        val modifiedMs: Long,
        val etag: String,
    )

    private val authHeader: String? = run {
        if (account.username.isEmpty() && account.password.isEmpty()) null
        else {
            val raw = "${account.username}:${account.password}".toByteArray(Charsets.UTF_8)
            "Basic " + Base64.encodeToString(raw, Base64.NO_WRAP)
        }
    }

    private val rootUrl: String
        get() {
            val base = account.cleanServerUrl
            val rel = account.cleanRemotePath
            return if (rel.isEmpty()) "$base/" else "$base/${encodePath(rel)}/"
        }

    fun urlFor(relativePath: String): String {
        val clean = relativePath.trim().trim('/')
        return if (clean.isEmpty()) rootUrl else rootUrl + encodePath(clean)
    }

    private fun encodePath(path: String): String =
        path.split('/').filter { it.isNotEmpty() }.joinToString("/") { seg ->
            URLEncoder.encode(seg, "UTF-8").replace("+", "%20")
        }

    private fun open(urlStr: String, method: String, timeoutMs: Int = 20_000): HttpURLConnection {
        val conn = URL(urlStr).openConnection() as HttpURLConnection
        conn.connectTimeout = timeoutMs
        conn.readTimeout = timeoutMs
        conn.instanceFollowRedirects = true
        conn.useCaches = false
        authHeader?.let { conn.setRequestProperty("Authorization", it) }
        setHttpMethod(conn, method)
        return conn
    }

    /**
     * Standard JDK HttpURLConnection rejects WebDAV verbs like PROPFIND and MKCOL.
     * Setting the internal `method` field via reflection works cleanly on Android 8–16 with zero extra deps.
     */
    private fun setHttpMethod(conn: HttpURLConnection, method: String) {
        if (method in STANDARD_METHODS) {
            conn.requestMethod = method
            return
        }
        try {
            conn.requestMethod = method
        } catch (_: Exception) {
            var cls: Class<*>? = conn.javaClass
            while (cls != null) {
                try {
                    val f = cls.getDeclaredField("method")
                    f.isAccessible = true
                    f.set(conn, method)
                    break
                } catch (_: NoSuchFieldException) {
                    cls = cls.superclass
                }
            }
            // Some Android OkHttp-backed HttpURLConnectionImpl wrappers delegate to an inner connection.
            try {
                val delegateField = conn.javaClass.getDeclaredField("delegate")
                delegateField.isAccessible = true
                val delegate = delegateField.get(conn) as? HttpURLConnection
                if (delegate != null && delegate !== conn) {
                    setHttpMethod(delegate, method)
                }
            } catch (_: Exception) {
            }
        }
    }

    /** Verify connectivity & credentials against the configured server/folder. */
    fun testConnection(): Result<String> = runCatching {
        ensureFolderChain(account.cleanRemotePath)
        val conn = open(rootUrl, "PROPFIND", timeoutMs = 12_000)
        conn.setRequestProperty("Depth", "0")
        conn.setRequestProperty("Content-Type", "application/xml; charset=utf-8")
        conn.doOutput = true
        try {
            conn.outputStream.use { it.write(PROPFIND_BODY) }
            val code = conn.responseCode
            when (code) {
                in 200..299 -> "OK ($code)"
                401 -> error("认证失败 (401)：请检查用户名与应用密码")
                403 -> error("无权访问 (403)：请检查目录权限")
                404 -> error("目录不存在 (404)：$rootUrl")
                else -> error("服务器返回异常状态码: $code")
            }
        } finally {
            conn.disconnect()
        }
    }

    /** Ensure every directory segment in [relativeDir] exists on the server. */
    fun ensureFolderChain(relativeDir: String) {
        val parts = relativeDir.trim().trim('/').split('/').filter { it.isNotEmpty() }
        var cur = account.cleanServerUrl
        for (p in parts) {
            cur = "$cur/${encodePath(p)}"
            mkcol("$cur/")
        }
    }

    fun ensureParentFolders(relativeFilePath: String) {
        val clean = relativeFilePath.trim().trim('/')
        val idx = clean.lastIndexOf('/')
        if (idx <= 0) {
            ensureFolderChain(account.cleanRemotePath)
            return
        }
        val parentRel = if (account.cleanRemotePath.isEmpty()) clean.substring(0, idx)
        else "${account.cleanRemotePath}/${clean.substring(0, idx)}"
        ensureFolderChain(parentRel)
    }

    private fun mkcol(urlStr: String) {
        val conn = open(urlStr, "MKCOL", timeoutMs = 15_000)
        try {
            val code = conn.responseCode
            // 201 created, 405 already exists, 301/302 redirect/exists, 409 parent missing
            if (code == 401) error("WebDAV auth failed (401)")
            if (code == 403) error("WebDAV forbidden (403)")
        } finally {
            conn.disconnect()
        }
    }

    /** List entries inside [relativeDir] (non-recursive by default for speed; set [recursive] = true for full scan). */
    fun list(relativeDir: String = "", recursive: Boolean = true): List<RemoteEntry> {
        val result = ArrayList<RemoteEntry>()
        val seenDirs = HashSet<String>()
        val cleanRoot = relativeDir.trim().trim('/')
        listInto(cleanRoot, recursive, result, seenDirs)
        return result
    }

    private fun listInto(
        relDir: String,
        recursive: Boolean,
        out: MutableList<RemoteEntry>,
        seenDirs: MutableSet<String>,
    ) {
        if (!seenDirs.add(relDir)) return
        val targetUrl = if (relDir.isEmpty()) rootUrl else urlFor(relDir).trimEnd('/') + "/"
        val conn = open(targetUrl, "PROPFIND", timeoutMs = 20_000)
        conn.setRequestProperty("Depth", "1")
        conn.setRequestProperty("Content-Type", "application/xml; charset=utf-8")
        conn.doOutput = true
        val xmlBytes = try {
            conn.outputStream.use { it.write(PROPFIND_BODY) }
            val code = conn.responseCode
            if (code == 404) return
            if (code == 401) error("WebDAV auth failed (401)")
            if (code !in 200..299) error("PROPFIND failed ($code)")
            conn.inputStream.use { it.readBytes() }
        } finally {
            conn.disconnect()
        }
        val basePathDecoded = decodedPathOf(rootUrl).trimEnd('/')
        val curDirDecoded = decodedPathOf(targetUrl).trimEnd('/')
        val entries = parsePropfind(xmlBytes.inputStream(), basePathDecoded, curDirDecoded)
        for (e in entries) {
            out.add(e)
            if (recursive && e.isDir) {
                listInto(e.path, true, out, seenDirs)
            }
        }
    }

    private fun decodedPathOf(urlStr: String): String = runCatching {
        URLDecoder.decode(URI(urlStr).rawPath ?: "", "UTF-8")
    }.getOrDefault("")

    private fun parsePropfind(
        stream: InputStream,
        basePathDecoded: String,
        curDirDecoded: String,
    ): List<RemoteEntry> {
        val list = ArrayList<RemoteEntry>()
        val parser = XmlPullParserFactory.newInstance().apply { isNamespaceAware = true }.newPullParser()
        parser.setInput(stream, "UTF-8")
        var inResponse = false
        var href = ""
        var isDir = false
        var size = 0L
        var modified = 0L
        var etag = ""
        var currentTag = ""

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    val name = parser.name.lowercase(Locale.ROOT)
                    currentTag = name
                    when (name) {
                        "response" -> {
                            inResponse = true
                            href = ""
                            isDir = false
                            size = 0L
                            modified = 0L
                            etag = ""
                        }
                        "collection" -> if (inResponse) isDir = true
                    }
                }
                XmlPullParser.TEXT -> {
                    if (inResponse) {
                        val txt = parser.text.orEmpty().trim()
                        if (txt.isNotEmpty()) {
                            when (currentTag) {
                                "href" -> href += txt
                                "getcontentlength" -> size = txt.toLongOrNull() ?: size
                                "getetag" -> etag = txt.trim('"')
                                "getlastmodified" -> modified = parseHttpDate(txt)
                            }
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    val name = parser.name.lowercase(Locale.ROOT)
                    if (name == currentTag) currentTag = ""
                    if (name == "response" && inResponse) {
                        inResponse = false
                        val decoded = runCatching {
                            val raw = if (href.startsWith("http://") || href.startsWith("https://")) {
                                URI(href).rawPath ?: ""
                            } else href
                            URLDecoder.decode(raw, "UTF-8")
                        }.getOrDefault("").trimEnd('/')
                        if (decoded.isNotEmpty() && !decoded.equals(curDirDecoded, ignoreCase = true)) {
                            val rel = if (basePathDecoded.isNotEmpty() && decoded.startsWith(basePathDecoded)) {
                                decoded.removePrefix(basePathDecoded).trimStart('/')
                            } else {
                                decoded.trimStart('/')
                            }
                            if (rel.isNotEmpty()) {
                                list.add(RemoteEntry(rel, isDir, size, modified, etag))
                            }
                        }
                    }
                }
            }
            event = parser.next()
        }
        return list
    }

    fun upload(relativePath: String, stream: InputStream, contentLength: Long): String {
        ensureParentFolders(relativePath)
        val conn = open(urlFor(relativePath), "PUT", timeoutMs = 60_000)
        conn.doOutput = true
        if (contentLength >= 0) conn.setFixedLengthStreamingMode(contentLength)
        conn.setRequestProperty("Content-Type", "application/octet-stream")
        try {
            conn.outputStream.use { out -> stream.copyTo(out, bufferSize = 32 * 1024) }
            val code = conn.responseCode
            if (code == 401) error("WebDAV auth failed (401)")
            if (code == 507) error("WebDAV storage full (507)")
            if (code !in 200..299) error("PUT failed ($code)")
            return conn.getHeaderField("ETag")?.trim('"').orEmpty()
        } finally {
            conn.disconnect()
        }
    }

    fun download(relativePath: String, out: OutputStream) {
        val conn = open(urlFor(relativePath), "GET", timeoutMs = 60_000)
        try {
            val code = conn.responseCode
            if (code == 401) error("WebDAV auth failed (401)")
            if (code == 404) error("Remote file not found (404)")
            if (code !in 200..299) error("GET failed ($code)")
            conn.inputStream.use { input -> input.copyTo(out, bufferSize = 32 * 1024) }
        } finally {
            conn.disconnect()
        }
    }

    fun delete(relativePath: String) {
        val conn = open(urlFor(relativePath), "DELETE", timeoutMs = 15_000)
        try {
            val code = conn.responseCode
            if (code == 404) return
            if (code == 401) error("WebDAV auth failed (401)")
            if (code !in 200..299) error("DELETE failed ($code)")
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        private val STANDARD_METHODS = setOf("GET", "POST", "HEAD", "OPTIONS", "PUT", "DELETE", "TRACE")
        private val PROPFIND_BODY = """
            <?xml version="1.0" encoding="utf-8"?>
            <D:propfind xmlns:D="DAV:">
              <D:prop>
                <D:resourcetype/>
                <D:getcontentlength/>
                <D:getlastmodified/>
                <D:getetag/>
              </D:prop>
            </D:propfind>
        """.trimIndent().toByteArray(Charsets.UTF_8)

        private fun parseHttpDate(value: String): Long {
            val formats = arrayOf(
                "EEE, dd MMM yyyy HH:mm:ss zzz",
                "EEEE, dd-MMM-yy HH:mm:ss zzz",
                "EEE MMM d HH:mm:ss yyyy",
            )
            for (fmt in formats) {
                runCatching {
                    val sdf = SimpleDateFormat(fmt, Locale.US)
                    sdf.timeZone = TimeZone.getTimeZone("GMT")
                    return sdf.parse(value)?.time ?: 0L
                }
            }
            return 0L
        }
    }
}
