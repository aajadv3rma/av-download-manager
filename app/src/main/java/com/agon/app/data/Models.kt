package com.agon.app.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

@Serializable
enum class DownloadStatus {
    QUEUED, CONNECTING, DOWNLOADING, SAVING, PAUSED, COMPLETED, FAILED;

    val isRunning get() = this == CONNECTING || this == DOWNLOADING || this == SAVING
    val isUnfinished get() = this != COMPLETED
    val canPause get() = this == QUEUED || this == CONNECTING || this == DOWNLOADING
    val canResume get() = this == PAUSED || this == FAILED
}

/** One byte range of a file. [end] is inclusive; -1 means the length is unknown. */
@Serializable
data class Part(val start: Long, val end: Long, val done: Long = 0) {
    val length: Long get() = if (end < 0) -1 else end - start + 1
    val fraction: Float get() = if (length <= 0) 0f else (done.toFloat() / length).coerceIn(0f, 1f)
}

@Serializable
data class DownloadItem(
    val id: String,
    val url: String,
    val fileName: String,
    val nameLocked: Boolean = false,
    val totalBytes: Long = -1,
    val downloadedBytes: Long = 0,
    val status: DownloadStatus = DownloadStatus.QUEUED,
    val parts: List<Part> = emptyList(),
    val resumable: Boolean = false,
    val connections: Int = 8,
    val headers: Map<String, String> = emptyMap(),
    val validator: String? = null,
    val createdAt: Long = 0,
    val completedAt: Long = 0,
    val activeMillis: Long = 0,
    val error: String? = null,
    val savedUri: String? = null,
    val savedLocation: String? = null,
    @Transient val speed: Long = 0,
    @Transient val activeParts: Set<Int> = emptySet(),
    @Transient val history: List<Long> = emptyList(),
) {
    val category: Category get() = Category.of(fileName)
    val progress: Float
        get() = when {
            status == DownloadStatus.COMPLETED -> 1f
            totalBytes > 0 -> (downloadedBytes.toFloat() / totalBytes).coerceIn(0f, 1f)
            else -> 0f
        }
    val etaSeconds: Long
        get() = if (speed > 0 && totalBytes > 0) (totalBytes - downloadedBytes).coerceAtLeast(0) / speed else -1
    val host: String get() = Http.hostOf(url)
}

enum class Category(val label: String, private val extensions: Set<String>) {
    VIDEO("Video", setOf("mp4", "mkv", "webm", "avi", "mov", "m4v", "3gp", "flv", "ts")),
    AUDIO("Audio", setOf("mp3", "m4a", "aac", "flac", "wav", "ogg", "opus")),
    IMAGE("Images", setOf("jpg", "jpeg", "png", "gif", "webp", "svg", "bmp", "heic", "avif")),
    DOCUMENT("Documents", setOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "epub", "csv", "html", "json")),
    APP("Apps", setOf("apk", "xapk", "apks", "exe", "msi", "dmg", "deb")),
    ARCHIVE("Archives", setOf("zip", "rar", "7z", "tar", "gz", "xz", "bz2", "iso", "img")),
    OTHER("Other", emptySet());

    companion object {
        fun of(name: String): Category {
            val ext = name.substringAfterLast('.', "").lowercase()
            return entries.firstOrNull { ext in it.extensions } ?: OTHER
        }
    }
}

@Serializable
data class Store(val items: List<DownloadItem> = emptyList(), val usage: Map<Long, Long> = emptyMap())

enum class ThemeMode(val label: String) { SYSTEM("System"), LIGHT("Light"), DARK("Dark") }

enum class SearchEngine(val label: String, val searchUrl: String) {
    GOOGLE("Google", "https://www.google.com/search?q="),
    DUCKDUCKGO("DuckDuckGo", "https://duckduckgo.com/?q="),
    BING("Bing", "https://www.bing.com/search?q="),
    YAHOO("Yahoo", "https://search.yahoo.com/search?q="),
    ECOSIA("Ecosia", "https://www.ecosia.org/search?q=");
}

data class AppSettings(
    val connections: Int = 8,
    val maxParallel: Int = 3,
    val speedLimitKb: Int = 0,
    val wifiOnly: Boolean = false,
    val autoResume: Boolean = true,
    val retries: Int = 5,
    val notifyOnComplete: Boolean = true,
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val searchEngine: SearchEngine = SearchEngine.GOOGLE,
)

enum class NetworkGate { OPEN, OFFLINE, WAITING_FOR_WIFI }

/** Combined speed of every running download. [tick] makes each sample distinct. */
data class Traffic(val tick: Long = 0, val speed: Long = 0, val history: List<Long> = emptyList())
