package com.agon.app.ui.components

import android.content.ClipboardManager
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.agon.app.data.Category
import com.agon.app.data.Http
import com.agon.app.ui.formatBytes
import com.agon.app.viewmodel.AddRequest
import com.agon.app.viewmodel.ProbeState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddSheet(
    request: AddRequest,
    probe: ProbeState,
    defaultConnections: Int,
    onCheck: (String) -> Unit,
    onDismiss: () -> Unit,
    onAdd: (urls: List<String>, name: String?, connections: Int, startNow: Boolean) -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
    ) { AddSheetContent(request, probe, defaultConnections, onCheck, onAdd) }
}

@Composable
fun AddSheetContent(
    request: AddRequest,
    probe: ProbeState,
    defaultConnections: Int,
    onCheck: (String) -> Unit,
    onAdd: (urls: List<String>, name: String?, connections: Int, startNow: Boolean) -> Unit,
) {
    val context = LocalContext.current
    var text by remember(request) { mutableStateOf(request.text) }
    var name by remember(request) { mutableStateOf("") }
    var nameEdited by remember(request) { mutableStateOf(false) }
    var connections by remember { mutableIntStateOf(defaultConnections) }
    val urls = remember(text) { Http.extractUrls(text) }
    LaunchedEffect(text) { onCheck(text) }
    LaunchedEffect(probe) { if (probe is ProbeState.Ready && !nameEdited) name = probe.probe.fileName }

    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 24.dp).animateContentSize(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("New download", style = MaterialTheme.typography.headlineSmall)
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Link") },
            placeholder = { Text("https://") },
            supportingText = { Text(if (text.isNotBlank() && urls.isEmpty()) "Enter a full link starting with http:// or https://" else "Paste several links to add them all at once") },
            isError = text.isNotBlank() && urls.isEmpty(),
            maxLines = 4,
            shape = MaterialTheme.shapes.medium,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false),
            trailingIcon = {
                IconButton({
                    val clip = context.getSystemService(ClipboardManager::class.java)?.primaryClip
                    clip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString()?.let { text = it.trim() }
                }) { Icon(Icons.Rounded.ContentPaste, "Paste") }
            },
        )
        if (urls.size > 1) {
            Text("${urls.size} links found", style = MaterialTheme.typography.titleMedium)
        } else if (urls.size == 1) {
            AnimatedContent(probe, label = "probe", contentKey = { it::class }) { state ->
                when (state) {
                    ProbeState.Idle -> Unit
                    ProbeState.Checking -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                        Text("Checking the link", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    is ProbeState.Failed -> Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(Icons.Rounded.ErrorOutline, null, tint = MaterialTheme.colorScheme.error)
                        Text(state.message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                    }
                    is ProbeState.Ready -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainer) {
                            Row(Modifier.fillMaxWidth().padding(16.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
                                IconTile(Category.of(name).icon)
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        if (state.probe.total >= 0) formatBytes(state.probe.total) else "Size not reported",
                                        style = MaterialTheme.typography.titleLarge,
                                    )
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        if (state.probe.resumable) Icon(Icons.Rounded.Bolt, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.tertiary)
                                        Text(
                                            if (state.probe.resumable) "Parallel parts and resume supported" else "This server allows one connection, no resume",
                                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                        OutlinedTextField(
                            name, { name = it; nameEdited = true }, Modifier.fillMaxWidth(),
                            label = { Text("File name") }, singleLine = true, shape = MaterialTheme.shapes.medium,
                        )
                    }
                }
            }
        }
        if (urls.isNotEmpty() && (probe !is ProbeState.Ready || probe.probe.resumable || urls.size > 1)) {
            ConnectionSlider(connections, { connections = it })
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val chosen = name.takeIf { nameEdited && it.isNotBlank() }
            OutlinedButton(
                { onAdd(urls, chosen, connections, false) }, Modifier.weight(1f).heightIn(min = 52.dp), enabled = urls.isNotEmpty(),
            ) { Text("Save for later") }
            Button({ onAdd(urls, chosen, connections, true) }, Modifier.weight(1f).heightIn(min = 52.dp), enabled = urls.isNotEmpty()) {
                Icon(Icons.Rounded.Download, null, Modifier.padding(end = 8.dp).size(20.dp))
                Text("Download")
            }
        }
    }
}
