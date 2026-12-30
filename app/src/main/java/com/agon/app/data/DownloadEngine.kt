package com.agon.app.data

import android.annotation.SuppressLint
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.util.AtomicFile
import com.agon.app.service.DownloadService
import com.agon.app.ui.formatBytes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.sample
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import java.io.File
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong
import javax.net.ssl.SSLException

/** Owns the queue: schedules downloads, publishes progress, and persists everything needed to resume. */
@SuppressLint("StaticFieldLeak")
object DownloadEngine {
    private lateinit var context: Context
    lateinit var settingsStore: SettingsStore
        private set
    lateinit var exporter: FileExporter
        private set
    private lateinit var storeFile: AtomicFile
    private lateinit var partsDir: File

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val limiter = RateLimiter()
    private val downloader = SegmentedDownloader(limiter)
    private val json = Json { ignoreUnknownKeys = true }
    private val lock = Any()
    private val jobs = HashMap<String, Job>()

    private val _items = MutableStateFlow<List<DownloadItem>>(emptyList())
    val items: StateFlow<List<DownloadItem>> = _items.asStateFlow()
    private val _usage = MutableStateFlow<Map<Long, Long>>(emptyMap())
    val usage: StateFlow<Map<Long, Long>> = _usage.asStateFlow()
    private val _loaded = MutableStateFlow(false)
    val loaded: StateFlow<Boolean> = _loaded.asStateFlow()
    private val _settings = MutableStateFlow(AppSettings())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()
    private val _traffic = MutableStateFlow(Traffic())
    val traffic: StateFlow<Traffic> = _traffic.asStateFlow()
    private val _gate = MutableStateFlow(NetworkGate.OPEN)
    val gate: StateFlow<NetworkGate> = _gate.asStateFlow()

    fun init(app: Context) {
        context = app.applicationContext
        settingsStore = SettingsStore(context)
        exporter = FileExporter(context)
        storeFile = AtomicFile(File(context.filesDir, "downloads.json"))
        partsDir = File(context.getExternalFilesDir(null) ?: context.filesDir, "parts").apply { mkdirs() }
        scope.launch(Dispatchers.IO) {
            val first = settingsStore.flow.first()
            _settings.value = first
            limiter.bytesPerSecond = first.speedLimitKb * 1024L
            load(first.autoResume)
            watchNetwork()
            launch { settingsStore.flow.collect(::applySettings) }
            launch { persist() }
            launch { sampleTraffic() }
        }
    }

    private fun load(autoResume: Boolean) {
        val store = runCatching { json.decodeFromString<Store>(storeFile.readFully().decodeToString()) }.getOrDefault(Store())
        val restored = store.items.map {
            if (it.status.isRunning || it.status == DownloadStatus.QUEUED) {
                it.copy(status = if (autoResume) DownloadStatus.QUEUED else DownloadStatus.PAUSED)
            } else it
        }
        _items.update { current -> current + restored }
        _usage.value = store.usage
        val known = _items.value.filter { it.status.isUnfinished }.map { "${it.id}.part" }.toSet()
        partsDir.listFiles()?.filter { it.name !in known }?.forEach { it.delete() }
        _loaded.value = true
    }

    private fun applySettings(s: AppSettings) {
        _settings.value = s
        val rate = s.speedLimitKb * 1024L
        if (limiter.bytesPerSecond != rate) limiter.bytesPerSecond = rate
        refreshGate()
        pump()
    }

    @OptIn(FlowPreview::class)
    private suspend fun persist() {
        combine(_items, _usage) { i, u -> Store(i, u) }.sample(1_000).collect { store ->
            runCatching {
                val bytes = json.encodeToString(Store.serializer(), store).encodeToByteArray()
                val out = storeFile.startWrite()
                try {
                    out.write(bytes)
                    storeFile.finishWrite(out)
                } catch (e: Exception) {
                    storeFile.failWrite(out)
                }
            }
        }
    }

    private suspend fun sampleTraffic() {
        while (true) {
            delay(500)
            val running = _items.value.any { it.status.isRunning }
            val t = _traffic.value
            if (!running && t.speed == 0L && t.history.isEmpty()) continue
            if (!running) {
                _traffic.value = Traffic(t.tick + 1)
                continue
            }
            val speed = _items.value.sumOf { it.speed }
            _traffic.value = Traffic(t.tick + 1, speed, (t.history + speed).takeLast(60))
        }
    }

    // ---- Network -------------------------------------------------------------------------------------------------

    @Volatile private var online = true
    @Volatile private var onWifi = true

    private fun watchNetwork() {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return
        readCapabilities(cm.activeNetwork?.let(cm::getNetworkCapabilities))
        runCatching {
            cm.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) = readCapabilities(caps)
                override fun onLost(network: Network) = readCapabilities(null)
            })
        }
    }

    private fun readCapabilities(caps: NetworkCapabilities?) {
        online = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        onWifi = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true || caps?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true
        refreshGate()
    }

    private fun refreshGate() {
        val next = when {
            !online -> NetworkGate.OFFLINE
            _settings.value.wifiOnly && !onWifi -> NetworkGate.WAITING_FOR_WIFI
            else -> NetworkGate.OPEN
        }
        if (next == _gate.value) return
        _gate.value = next
        if (next == NetworkGate.OPEN) pump() else requeueRunning()
    }

    private fun requeueRunning() = synchronized(lock) {
        jobs.toMap().forEach { (id, job) ->
            if (find(id)?.status != DownloadStatus.SAVING) {
                change(id) { if (it.status.isRunning) it.copy(status = DownloadStatus.QUEUED, speed = 0, activeParts = emptySet()) else it }
                job.cancel()
            }
        }
    }

    // ---- Public actions ------------------------------------------------------------------------------------------

    fun find(id: String) = _items.value.firstOrNull { it.id == id }

    suspend fun probe(url: String, headers: Map<String, String>) = downloader.probe(url, headers)

    fun add(url: String, name: String?, headers: Map<String, String>, connections: Int, startNow: Boolean) {
        val item = DownloadItem(
            id = UUID.randomUUID().toString(),
            url = url,
            fileName = name?.takeIf { it.isNotBlank() }?.let(Http::sanitize) ?: Http.fileName(null, null, url),
            nameLocked = !name.isNullOrBlank(),
            status = if (startNow) DownloadStatus.QUEUED else DownloadStatus.PAUSED,
            connections = connections,
            headers = headers,
            createdAt = System.currentTimeMillis(),
        )
        _items.update { listOf(item) + it }
        pump()
    }

    fun pause(id: String) {
        synchronized(lock) {
            if (find(id)?.status?.canPause != true) return
            change(id) { it.copy(status = DownloadStatus.PAUSED, speed = 0, activeParts = emptySet()) }
            jobs[id]?.cancel()
        }
    }

    fun resume(id: String) {
        change(id) { if (it.status.canResume) it.copy(status = DownloadStatus.QUEUED, error = null) else it }
        pump()
    }

    fun pauseAll() = _items.value.forEach { if (it.status.canPause) pause(it.id) }
    fun resumeAll() = _items.value.forEach { if (it.status.canResume) resume(it.id) }

    fun remove(id: String, deleteFile: Boolean) {
        val item = find(id) ?: return
        val job = synchronized(lock) {
            _items.update { list -> list.filterNot { it.id == id } }
            jobs[id]?.also { it.cancel() }
        }
        scope.launch(Dispatchers.IO) {
            job?.join()
            partFile(id).delete()
            if (deleteFile) item.savedUri?.let(exporter::delete)
        }
    }

    fun restart(id: String) {
        val job = synchronized(lock) {
            change(id) { it.copy(status = DownloadStatus.PAUSED, speed = 0, activeParts = emptySet()) }
            jobs[id]?.also { it.cancel() }
        }
        scope.launch(Dispatchers.IO) {
            job?.join()
            partFile(id).delete()
            change(id) {
                it.copy(
                    parts = emptyList(), downloadedBytes = 0, activeMillis = 0, error = null, savedUri = null,
                    savedLocation = null, completedAt = 0, history = emptyList(), status = DownloadStatus.QUEUED,
                )
            }
            pump()
        }
    }

    fun rename(id: String, name: String) = change(id) {
        if (it.status == DownloadStatus.SAVING || it.status == DownloadStatus.COMPLETED) it
        else it.copy(fileName = Http.sanitize(name), nameLocked = true)
    }

    fun replaceLink(id: String, url: String) {
        change(id) { if (it.status.canResume) it.copy(url = url, headers = emptyMap()) else it }
        resume(id)
    }

    // ---- Scheduling ----------------------------------------------------------------------------------------------

    private fun change(id: String, block: (DownloadItem) -> DownloadItem) =
        _items.update { list -> list.map { if (it.id == id) block(it) else it } }

    private fun partFile(id: String) = File(partsDir, "$id.part")

    private fun pump() {
        if (!_loaded.value || _gate.value != NetworkGate.OPEN) return
        synchronized(lock) {
            val free = _settings.value.maxParallel - jobs.size
            if (free <= 0) return
            _items.value.filter { it.status == DownloadStatus.QUEUED && it.id !in jobs }
                .sortedBy { it.createdAt }.take(free).forEach { launchJob(it.id) }
        }
        if (_items.value.any { it.status == DownloadStatus.QUEUED || it.status.isRunning }) DownloadService.ensureRunning(context)
    }

    private fun launchJob(id: String) {
        val job = scope.launch(start = CoroutineStart.LAZY) { runDownload(id) }
        jobs[id] = job
        job.invokeOnCompletion {
            synchronized(lock) { jobs.remove(id) }
            pump()
        }
        job.start()
    }

    private fun advance(id: String, block: (DownloadItem) -> DownloadItem) = change(id) { if (it.status.isRunning) block(it) else it }

    private suspend fun runDownload(id: String) {
        change(id) { if (it.status == DownloadStatus.QUEUED) it.copy(status = DownloadStatus.CONNECTING, error = null) else it }
        try {
            transfer(id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val waiting = _gate.value != NetworkGate.OPEN
            advance(id) {
                it.copy(
                    status = if (waiting) DownloadStatus.QUEUED else DownloadStatus.FAILED,
                    error = if (waiting) null else explain(e), speed = 0, activeParts = emptySet(),
                )
            }
        }
    }

    private suspend fun transfer(id: String) {
        val start = find(id)?.takeIf { it.status.isRunning } ?: return
        val file = partFile(id)
        val alreadyWhole = start.parts.isNotEmpty() && start.parts.all { it.end >= 0 && it.done >= it.length } && file.length() == start.totalBytes
        if (!alreadyWhole) {
            val probe = downloader.probe(start.url, start.headers)
            val same = start.parts.isNotEmpty() && start.resumable && probe.resumable && start.totalBytes == probe.total &&
                start.validator == probe.validator && file.exists()
            val plan = if (same) start.parts else SegmentedDownloader.plan(probe.total, start.connections, probe.resumable)
            val live = plan.map { LivePart(it.start, it.end, it.done) }
            val have = live.sumOf { it.done.get() }
            val counted = AtomicLong(have)
            if (probe.total > 0) {
                // Unfinished bytes plus the final copy into the public Downloads folder.
                val need = probe.total - have + probe.total
                if (partsDir.usableSpace in 1 until need) throw StorageException("Needs ${formatBytes(need)} free while downloading and saving.")
            }
            advance(id) {
                it.copy(
                    status = DownloadStatus.DOWNLOADING, totalBytes = probe.total, resumable = probe.resumable, validator = probe.validator,
                    fileName = if (it.nameLocked) it.fileName else probe.fileName, parts = plan, downloadedBytes = have,
                )
            }
            try {
                coroutineScope {
                    val ticker = launch { publishLoop(id, live, counted) }
                    downloader.run(probe, file, live, start.connections, _settings.value.retries)
                    ticker.cancel()
                }
            } finally {
                countUsage(live, counted)
                change(id) { it.copy(parts = live.map(LivePart::snapshot), downloadedBytes = live.sumOf { p -> p.done.get() }, speed = 0, activeParts = emptySet()) }
            }
        }
        advance(id) { it.copy(status = DownloadStatus.SAVING, totalBytes = it.downloadedBytes) }
        val item = find(id)?.takeIf { it.status == DownloadStatus.SAVING } ?: return
        val saved = exporter.export(file, item.fileName)
        if (find(id) == null) {
            exporter.delete(saved.uri)
            return
        }
        file.delete()
        advance(id) {
            it.copy(
                status = DownloadStatus.COMPLETED, savedUri = saved.uri, savedLocation = saved.location, fileName = saved.name,
                completedAt = System.currentTimeMillis(), headers = emptyMap(),
            )
        }
        if (_settings.value.notifyOnComplete) find(id)?.let { DownloadService.notifyComplete(context, it) }
    }

    private suspend fun publishLoop(id: String, live: List<LivePart>, counted: AtomicLong) {
        var lastBytes = live.sumOf { it.done.get() }
        var lastTime = System.nanoTime()
        var smooth = -1.0
        while (true) {
            delay(500)
            val now = System.nanoTime()
            val bytes = live.sumOf { it.done.get() }
            val elapsed = (now - lastTime).coerceAtLeast(1)
            val delta = (bytes - lastBytes).coerceAtLeast(0)
            val instant = delta * 1e9 / elapsed
            smooth = if (smooth < 0) instant else smooth * 0.65 + instant * 0.35
            lastBytes = bytes
            lastTime = now
            val speed = smooth.toLong()
            val active = live.indices.filter { live[it].active }.toSet()
            advance(id) {
                it.copy(
                    parts = live.map(LivePart::snapshot), downloadedBytes = bytes, speed = speed, activeParts = active,
                    history = (it.history + speed).takeLast(60), activeMillis = it.activeMillis + elapsed / 1_000_000,
                )
            }
            countUsage(live, counted)
        }
    }

    /** Adds whatever arrived since the last call to today's total. */
    private fun countUsage(live: List<LivePart>, counted: AtomicLong) {
        val bytes = live.sumOf { it.done.get() }
        val delta = bytes - counted.getAndSet(bytes)
        if (delta <= 0) return
        val day = today()
        _usage.update { it + (day to (it[day] ?: 0L) + delta) }
    }

    fun today(): Long {
        val now = System.currentTimeMillis()
        return Math.floorDiv(now + java.util.TimeZone.getDefault().getOffset(now), 86_400_000L)
    }

    fun explain(e: Throwable): String = when (e) {
        is HttpStatusException -> when (e.code) {
            401, 403 -> "The server refused this link (${e.code}). It may have expired. Replace the link to continue."
            404, 410 -> "This file is no longer at that address (${e.code})."
            429 -> "The server is limiting requests. Wait a little, then resume."
            in 500..599 -> "The server has a problem (${e.code}). Try again later."
            else -> "The server answered with an error (${e.code})."
        }
        is FileChangedException -> "The file changed on the server. Start over to get the new version."
        is StorageException -> e.message ?: "Storage problem."
        is UnknownHostException -> "Couldn't find that server. Check the address and your connection."
        is SocketTimeoutException -> "The server took too long to answer."
        is SSLException -> "Couldn't make a secure connection to the server."
        else -> "The connection dropped. Resume to continue where it stopped."
    }
}
