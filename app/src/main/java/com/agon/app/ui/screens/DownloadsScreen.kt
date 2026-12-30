package com.agon.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.agon.app.data.Category
import com.agon.app.data.DownloadItem
import com.agon.app.data.DownloadStatus
import com.agon.app.data.NetworkGate
import com.agon.app.data.Traffic
import com.agon.app.ui.components.*
import com.agon.app.ui.formatBytes
import com.agon.app.ui.formatDuration
import com.agon.app.ui.formatSpeed
import com.agon.app.ui.splitBytes
import com.agon.app.ui.theme.LocalPanelColors
import com.agon.app.viewmodel.AddRequest
import com.agon.app.viewmodel.AppViewModel

private enum class Tab(val label: String, val test: (DownloadStatus) -> Boolean) {
    ALL("All", { true }),
    ACTIVE("In progress", { it != DownloadStatus.COMPLETED && it != DownloadStatus.FAILED }),
    DONE("Finished", { it == DownloadStatus.COMPLETED }),
    FAILED("Failed", { it == DownloadStatus.FAILED }),
}

private enum class Sort(val label: String) { NEWEST("Newest"), OLDEST("Oldest"), NAME("Name"), LARGEST("Largest") }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadsScreen(vm: AppViewModel, onOpen: (String) -> Unit) {
    val items by vm.engine.items.collectAsStateWithLifecycle()
    val loaded by vm.engine.loaded.collectAsStateWithLifecycle()
    val traffic by vm.engine.traffic.collectAsStateWithLifecycle()
    val gate by vm.engine.gate.collectAsStateWithLifecycle()
    val usage by vm.engine.usage.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    var tab by rememberSaveable { mutableStateOf(Tab.ALL) }
    var sort by rememberSaveable { mutableStateOf(Sort.NEWEST) }
    var category by rememberSaveable { mutableStateOf<Category?>(null) }
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var filterOpen by remember { mutableStateOf(false) }
    var selection by remember { mutableStateOf(emptySet<String>()) }
    var deleting by remember { mutableStateOf<List<DownloadItem>?>(null) }
    val listState = rememberLazyListState()
    val expanded by remember { derivedStateOf { listState.firstVisibleItemIndex == 0 } }

    val visible = remember(items, tab, sort, category, query) {
        items.filter { tab.test(it.status) && (category == null || it.category == category) && it.fileName.contains(query.trim(), true) }.let { list ->
            when (sort) {
                Sort.NEWEST -> list.sortedByDescending { it.createdAt }
                Sort.OLDEST -> list.sortedBy { it.createdAt }
                Sort.NAME -> list.sortedBy { it.fileName.lowercase() }
                Sort.LARGEST -> list.sortedByDescending { it.totalBytes }
            }
        }
    }
    val selected = items.filter { it.id in selection }
    fun toggle(id: String) {
        selection = if (id in selection) selection - id else selection + id
    }
    BackHandler(selected.isNotEmpty() || searching) {
        if (selected.isNotEmpty()) selection = emptySet() else { searching = false; query = "" }
    }

    Scaffold(
        contentWindowInsets = WindowInsets.statusBars,
        topBar = {
            when {
                selected.isNotEmpty() -> TopAppBar(
                    title = { Text("${selected.size} selected") },
                    navigationIcon = { IconButton({ selection = emptySet() }) { Icon(Icons.Rounded.Close, "Clear selection") } },
                    actions = {
                        if (selected.any { it.status.canResume }) IconButton({ selected.forEach { vm.engine.resume(it.id) }; selection = emptySet() }) { Icon(Icons.Rounded.PlayArrow, "Resume") }
                        if (selected.any { it.status.canPause }) IconButton({ selected.forEach { vm.engine.pause(it.id) }; selection = emptySet() }) { Icon(Icons.Rounded.Pause, "Pause") }
                        IconButton({ selection = visible.map { it.id }.toSet() }) { Icon(Icons.Rounded.SelectAll, "Select all") }
                        IconButton({ deleting = selected }) { Icon(Icons.Rounded.Delete, "Delete") }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                )
                searching -> TopAppBar(
                    title = {
                        val focus = remember { FocusRequester() }
                        LaunchedEffect(Unit) { focus.requestFocus() }
                        TextField(
                            query, { query = it }, Modifier.fillMaxWidth().focusRequester(focus), placeholder = { Text("Search file names") }, singleLine = true,
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = MaterialTheme.colorScheme.surface, unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                                focusedIndicatorColor = MaterialTheme.colorScheme.surface, unfocusedIndicatorColor = MaterialTheme.colorScheme.surface,
                            ),
                        )
                    },
                    navigationIcon = { IconButton({ searching = false; query = "" }) { Icon(Icons.Rounded.Close, "Close search") } },
                )
                else -> TopAppBar(
                    title = { Text("Downloads", style = MaterialTheme.typography.headlineMedium) },
                    actions = {
                        IconButton({ searching = true }) { Icon(Icons.Rounded.Search, "Search") }
                        IconButton({ filterOpen = true }) {
                            BadgedBox({ if (category != null || sort != Sort.NEWEST) Badge() }) { Icon(Icons.Rounded.FilterList, "Sort and filter") }
                        }
                        OverflowMenu(vm, items)
                    },
                )
            }
        },
        floatingActionButton = {
            AnimatedVisibility(selected.isEmpty()) {
                ExtendedFloatingActionButton(
                    text = { Text("Add link") }, icon = { Icon(Icons.Rounded.Add, null) }, onClick = { vm.openAdd() }, expanded = expanded,
                    containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary,
                )
            }
        },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding), listState,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item("panel") { SpeedPanel(items, traffic, usage[vm.engine.today()] ?: 0L) }
            if (gate != NetworkGate.OPEN) item("gate") { GateBanner(gate) }
            if (items.isNotEmpty()) item("tabs") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(Tab.entries) { t ->
                        FilterChip(tab == t, { tab = t }, { Text("${t.label}  ${items.count { t.test(it.status) }}") })
                    }
                }
            }
            if (!loaded) item("loading") {
                Box(Modifier.fillMaxWidth().padding(48.dp), Alignment.Center) { CircularProgressIndicator() }
            } else if (items.isEmpty()) item("empty") {
                EmptyState(
                    Icons.Rounded.Download, "No downloads yet",
                    "Paste a link, share one from another app, or find files in the built-in browser.",
                ) {
                    FilledTonalButton({ vm.openAdd(AddRequest("https://proof.ovh.net/files/100Mb.dat")) }) { Text("Try a 100 MB test file") }
                }
            } else if (visible.isEmpty()) item("none") {
                EmptyState(Icons.Rounded.SearchOff, "Nothing here", "No downloads match this view.") {
                    TextButton({ tab = Tab.ALL; category = null; query = ""; searching = false }) { Text("Show all downloads") }
                }
            }
            items(visible, key = { it.id }) { item ->
                DownloadRow(
                    item, gate, item.id in selection, Modifier.animateItem(),
                    onClick = { if (selection.isEmpty()) onOpen(item.id) else toggle(item.id) },
                    onLongClick = { haptics.performHapticFeedback(HapticFeedbackType.LongPress); toggle(item.id) },
                    onAction = {
                        when {
                            item.status == DownloadStatus.COMPLETED -> vm.open(context, item)
                            item.status.canPause -> vm.engine.pause(item.id)
                            else -> vm.engine.resume(item.id)
                        }
                    },
                )
            }
        }
    }

    deleting?.let { list ->
        DeleteDialog(list.size, list.any { it.savedUri != null }, { deleting = null }) { files ->
            list.forEach { vm.engine.remove(it.id, files) }
            deleting = null
            selection = emptySet()
        }
    }
    if (filterOpen) ModalBottomSheet({ filterOpen = false }, containerColor = MaterialTheme.colorScheme.surface) {
        Column(Modifier.padding(horizontal = 24.dp).padding(bottom = 32.dp), Arrangement.spacedBy(12.dp)) {
            Text("Sort by", style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Sort.entries.forEach { s -> FilterChip(sort == s, { sort = s }, { Text(s.label) }) } }
            Text("File type", style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(category == null, { category = null }, { Text("Any") })
                Category.entries.forEach { c ->
                    FilterChip(category == c, { category = c }, { Text(c.label) }, leadingIcon = { Icon(c.icon, null, Modifier.size(18.dp)) })
                }
            }
        }
    }
}

@Composable
private fun OverflowMenu(vm: AppViewModel, items: List<DownloadItem>) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton({ open = true }) { Icon(Icons.Rounded.MoreVert, "More options") }
        DropdownMenu(open, { open = false }) {
            DropdownMenuItem({ Text("Pause all") }, { open = false; vm.engine.pauseAll() }, enabled = items.any { it.status.canPause })
            DropdownMenuItem({ Text("Resume all") }, { open = false; vm.engine.resumeAll() }, enabled = items.any { it.status.canResume })
            DropdownMenuItem(
                { Text("Clear finished from list") },
                {
                    open = false
                    items.filter { it.status == DownloadStatus.COMPLETED }.forEach { vm.engine.remove(it.id, false) }
                    vm.say("List cleared. Your files are still in Downloads.")
                },
                enabled = items.any { it.status == DownloadStatus.COMPLETED },
            )
        }
    }
}

@Composable
private fun SpeedPanel(items: List<DownloadItem>, traffic: Traffic, today: Long) {
    val colors = LocalPanelColors.current
    val running = items.filter { it.status.isRunning }
    val queued = items.count { it.status == DownloadStatus.QUEUED }
    val shown by animateFloatAsState(if (running.isEmpty()) 0f else traffic.speed.toFloat(), tween(500), label = "speed")
    val (number, unit) = splitBytes(shown.toLong())
    Surface(shape = MaterialTheme.shapes.extraLarge, color = colors.background, contentColor = colors.content) {
        Column(Modifier.fillMaxWidth().animateContentSize()) {
            Row(Modifier.padding(start = 24.dp, end = 24.dp, top = 20.dp), verticalAlignment = Alignment.Bottom) {
                if (running.isEmpty()) {
                    Column(Modifier.padding(bottom = 20.dp)) {
                        Text(if (queued > 0) "$queued waiting" else "Ready when you are", style = MaterialTheme.typography.headlineSmall)
                        Text(if (today > 0) "${formatBytes(today)} downloaded today" else "Nothing is downloading right now", style = MaterialTheme.typography.bodyMedium, color = colors.muted)
                    }
                } else {
                    Column {
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(number, Modifier.alignByBaseline(), style = MaterialTheme.typography.displayLarge)
                            Text(" $unit/s", Modifier.alignByBaseline(), style = MaterialTheme.typography.titleLarge, color = colors.muted)
                        }
                        val connections = running.sumOf { it.activeParts.size }
                        Text(
                            listOfNotNull(
                                if (running.size == 1) "1 file" else "${running.size} files",
                                if (connections == 1) "1 connection" else "$connections connections",
                                if (queued > 0) "$queued waiting" else null,
                            ).joinToString(", "),
                            style = MaterialTheme.typography.bodyMedium, color = colors.muted,
                        )
                    }
                }
            }
            if (running.isNotEmpty()) SpeedGraph(traffic, colors.live, Modifier.fillMaxWidth().padding(top = 8.dp).height(76.dp))
        }
    }
}

@Composable
private fun GateBanner(gate: NetworkGate) {
    Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.tertiaryContainer, contentColor = MaterialTheme.colorScheme.onTertiaryContainer) {
        Row(Modifier.fillMaxWidth().padding(16.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Icon(Icons.Rounded.WifiOff, null)
            Text(
                if (gate == NetworkGate.OFFLINE) "You're offline. Downloads continue when you reconnect." else "Waiting for Wi-Fi. You can allow mobile data in Settings.",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun DownloadRow(
    item: DownloadItem,
    gate: NetworkGate,
    selected: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onAction: () -> Unit,
) {
    val color by animateColorAsState(if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLow, label = "row")
    Surface(modifier.clip(MaterialTheme.shapes.large).semantics { this.selected = selected }, shape = MaterialTheme.shapes.large, color = color) {
        Column(Modifier.combinedClickable(onLongClickLabel = "Select", onLongClick = onLongClick, onClick = onClick).padding(start = 14.dp, end = 8.dp, top = 12.dp, bottom = 14.dp).animateContentSize()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconTile(
                    if (selected) Icons.Rounded.Check else item.category.icon,
                    container = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondaryContainer,
                    content = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSecondaryContainer,
                )
                Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                    Text(item.fileName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
                    Text(
                        rowCaption(item, gate), style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        color = if (item.status == DownloadStatus.FAILED) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onAction, enabled = item.status != DownloadStatus.SAVING) {
                    when {
                        item.status == DownloadStatus.COMPLETED -> MorphIcon(Icons.AutoMirrored.Rounded.OpenInNew, "Open file")
                        item.status.canResume -> MorphIcon(if (item.status == DownloadStatus.FAILED) Icons.Rounded.Refresh else Icons.Rounded.PlayArrow, "Resume")
                        else -> MorphIcon(Icons.Rounded.Pause, "Pause")
                    }
                }
            }
            if (item.status != DownloadStatus.COMPLETED) {
                SegmentedBar(item, Modifier.padding(top = 12.dp, end = 6.dp))
                if (item.status == DownloadStatus.DOWNLOADING) {
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp, end = 6.dp), Arrangement.SpaceBetween) {
                        Text(formatSpeed(item.speed), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.tertiary)
                        if (item.etaSeconds >= 0) Text("${formatDuration(item.etaSeconds)} left", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

private fun rowCaption(item: DownloadItem, gate: NetworkGate): String {
    val amount = when {
        item.totalBytes > 0 -> "${formatBytes(item.downloadedBytes)} of ${formatBytes(item.totalBytes)}"
        item.downloadedBytes > 0 -> formatBytes(item.downloadedBytes)
        else -> item.host
    }
    return when (item.status) {
        DownloadStatus.QUEUED -> if (gate == NetworkGate.OPEN) "Waiting its turn" else "Waiting for a connection"
        DownloadStatus.CONNECTING -> "Connecting to ${item.host}"
        DownloadStatus.DOWNLOADING -> amount
        DownloadStatus.SAVING -> "Saving to Downloads"
        DownloadStatus.PAUSED -> "Paused, $amount"
        DownloadStatus.COMPLETED -> "${formatBytes(item.totalBytes)}, ${item.host}"
        DownloadStatus.FAILED -> item.error ?: "Download failed"
    }
}
