package com.agon.app

import com.agon.app.data.Http
import com.agon.app.data.LivePart
import com.agon.app.data.SegmentedDownloader
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import kotlin.random.Random

class SegmentedDownloaderTest {
    private val data = Random(7).nextBytes(12 * 1024 * 1024 + 321)
    private lateinit var server: ServerSocket
    private val pool = Executors.newCachedThreadPool()
    private val open = AtomicInteger()
    private val peak = AtomicInteger()
    private val requests = AtomicInteger()
    private val file = File.createTempFile("download", ".part")
    private var connectionCap = Int.MAX_VALUE
    private var dropEvery = 0
    private var chunkDelay = 1L

    @Before fun start() {
        server = ServerSocket(0, 100, InetAddress.getByName("127.0.0.1"))
        pool.execute {
            while (!server.isClosed) {
                val socket = runCatching { server.accept() }.getOrNull() ?: break
                pool.execute { socket.use(::answer) }
            }
        }
    }

    @After fun stop() {
        server.close()
        pool.shutdownNow()
        file.delete()
    }

    private fun url(path: String) = "http://127.0.0.1:${server.localPort}$path"

    private fun answer(socket: Socket) {
        val reader = socket.getInputStream().bufferedReader()
        val path = reader.readLine()?.split(' ')?.get(1) ?: return
        val headers = generateSequence { reader.readLine()?.takeIf { it.isNotEmpty() } }.associate { it.substringBefore(':').lowercase() to it.substringAfter(':').trim() }
        val out = socket.getOutputStream()
        fun head(status: String, vararg lines: String) =
            out.write((listOf("HTTP/1.1 $status", *lines, "Connection: close").joinToString("\r\n") + "\r\n\r\n").toByteArray())
        if (path == "/hop") return head("302 Found", "Location: /ranged/file.bin", "Content-Length: 0")
        val now = open.incrementAndGet()
        peak.updateAndGet { maxOf(it, now) }
        val n = requests.incrementAndGet()
        try {
            if (now > connectionCap) return head("503 Busy", "Content-Length: 0")
            val range = headers["range"]?.takeIf { path.startsWith("/ranged") }?.removePrefix("bytes=")?.split('-')
            val from = range?.get(0)?.toInt() ?: 0
            val to = range?.get(1)?.toInt() ?: (data.size - 1)
            val length = "Content-Length: ${to - from + 1}"
            if (range != null) head("206 Partial Content", "ETag: \"v1\"", length, "Content-Range: bytes $from-$to/${data.size}") else head("200 OK", length)
            var at = from
            while (at <= to) {
                if (dropEvery > 0 && n % dropEvery == 0 && at - from > 60_000) return
                val c = minOf(32 * 1024, to - at + 1)
                out.write(data, at, c)
                at += c
                Thread.sleep(chunkDelay)
            }
        } catch (_: Exception) {
        } finally {
            open.decrementAndGet()
        }
    }

    private suspend fun download(path: String, connections: Int, live: List<LivePart>? = null): List<LivePart> {
        val d = SegmentedDownloader()
        val probe = d.probe(url(path), emptyMap())
        val parts = live ?: SegmentedDownloader.plan(probe.total, connections, probe.resumable).map { LivePart(it.start, it.end, it.done) }
        d.run(probe, file, parts, connections, 5)
        return parts
    }

    @Test fun parallelPartsRebuildTheFile() = runBlocking {
        val parts = SegmentedDownloader.plan(data.size.toLong(), 8, true).map { LivePart(it.start, it.end, it.done) }
        var busiest = 0
        val watcher = launch { while (true) { busiest = maxOf(busiest, parts.count { it.active }); delay(1) } }
        download("/ranged/file.bin", 8, parts)
        watcher.cancel()
        assertTrue("server saw ${peak.get()} at once", peak.get() >= 5)
        assertTrue("busiest was $busiest", busiest in 5..8)
        assertTrue(parts.size > 8)
        assertArrayEquals(data, file.readBytes())
    }

    @Test fun survivesDroppedConnections() = runBlocking {
        dropEvery = 4
        download("/ranged/file.bin", 6)
        assertArrayEquals(data, file.readBytes())
    }

    @Test fun stepsDownWhenServerCapsConnections() = runBlocking {
        connectionCap = 3
        download("/ranged/file.bin", 16)
        assertArrayEquals(data, file.readBytes())
    }

    @Test fun pausesQuicklyAndResumesFromSavedBytes() = runBlocking {
        chunkDelay = 15
        val parts = SegmentedDownloader.plan(data.size.toLong(), 4, true).map { LivePart(it.start, it.end, it.done) }
        val job = launch { download("/ranged/file.bin", 4, parts) }
        delay(700)
        val t = System.currentTimeMillis()
        job.cancelAndJoin()
        assertTrue(System.currentTimeMillis() - t < 1500)
        val saved = parts.sumOf { it.done.get() }
        assertTrue("saved $saved", saved > 0 && saved < data.size)
        chunkDelay = 0
        download("/ranged/file.bin", 4, parts.map { LivePart(it.start, it.end, it.done.get()) })
        assertArrayEquals(data, file.readBytes())
    }

    @Test fun fallsBackToOneStreamWithoutRanges() = runBlocking {
        val parts = download("/plain/file.bin", 8)
        assertEquals(1, parts.size)
        assertArrayEquals(data, file.readBytes())
    }

    @Test fun followsRedirectsAndNamesFiles() = runBlocking {
        val probe = SegmentedDownloader().probe(url("/hop"), emptyMap())
        assertEquals("file.bin", probe.fileName)
        assertEquals(data.size.toLong(), probe.total)
        assertEquals("na\u00efve plan.pdf", Http.fileName("attachment; filename=\"x.pdf\"; filename*=UTF-8''na%C3%AFve%20plan.pdf", null, "http://a.b/c"))
        assertEquals("get.zip", Http.fileName(null, "application/zip", "http://a.b/get?id=1"))
    }
}
