package com.agon.app.ui.screens

import android.content.Intent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.agon.app.data.FileExporter
import com.agon.app.data.SearchEngine
import com.agon.app.data.ThemeMode
import com.agon.app.ui.components.ConnectionSlider
import com.agon.app.viewmodel.AppViewModel

private val speedLimits = listOf(0 to "No limit", 256 to "256 KB/s", 512 to "512 KB/s", 1024 to "1 MB/s", 2048 to "2 MB/s", 5120 to "5 MB/s", 10240 to "10 MB/s")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(vm: AppViewModel) {
    val s by vm.engine.settings.collectAsStateWithLifecycle()
    Scaffold(
        contentWindowInsets = WindowInsets.statusBars,
        topBar = { TopAppBar({ Text("Settings", style = MaterialTheme.typography.headlineMedium) }) },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp), Arrangement.spacedBy(24.dp)) {
            Group("Speed") {
                ConnectionSlider(s.connections, { vm.saveSettings(s.copy(connections = it)) }, Modifier.padding(horizontal = 16.dp, vertical = 12.dp))
                Text(
                    "Each file is split into small parts that download at the same time. If a server refuses extra connections, the app uses fewer.",
                    Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Stepper("Files at once", s.maxParallel, 1..8) { vm.saveSettings(s.copy(maxParallel = it)) }
                Column(Modifier.padding(16.dp), Arrangement.spacedBy(4.dp)) {
                    Text("Speed limit", style = MaterialTheme.typography.bodyLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        speedLimits.forEach { (kb, label) -> FilterChip(s.speedLimitKb == kb, { vm.saveSettings(s.copy(speedLimitKb = kb)) }, { Text(label) }) }
                    }
                }
            }
            Group("Connection") {
                Toggle("Wi-Fi only", "Pause on mobile data and continue on Wi-Fi", s.wifiOnly) { vm.saveSettings(s.copy(wifiOnly = it)) }
                Toggle("Continue after restart", "Pick up unfinished downloads when the app opens", s.autoResume) { vm.saveSettings(s.copy(autoResume = it)) }
                Stepper("Retries per part", s.retries, 0..15) { vm.saveSettings(s.copy(retries = it)) }
            }
            Group("Browser & Search Engine") {
                Column(Modifier.padding(16.dp), Arrangement.spacedBy(8.dp)) {
                    Text("Default search engine", style = MaterialTheme.typography.bodyLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SearchEngine.entries.forEach { engine ->
                            FilterChip(s.searchEngine == engine, { vm.saveSettings(s.copy(searchEngine = engine)) }, { Text(engine.label) })
                        }
                    }
                }
            }
            Group("Appearance and alerts") {
                Column(Modifier.padding(16.dp), Arrangement.spacedBy(12.dp)) {
                    Text("Theme", style = MaterialTheme.typography.bodyLarge)
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        ThemeMode.entries.forEachIndexed { i, mode ->
                            SegmentedButton(s.theme == mode, { vm.saveSettings(s.copy(theme = mode)) }, SegmentedButtonDefaults.itemShape(i, ThemeMode.entries.size)) { Text(mode.label) }
                        }
                    }
                }
                Toggle("Notify when finished", null, s.notifyOnComplete) { vm.saveSettings(s.copy(notifyOnComplete = it)) }
            }
            Group("About") {
                Column(Modifier.padding(16.dp), Arrangement.spacedBy(12.dp)) {
                    Text("Developer :- Aajad Verma", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Send a Thanks Message to Developer on insta (@aajadv3rma if you like this app)",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    val context = LocalContext.current
                    Button(
                        onClick = {
                            val intent = Intent(Intent.ACTION_VIEW, "https://www.instagram.com/aajadv3rma/".toUri())
                            runCatching { context.startActivity(intent) }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Connect on Instagram (@aajadv3rma)")
                    }
                }
            }
            Text(
                "Files are saved in Download/${FileExporter.FOLDER}.\nVersion 1.2",
                Modifier.fillMaxWidth().padding(bottom = 16.dp), textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun Group(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(title, Modifier.padding(horizontal = 8.dp), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLow) { Column(Modifier.fillMaxWidth().padding(vertical = 4.dp), content = content) }
    }
}

@Composable
private fun Toggle(title: String, note: String?, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(value, role = Role.Switch, onValueChange = onChange).padding(horizontal = 16.dp, vertical = 12.dp),
        Arrangement.spacedBy(16.dp), Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (note != null) Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(value, null)
    }
}

@Composable
private fun Stepper(title: String, value: Int, range: IntRange, onChange: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        IconButton({ onChange(value - 1) }, enabled = value > range.first) { Icon(Icons.Rounded.Remove, "Decrease $title") }
        Text("$value", Modifier.widthIn(min = 28.dp), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
        IconButton({ onChange(value + 1) }, enabled = value < range.last) { Icon(Icons.Rounded.Add, "Increase $title") }
    }
}
