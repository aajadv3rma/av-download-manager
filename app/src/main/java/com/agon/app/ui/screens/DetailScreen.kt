package com.agon.app.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.agon.app.data.DownloadItem
import com.agon.app.data.DownloadStatus
import com.agon.app.data.Http
import com.agon.app.data.Traffic
import com.agon.app.ui.components.*
import com.agon.app.ui.formatBytes
import com.agon.app.ui.formatDate
import com.agon.app.ui.formatDuration
import com.agon.app.ui.formatSpeed
import com.agon.app.viewmodel.AppViewModel
import com.agon.app.viewmodel.HashState

private enum class Editing { NAME, LINK }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetailScreen(vm: AppViewModel, id: String, onBack: () -> Unit) {
    val items by vm.engine.items.collectAsStateWithLifecycle()
    val loaded by vm.engine.loaded.collectAsStateWithLifecycle()
    val hash by vm.hash.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Editing?>(null) }
    val item = items.firstOrNull { it.id == id }
    LaunchedEffect(item == null, loaded) { if (item == null && loaded) onBack() }
    DisposableEffect(id) { onDispose { vm.clearHash() } }
    if (item == null) return
    val done = item.status == DownloadStatus.COMPLETED

    Scaffold(
        topBar = {
            TopAppBar(
                title = {},
                navigationIcon = { IconButton(onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") } },
                actions = {
                    if (done) IconButton({ vm.share(context, item) }) { Icon(Icons.Rounded.Share, "Share file") }
                    IconButton({ deleting = true }) { Icon(Icons.Rounded.Delete, "Delete") }
                    Box {
                        IconButton({ menu = true }) { Icon(Icons.Rounded.MoreVert, "More options") }
                        DropdownMenu(menu, { menu = false }) {
                            DropdownMenuItem({ Text("Copy link") }, { menu = false; copy(context, item.url); vm.say("Link copied") })
                            if (!done) {
                                DropdownMenuItem({ Text("Rename") }, { menu = false; editing = Editing.NAME }, enabled = item.status != DownloadStatus.SAVING)
                                DropdownMenuItem({ Text("Replace link") }, { menu = false; editing = Editing.LINK }, enabled = item.status.canResume)
                            }
                            DropdownMenuItem({ Text(if (done) "Download again" else "Start over") }, { menu = false; vm.engine.restart(id) }, enabled = item.status != DownloadStatus.SAVING)
                        }
                    }
                },
            )
        },
        bottomBar = {
            Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp)) {
                Button(
                    onClick = {
                        when {
                            done -> vm.open(context, item)
                            item.status.canPause -> vm.engine.pause(id)
                            else -> vm.engine.resume(id)
                        }
                    },
                    enabled = item.status != DownloadStatus.SAVING,
                    modifier = Modifier.fillMaxWidth().height(56.dp),
                ) {
                    MorphIcon(if (done) Icons.AutoMirrored.Rounded.OpenInNew else if (item.status.canPause) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null)
                    Text(
                        if (done) "Open file" else if (item.status == DownloadStatus.SAVING) "Saving" else if (item.status.canPause) "Pause" else "Resume",
                        Modifier.padding(start = 10.dp), style = MaterialTheme.typography.titleMedium,
                    )
                }
            }
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Header(item)
            AnimatedVisibility(item.error != null) {
                Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.errorContainer, contentColor = MaterialTheme.colorScheme.onErrorContainer) {
                    Column(Modifier.fillMaxWidth().padding(16.dp)) {
                        Text(item.error.orEmpty(), style = MaterialTheme.typography.bodyMedium)
                        TextButton({ editing = Editing.LINK }, contentPadding = PaddingValues(0.dp)) { Text("Replace link", color = MaterialTheme.colorScheme.onErrorContainer) }
                    }
                }
            }
            if (item.parts.isNotEmpty()) Panel("Parts", "${if (done) item.parts.size else item.parts.count { it.fraction >= 1f }} of ${item.parts.size} finished") { PartMap(item) }
            if (item.status == DownloadStatus.DOWNLOADING && item.history.isNotEmpty()) {
                Panel("Speed", "Peak ${formatSpeed(item.history.max())}") {
                    SpeedGraph(Traffic(item.activeMillis, item.speed, item.history), MaterialTheme.colorScheme.tertiary, Modifier.fillMaxWidth().height(90.dp))
                }
            }
            Facts(item)
            if (done) HashRow(hash, { vm.computeHash(item) }) { copy(context, it); vm.say("Checksum copied") }
            Spacer(Modifier.height(8.dp))
        }
    }

    if (deleting) DeleteDialog(1, item.savedUri != null, { deleting = false }) { deleting = false; vm.engine.remove(id, it) }
    editing?.let { mode ->
        EditDialog(mode, if (mode == Editing.NAME) item.fileName else item.url, { editing = null }) {
            if (mode == Editing.NAME) vm.engine.rename(id, it) else vm.engine.replaceLink(id, it.trim())
            editing = null
        }
    }
}

@Composable
private fun Header(item: DownloadItem) {
    val progress by animateFloatAsState(item.progress, label = "progress")
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(item.fileName, style = MaterialTheme.typography.titleLarge, maxLines = 3, overflow = TextOverflow.Ellipsis)
        if (item.status == DownloadStatus.COMPLETED) {
            Text(formatBytes(item.totalBytes), style = MaterialTheme.typography.displayLarge)
        } else if (item.totalBytes > 0) {
            Row {
                Text("${(progress * 100).toInt()}", Modifier.alignByBaseline(), style = MaterialTheme.typography.displayLarge)
                Text("%", Modifier.alignByBaseline(), style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else if (item.downloadedBytes > 0) {
            Text(formatBytes(item.downloadedBytes), style = MaterialTheme.typography.displayMedium)
        }
        Text(
            when (item.status) {
                DownloadStatus.QUEUED -> "Waiting to start"
                DownloadStatus.CONNECTING -> "Connecting to ${item.host}"
                DownloadStatus.DOWNLOADING -> if (item.etaSeconds >= 0) "${formatSpeed(item.speed)}, ${formatDuration(item.etaSeconds)} left" else formatSpeed(item.speed)
                DownloadStatus.SAVING -> "Saving to your Downloads folder"
                DownloadStatus.PAUSED -> if (item.downloadedBytes > 0 && !item.resumable) "Paused. This server will restart it from the beginning." else "Paused"
                DownloadStatus.COMPLETED -> "Saved in ${item.savedLocation}"
                DownloadStatus.FAILED -> "Stopped"
            },
            style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun Panel(title: String, note: String, content: @Composable () -> Unit) {
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.fillMaxWidth().padding(18.dp), Arrangement.spacedBy(14.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            content()
        }
    }
}

@Composable
private fun Facts(item: DownloadItem) {
    val facts = buildList {
        if (item.status != DownloadStatus.COMPLETED) add("Downloaded" to if (item.totalBytes > 0) "${formatBytes(item.downloadedBytes)} of ${formatBytes(item.totalBytes)}" else formatBytes(item.downloadedBytes))
        add("Source" to item.host)
        if (item.status == DownloadStatus.DOWNLOADING) add("Connections" to "${item.activeParts.size} of ${if (item.resumable) item.connections else 1}")
        else add("Connections" to "${if (item.resumable || item.parts.isEmpty()) item.connections else 1}")
        if (item.parts.isNotEmpty()) add("Can resume" to if (item.resumable) "Yes" else "No")
        if (item.activeMillis > 1000) {
            add("Time downloading" to formatDuration(item.activeMillis / 1000))
            if (item.status == DownloadStatus.COMPLETED) add("Average speed" to formatSpeed(item.totalBytes * 1000 / item.activeMillis))
        }
        add("Added" to formatDate(item.createdAt))
        if (item.completedAt > 0) add("Finished" to formatDate(item.completedAt))
    }
    Column {
        facts.forEachIndexed { i, (label, value) ->
            if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), Arrangement.spacedBy(24.dp)) {
                Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(value, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, textAlign = androidx.compose.ui.text.style.TextAlign.End)
            }
        }
    }
}

@Composable
private fun HashRow(state: HashState, onCompute: () -> Unit, onCopy: (String) -> Unit) {
    when (state) {
        HashState.Idle -> OutlinedButton(onCompute, Modifier.fillMaxWidth()) {
            Icon(Icons.Rounded.Fingerprint, null, Modifier.padding(end = 8.dp).size(20.dp))
            Text("Calculate SHA-256 checksum")
        }
        is HashState.Working -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Calculating checksum", style = MaterialTheme.typography.bodyMedium)
            LinearProgressIndicator({ state.progress }, Modifier.fillMaxWidth())
        }
        is HashState.Done -> Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainer) {
            Row(Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("SHA-256", style = MaterialTheme.typography.titleSmall)
                    Text(state.hash, style = MaterialTheme.typography.bodySmall)
                }
                IconButton({ onCopy(state.hash) }) { Icon(Icons.Rounded.ContentCopy, "Copy checksum") }
            }
        }
    }
}

@Composable
private fun EditDialog(mode: Editing, initial: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var text by remember { mutableStateOf(initial) }
    val valid = if (mode == Editing.NAME) text.isNotBlank() else Http.isHttpUrl(text)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (mode == Editing.NAME) "Rename" else "Replace link") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (mode == Editing.LINK) Text("Use a fresh link to the same file. The parts you already have are kept if it matches.")
                OutlinedTextField(
                    text, { text = it }, isError = !valid, maxLines = 4, shape = MaterialTheme.shapes.medium,
                    keyboardOptions = KeyboardOptions(keyboardType = if (mode == Editing.LINK) KeyboardType.Uri else KeyboardType.Text),
                )
            }
        },
        confirmButton = { TextButton({ onSave(text) }, enabled = valid) { Text(if (mode == Editing.NAME) "Rename" else "Replace and resume") } },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}

private fun copy(context: Context, text: String) {
    context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("text", text))
}
