package com.agon.app.data

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLDecoder

class HttpStatusException(val code: Int) : IOException("HTTP $code")
class FileChangedException : IOException("The file changed on the server")
class StorageException(message: String) : IOException(message)

data class Probe(
    val finalUrl: String,
    val headers: Map<String, String>,
    val fileName: String,
    val total: Long,
    val resumable: Boolean,
    val validator: String?,
)

object Http {
    const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Mobile Safari/537.36"

    private val extensionsByMime = mapOf(
        "video/mp4" to "mp4", "video/webm" to "webm", "video/x-matroska" to "mkv", "audio/mpeg" to "mp3",
        "audio/mp4" to "m4a", "audio/ogg" to "ogg", "audio/flac" to "flac", "image/jpeg" to "jpg",
        "image/png" to "png", "image/gif" to "gif", "image/webp" to "webp", "application/pdf" to "pdf",
        "application/zip" to "zip", "application/json" to "json", "text/html" to "html", "text/plain" to "txt",
        "application/epub+zip" to "epub", "application/vnd.android.package-archive" to "apk",
        "application/x-7z-compressed" to "7z", "application/gzip" to "gz",
    )

    fun hostOf(url: String): String =
        runCatching { URI(url).host }.getOrNull() ?: url.substringAfter("://").substringBefore('/')

    fun isHttpUrl(text: String): Boolean {
        val t = text.trim()
        if (!t.startsWith("http://", true) && !t.startsWith("https://", true)) return false
        return t.none { it.isWhitespace() } && hostOf(t).isNotBlank()
    }

    fun extractUrls(text: String): List<String> =
        Regex("https?://\\S+", RegexOption.IGNORE_CASE).findAll(text).map { it.value }.filter(::isHttpUrl).distinct().toList()

    class Opened(val connection: HttpURLConnection, val url: String, val headers: Map<String, String>)

    /** Opens [url], following redirects by hand so http/https hops work and credentials never leak to another host. */
    fun open(
        url: String,
        headers: Map<String, String>,
        range: String?,
        ifRange: String?,
        onConnection: (HttpURLConnection) -> Unit,
    ): Opened {
        var current = url
        var currentHeaders = headers
        repeat(12) {
            if (!isHttpUrl(current)) throw IOException("Unsupported address")
            val c = URL(current).openConnection() as HttpURLConnection
            onConnection(c)
            c.instanceFollowRedirects = false
            c.connectTimeout = 15_000
            c.readTimeout = 30_000
            if (currentHeaders.keys.none { it.equals("User-Agent", true) }) c.setRequestProperty("User-Agent", USER_AGENT)
            c.setRequestProperty("Accept", "*/*")
            c.setRequestProperty("Accept-Encoding", "identity")
            currentHeaders.forEach { (k, v) -> c.setRequestProperty(k, v) }
            if (range != null) c.setRequestProperty("Range", range)
            if (range != null && ifRange != null) c.setRequestProperty("If-Range", ifRange)
            val code = c.responseCode
            if (code !in setOf(301, 302, 303, 307, 308)) return Opened(c, current, currentHeaders)
            val location = c.getHeaderField("Location") ?: throw IOException("Redirect without a target")
            c.disconnect()
            val next = URL(URL(current), location).toString()
            val downgraded = current.startsWith("https", true) && !next.startsWith("https", true)
            if (!hostOf(next).equals(hostOf(current), true) || downgraded) {
                currentHeaders = currentHeaders.filterKeys { !it.equals("Cookie", true) && !it.equals("Authorization", true) }
            }
            current = next
        }
        throw IOException("Too many redirects")
    }

    fun readProbe(opened: Opened, originalUrl: String): Probe {
        val c = opened.connection
        val code = c.responseCode
        if (code !in 200..299) throw HttpStatusException(code)
        val rangeTotal = c.getHeaderField("Content-Range")?.substringAfterLast('/')?.trim()?.toLongOrNull()
        val partial = code == 206 && rangeTotal != null
        val total = if (partial) rangeTotal!! else if (code == 206) -1 else c.getHeaderField("Content-Length")?.toLongOrNull() ?: -1
        val etag = c.getHeaderField("ETag")?.takeIf { it.startsWith("\"") }
        return Probe(
            finalUrl = opened.url,
            headers = opened.headers,
            fileName = fileName(c.getHeaderField("Content-Disposition"), c.contentType, opened.url, originalUrl),
            total = total,
            resumable = partial,
            validator = etag ?: c.getHeaderField("Last-Modified"),
        )
    }

    fun fileName(disposition: String?, mime: String?, finalUrl: String, originalUrl: String = finalUrl): String {
        fromDisposition(disposition)?.let { return withExtension(sanitize(it), mime) }
        val names = listOf(finalUrl, originalUrl).map(::nameFromUrl)
        val best = names.firstOrNull { it.contains('.') } ?: names.firstOrNull { it.isNotBlank() } ?: ""
        return withExtension(sanitize(best.ifBlank { hostOf(finalUrl).ifBlank { "download" }.replace('.', '_') }), mime)
    }

    private fun fromDisposition(value: String?): String? {
        if (value == null) return null
        Regex("filename\\*\\s*=\\s*([^']*)'[^']*'([^;]+)", RegexOption.IGNORE_CASE).find(value)?.let { m ->
            runCatching { URLDecoder.decode(m.groupValues[2].trim().trim('"').replace("+", "%2B"), m.groupValues[1].ifBlank { "UTF-8" }) }
                .getOrNull()?.takeIf { it.isNotBlank() }?.let { return it }
        }
        val m = Regex("filename\\s*=\\s*(?:\"([^\"]*)\"|([^;]+))", RegexOption.IGNORE_CASE).find(value) ?: return null
        return m.groupValues[1].ifBlank { m.groupValues[2].trim() }.takeIf { it.isNotBlank() }
    }

    private fun nameFromUrl(url: String): String {
        val segment = url.substringBefore('#').substringBefore('?').substringAfter("://").substringAfter('/', "").trimEnd('/').substringAfterLast('/')
        return runCatching { URLDecoder.decode(segment.replace("+", "%2B"), "UTF-8") }.getOrDefault(segment)
    }

    private fun withExtension(name: String, mime: String?): String {
        val ext = name.substringAfterLast('.', "")
        if (ext.length in 1..5 && ext.all { it.isLetterOrDigit() }) return name
        val guess = extensionsByMime[mime?.substringBefore(';')?.trim()?.lowercase()] ?: return name
        return "$name.$guess"
    }

    fun sanitize(name: String): String {
        val clean = name.map { if (it in "\\/:*?\"<>|" || it.code < 32) '_' else it }.joinToString("").trim().trimStart('.')
        if (clean.isBlank()) return "download"
        if (clean.length <= 120) return clean
        val ext = clean.substringAfterLast('.', "").take(8)
        return if (ext.isEmpty()) clean.take(120) else clean.take(110) + "." + ext
    }
}
