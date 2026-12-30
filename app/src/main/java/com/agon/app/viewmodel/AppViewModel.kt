package com.agon.app.viewmodel

import android.app.Application
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.agon.app.data.AppSettings
import com.agon.app.data.DownloadEngine
import com.agon.app.data.DownloadItem
import com.agon.app.data.FileExporter
import com.agon.app.data.Http
import com.agon.app.data.Probe
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.security.MessageDigest

/** What the Add sheet opens with. */
data class AddRequest(val text: String = "", val headers: Map<String, String> = emptyMap())

sealed interface ProbeState {
    data object Idle : ProbeState
    data object Checking : ProbeState
    data class Ready(val probe: Probe) : ProbeState
    data class Failed(val message: String) : ProbeState
}

sealed interface HashState {
    data object Idle : HashState
    data class Working(val progress: Float) : HashState
    data class Done(val hash: String) : HashState
}

class AppViewModel(app: Application) : AndroidViewModel(app) {
    val engine = DownloadEngine

    private val _addRequest = MutableStateFlow<AddRequest?>(null)
    val addRequest: StateFlow<AddRequest?> = _addRequest.asStateFlow()
    private val _probe = MutableStateFlow<ProbeState>(ProbeState.Idle)
    val probe: StateFlow<ProbeState> = _probe.asStateFlow()
    private val _hash = MutableStateFlow<HashState>(HashState.Idle)
    val hash: StateFlow<HashState> = _hash.asStateFlow()
    private val messageChannel = Channel<String>(Channel.BUFFERED)
    val messages = messageChannel.receiveAsFlow()
    private var probeJob: Job? = null
    private var hashJob: Job? = null

    fun say(message: String) {
        messageChannel.trySend(message)
    }

    fun openAdd(request: AddRequest = AddRequest()) {
        _probe.value = ProbeState.Idle
        _addRequest.value = request
    }

    fun closeAdd() {
        probeJob?.cancel()
        _addRequest.value = null
    }

    fun check(text: String, headers: Map<String, String>) {
        probeJob?.cancel()
        val urls = Http.extractUrls(text)
        if (urls.size != 1) {
            _probe.value = ProbeState.Idle
            return
        }
        _probe.value = ProbeState.Checking
        probeJob = viewModelScope.launch {
            delay(500)
            _probe.value = try {
                ProbeState.Ready(engine.probe(urls.first(), headers))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ProbeState.Failed(DownloadEngine.explain(e))
            }
        }
    }

    fun add(urls: List<String>, name: String?, headers: Map<String, String>, connections: Int, startNow: Boolean) {
        urls.asReversed().forEach { engine.add(it, if (urls.size == 1) name else null, headers, connections, startNow) }
        closeAdd()
        if (!startNow) say(if (urls.size == 1) "Saved. Resume it when you're ready." else "${urls.size} links saved.")
    }

    fun saveSettings(settings: AppSettings) {
        viewModelScope.launch { engine.settingsStore.save(settings) }
    }

    fun open(context: Context, item: DownloadItem) = launchFile(context, item) { uri ->
        Intent(Intent.ACTION_VIEW).setDataAndType(uri, FileExporter.mimeOf(item.fileName))
    }

    fun share(context: Context, item: DownloadItem) = launchFile(context, item) { uri ->
        val send = Intent(Intent.ACTION_SEND).setType(FileExporter.mimeOf(item.fileName)).putExtra(Intent.EXTRA_STREAM, uri)
        send.clipData = android.content.ClipData.newRawUri(null, uri)
        send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        Intent.createChooser(send, item.fileName)
    }

    private fun launchFile(context: Context, item: DownloadItem, build: (Uri) -> Intent) {
        val saved = item.savedUri ?: return
        viewModelScope.launch {
            if (!withContext(Dispatchers.IO) { engine.exporter.exists(saved) }) {
                say("This file was moved or deleted.")
                return@launch
            }
            try {
                context.startActivity(build(Uri.parse(saved)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
            } catch (e: ActivityNotFoundException) {
                say("No app on this device can open this file.")
            }
        }
    }

    fun clearHash() {
        hashJob?.cancel()
        _hash.value = HashState.Idle
    }

    fun computeHash(item: DownloadItem) {
        val saved = item.savedUri ?: return
        hashJob?.cancel()
        _hash.value = HashState.Working(0f)
        hashJob = viewModelScope.launch(Dispatchers.IO) {
            try {
                val digest = MessageDigest.getInstance("SHA-256")
                val input = getApplication<Application>().contentResolver.openInputStream(Uri.parse(saved)) ?: error("missing")
                input.use {
                    val buffer = ByteArray(256 * 1024)
                    var read = 0L
                    while (true) {
                        ensureActive()
                        val n = it.read(buffer)
                        if (n < 0) break
                        digest.update(buffer, 0, n)
                        read += n
                        _hash.value = HashState.Working(if (item.totalBytes > 0) read.toFloat() / item.totalBytes else 0f)
                    }
                }
                _hash.value = HashState.Done(digest.digest().joinToString("") { "%02x".format(it) })
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _hash.value = HashState.Idle
                say("This file was moved or deleted.")
            }
        }
    }
}
