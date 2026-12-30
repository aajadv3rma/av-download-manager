package com.agon.app.ui.screens

import android.os.Environment
import android.os.StatFs
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.agon.app.data.DownloadStatus
import com.agon.app.ui.components.IconTile
import com.agon.app.ui.components.icon
import com.agon.app.ui.formatBytes
import com.agon.app.ui.formatSpeed
import com.agon.app.viewmodel.AppViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InsightsScreen(vm: AppViewModel) {
    val items by vm.engine.items.collectAsStateWithLifecycle()
    val usage by vm.engine.usage.collectAsStateWithLifecycle()
    val today = vm.engine.today()
    val week = (6 downTo 0).map { today - it to (usage[today - it] ?: 0L) }
    val finished = items.filter { it.status == DownloadStatus.COMPLETED }
    val timed = finished.filter { it.activeMillis > 1000 }
    val grow = remember { Animatable(0f) }
    LaunchedEffect(Unit) { grow.animateTo(1f, tween(600, easing = FastOutSlowInEasing)) }

    Scaffold(
        contentWindowInsets = WindowInsets.statusBars,
        topBar = { TopAppBar({ Text("Insights", style = MaterialTheme.typography.headlineMedium) }) },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp), Arrangement.spacedBy(28.dp)) {
            Column(Modifier.padding(horizontal = 8.dp)) {
                Text(formatBytes(week.sumOf { it.second }), style = MaterialTheme.typography.displayLarge)
                Text("downloaded in the last 7 days", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            WeekChart(week, today, grow.value)
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), Arrangement.spacedBy(24.dp)) {
                Figure("All time", formatBytes(usage.values.sum()), Modifier.weight(1f))
                Figure("Files finished", "${finished.size}", Modifier.weight(1f))
                Figure("Average speed", if (timed.isEmpty()) "None yet" else formatSpeed(timed.sumOf { it.totalBytes } * 1000 / timed.sumOf { it.activeMillis }), Modifier.weight(1f))
            }
            val groups = finished.groupBy { it.category }.mapValues { (_, v) -> v.sumOf { it.totalBytes } to v.size }.toList().sortedByDescending { it.second.first }
            Column(Modifier.padding(horizontal = 8.dp), Arrangement.spacedBy(16.dp)) {
                Text("By file type", style = MaterialTheme.typography.titleLarge)
                if (groups.isEmpty()) Text("Finish a download to see what takes up the most room.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                val largest = groups.firstOrNull()?.second?.first?.coerceAtLeast(1) ?: 1
                groups.forEach { (category, value) ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        IconTile(category.icon, size = 40.dp)
                        Column(Modifier.weight(1f), Arrangement.spacedBy(6.dp)) {
                            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                                Text("${category.label}, ${value.second}", style = MaterialTheme.typography.titleSmall)
                                Text(formatBytes(value.first), style = MaterialTheme.typography.bodyMedium)
                            }
                            Bar(value.first.toFloat() / largest * grow.value)
                        }
                    }
                }
            }
            val storage = remember(finished.size) { runCatching { StatFs(Environment.getDataDirectory().path).let { it.availableBytes to it.totalBytes } }.getOrNull() }
            if (storage != null && storage.second > 0) Column(Modifier.padding(horizontal = 8.dp), Arrangement.spacedBy(10.dp)) {
                Text("Device storage", style = MaterialTheme.typography.titleLarge)
                Bar((1f - storage.first.toFloat() / storage.second.coerceAtLeast(1)) * grow.value)
                Text("${formatBytes(storage.first)} free of ${formatBytes(storage.second)}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun Bar(fraction: Float) {
    Box(Modifier.fillMaxWidth().height(8.dp).clip(MaterialTheme.shapes.extraSmall).background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(fraction.coerceIn(0f, 1f)).background(MaterialTheme.colorScheme.primary))
    }
}

@Composable
private fun Figure(label: String, value: String, modifier: Modifier) {
    Column(modifier) {
        Text(value, style = MaterialTheme.typography.titleLarge)
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun WeekChart(week: List<Pair<Long, Long>>, today: Long, grow: Float) {
    val peak = week.maxOf { it.second }.coerceAtLeast(1)
    val format = remember { SimpleDateFormat("EEE", Locale.getDefault()).apply { timeZone = TimeZone.getTimeZone("UTC") } }
    Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Row(Modifier.fillMaxWidth().heightIn(min = 230.dp).height(230.dp * LocalDensity.current.fontScale.coerceIn(1f, 1.5f)).padding(horizontal = 12.dp, vertical = 20.dp), Arrangement.spacedBy(4.dp)) {
            week.forEach { (day, bytes) ->
                val label = format.format(Date(day * 86_400_000L))
                Column(
                    Modifier.weight(1f).fillMaxHeight().semantics(mergeDescendants = true) { contentDescription = "$label, ${formatBytes(bytes)}" },
                    Arrangement.spacedBy(6.dp, Alignment.Bottom), Alignment.CenterHorizontally,
                ) {
                    if (bytes > 0) Text(formatBytes(bytes).substringBefore(' '), style = MaterialTheme.typography.labelSmall, maxLines = 1)
                    if (bytes > 0) Text(formatBytes(bytes).substringAfter(' '), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Box(
                        Modifier.fillMaxWidth(0.8f).height((112 * grow * bytes / peak).dp.coerceAtLeast(4.dp)).clip(MaterialTheme.shapes.small)
                            .background(if (bytes == 0L) MaterialTheme.colorScheme.surfaceContainerHighest else if (day == today) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary),
                    )
                    Text(label, maxLines = 1, softWrap = false, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
