package com.agon.app.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.EOFException
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.max
import kotlin.math.min

/** Mutable counterpart of [Part] that workers write to while a transfer runs. */
class LivePart(val start: Long, end: Long, done: Long) {
    @Volatile var end: Long = end
    @Volatile var active: Boolean = false
    val done = AtomicLong(done)
    val complete: Boolean get() = end >= 0 && done.get() >= end - start + 1
    fun snapshot() = Part(start, end, done.get())
}

/** Shared speed cap for all connections. Zero means unlimited. */
class RateLimiter {
    @Volatile var bytesPerSecond: Long = 0
        set(value) {
            field = value
            synchronized(this) { nextFree = 0 }
        }
    private var nextFree = 0L

    suspend fun acquire(bytes: Int) {
        val rate = bytesPerSecond
        if (rate <= 0) return
        val wait = synchronized(this) {
            val now = System.nanoTime()
            val at = if (nextFree == 0L) now else max(now, nextFree)
            nextFree = at + bytes * 1_000_000_000L / rate
            at - now
        }
        if (wait > 0) delay(wait / 1_000_000)
    }
}

/**
 * Downloads one file as many small byte ranges. Workers pull the next range from a shared queue, so a slow
 * connection never holds back a large slice of the file.
 */
class SegmentedDownloader(private val limiter: RateLimiter = RateLimiter()) {
    private val dispatcher = Dispatchers.IO.limitedParallelism(200)

    companion object {
        const val MIN_PART = 256L * 1024
        const val MAX_PARTS = 160

        fun plan(total: Long, connections: Int, resumable: Boolean): List<Part> {
            if (total == 0L) return emptyList()
            if (!resumable || total < 0) return listOf(Part(0, if (total > 0) total - 1 else -1))
            val count = min(min(connections * 6, MAX_PARTS).toLong(), max(1L, total / MIN_PART)).toInt()
            val size = total / count
            return List(count) { i -> Part(i * size, if (i == count - 1) total - 1 else (i + 1) * size - 1) }
        }
    }

    suspend fun probe(url: String, headers: Map<String, String>): Probe = withContext(dispatcher) {
        try {
            withConnection(url, headers, "bytes=0-0", null) { Http.readProbe(it, url) }
        } catch (e: HttpStatusException) {
            // Empty files and a few old servers reject the range itself.
            if (e.code != 416) throw e
            withConnection(url, headers, null, null) { Http.readProbe(it, url) }
        }
    }

    suspend fun run(probe: Probe, file: File, parts: List<LivePart>, connections: Int, maxRetries: Int) = withContext(dispatcher) {
        guardStorage {
            RandomAccessFile(file, "rw").use {
                val wanted = max(probe.total, 0)
                if (it.length() != wanted) it.setLength(wanted)
            }
        }
        if (parts.isEmpty()) return@withContext
        if (!probe.resumable) {
            val part = parts.single()
            retrying(part, maxRetries, { false }) { fetchWhole(probe, file, part) }
            return@withContext
        }
        var width = connections
        while (parts.any { !it.complete }) width = max(1, round(probe, file, parts, width, maxRetries))
    }

    /** Runs one pass over the unfinished parts and returns how many workers the server tolerated. */
    private suspend fun round(probe: Probe, file: File, parts: List<LivePart>, width: Int, maxRetries: Int): Int = coroutineScope {
        val queue = ConcurrentLinkedQueue(parts.filterNot { it.complete })
        val count = min(width, queue.size)
        val alive = AtomicInteger(count)
        val dropped = AtomicInteger()
        List(count) {
            launch {
                while (true) {
                    val part = queue.poll() ?: break
                    val finished = retrying(part, maxRetries, { leave(alive) }) { fetchRange(probe, file, part) }
                    if (!finished) {
                        queue.add(part)
                        dropped.incrementAndGet()
                        return@launch
                    }
                }
                alive.decrementAndGet()
            }
        }.joinAll()
        width - dropped.get()
    }

    private fun leave(alive: AtomicInteger): Boolean {
        while (true) {
            val v = alive.get()
            if (v <= 1) return false
            if (alive.compareAndSet(v, v - 1)) return true
        }
    }

    /** Returns false when the server is refusing extra connections and this worker should bow out. */
    private suspend fun retrying(part: LivePart, maxRetries: Int, stepDown: () -> Boolean, block: suspend () -> Unit): Boolean {
        var attempt = 0
        while (true) {
            val before = part.done.get()
            try {
                part.active = true
                block()
                return true
            } catch (e: IOException) {
                currentCoroutineContext().ensureActive()
                if (e is StorageException || e is FileChangedException) throw e
                if (e is HttpStatusException) {
                    if (e.code in setOf(403, 429, 503) && stepDown()) return false
                    if (e.code !in setOf(408, 429) && e.code < 500) throw e
                }
                if (part.done.get() > before) attempt = 0
                if (++attempt > maxRetries) throw e
            } finally {
                part.active = false
            }
            delay(min(15_000L, 500L shl min(attempt, 5)))
        }
    }

    private suspend fun fetchRange(probe: Probe, file: File, part: LivePart) {
        val from = part.start + part.done.get()
        if (from > part.end) return
        withConnection(probe.finalUrl, probe.headers, "bytes=$from-${part.end}", probe.validator) { opened ->
            val c = opened.connection
            val code = c.responseCode
            if (code == 200 || code == 416) throw FileChangedException()
            if (code != 206) throw HttpStatusException(code)
            val reported = c.getHeaderField("Content-Range")?.substringAfter("bytes")?.trim()?.substringBefore('-')?.toLongOrNull()
            if (reported != from) throw IOException("The server sent the wrong range")
            c.inputStream.use { input ->
                guardStorage { RandomAccessFile(file, "rw") }.use { out ->
                    out.seek(from)
                    val buffer = ByteArray(64 * 1024)
                    var remaining = part.end - from + 1
                    while (remaining > 0) {
                        currentCoroutineContext().ensureActive()
                        val n = input.read(buffer, 0, min(chunkSize().toLong(), remaining).toInt())
                        if (n < 0) throw EOFException("Connection closed early")
                        guardStorage { out.write(buffer, 0, n) }
                        part.done.addAndGet(n.toLong())
                        remaining -= n
                        limiter.acquire(n)
                    }
                }
            }
        }
    }

    private suspend fun fetchWhole(probe: Probe, file: File, part: LivePart) {
        part.done.set(0)
        withConnection(probe.finalUrl, probe.headers, null, null) { opened ->
            val code = opened.connection.responseCode
            if (code !in 200..299) throw HttpStatusException(code)
            opened.connection.inputStream.use { input ->
                guardStorage { RandomAccessFile(file, "rw") }.use { out ->
                    guardStorage { out.setLength(0) }
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val n = input.read(buffer, 0, chunkSize())
                        if (n < 0) break
                        guardStorage { out.write(buffer, 0, n) }
                        part.done.addAndGet(n.toLong())
                        limiter.acquire(n)
                    }
                }
            }
            val got = part.done.get()
            if (probe.total >= 0 && got != probe.total) throw EOFException("Connection closed early")
            part.end = got - 1
        }
    }

    private fun chunkSize() = if (limiter.bytesPerSecond > 0) 8 * 1024 else 64 * 1024

    private inline fun <T> guardStorage(block: () -> T): T = try {
        block()
    } catch (e: IOException) {
        throw StorageException("Couldn't write to storage. Check your free space.")
    }

    /** Blocking sockets ignore coroutine cancellation, so a watcher disconnects them the moment we are cancelled. */
    private suspend fun <T> withConnection(
        url: String,
        headers: Map<String, String>,
        range: String?,
        ifRange: String?,
        block: suspend CoroutineScope.(Http.Opened) -> T,
    ): T = coroutineScope {
        val connection = AtomicReference<HttpURLConnection?>()
        val finished = AtomicBoolean(false)
        val watcher = launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                awaitCancellation()
            } finally {
                if (!finished.get()) connection.get()?.disconnect()
            }
        }
        try {
            val opened = Http.open(url, headers, range, ifRange) { connection.set(it) }
            ensureActive()
            val result = block(opened)
            if (range != null && opened.connection.responseCode == 206) finished.set(true)
            result
        } finally {
            watcher.cancel()
        }
    }
}
