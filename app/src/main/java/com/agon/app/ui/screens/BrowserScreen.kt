package com.agon.app.ui.screens

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.agon.app.data.Category
import com.agon.app.data.Http
import com.agon.app.ui.components.EmptyState
import com.agon.app.ui.components.IconTile
import com.agon.app.ui.components.icon
import com.agon.app.viewmodel.AddRequest
import com.agon.app.viewmodel.AppViewModel

/** Owns the WebView for the life of the activity, so pages survive switching tabs. */
class BrowserHolder(private val context: Context) {
    var url by mutableStateOf<String?>(null)
        private set
    var progress by mutableIntStateOf(100)
        private set
    var canGoBack by mutableStateOf(false)
        private set
    var canGoForward by mutableStateOf(false)
        private set
    var failed by mutableStateOf(false)
        private set
    val found = mutableStateListOf<String>()
    var onDownload: (AddRequest?) -> Unit = {}
    private var web: WebView? = null
    private val main = Handler(Looper.getMainLooper())

    private fun looksLikeFile(url: String): Boolean {
        val name = url.substringBefore('#').substringBefore('?').substringAfterLast('/')
        val category = Category.of(name)
        return category != Category.OTHER && category != Category.IMAGE &&
            name.substringAfterLast('.').lowercase() !in setOf("json", "html", "txt", "ts")
    }

    @SuppressLint("SetJavaScriptEnabled")
    fun view(): WebView = web ?: WebView(context).apply {
        layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.allowFileAccess = false
        settings.allowContentAccess = false
        settings.builtInZoomControls = true
        settings.displayZoomControls = false
        settings.useWideViewPort = true
        settings.loadWithOverviewMode = true
        webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = request.url.scheme !in setOf("http", "https")

            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                val target = request.url.toString()
                if (Http.isHttpUrl(target) && looksLikeFile(target)) main.post { if (target !in found) found.add(target) }
                return null
            }

            override fun onPageStarted(view: WebView, pageUrl: String, favicon: Bitmap?) {
                this@BrowserHolder.url = pageUrl
                failed = false
                found.clear()
                sync(view)
            }

            override fun doUpdateVisitedHistory(view: WebView, pageUrl: String, isReload: Boolean) {
                if (this@BrowserHolder.url != null) this@BrowserHolder.url = pageUrl
                sync(view)
            }

            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                if (request.isForMainFrame) failed = true
            }
        }
        webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView, value: Int) {
                this@BrowserHolder.progress = value
            }
        }
        setDownloadListener { target, _, _, _, _ -> onDownload(if (Http.isHttpUrl(target)) request(target) else null) }
        web = this
    }

    private fun sync(view: WebView) {
        canGoBack = view.canGoBack()
        canGoForward = view.canGoForward()
    }

    fun request(target: String): AddRequest = AddRequest(
        target,
        buildMap {
            web?.settings?.userAgentString?.let { put("User-Agent", it) }
            CookieManager.getInstance().getCookie(target)?.let { put("Cookie", it) }
            url?.takeIf { Http.isHttpUrl(it) }?.let { page ->
                val sameHost = Http.hostOf(page) == Http.hostOf(target)
                put("Referer", if (sameHost) page else Uri.parse(page).let { "${it.scheme}://${it.authority}/" })
            }
        },
    )

    fun go(input: String) {
        val text = input.trim()
        if (text.isEmpty()) return
        val target = when {
            Http.isHttpUrl(text) -> text
            ' ' !in text && Regex("^[\\w-]+(\\.[\\w-]+)+(:\\d+)?([/?#].*)?$").matches(text) -> "https://$text"
            else -> "https://duckduckgo.com/?q=${Uri.encode(text)}"
        }
        url = target
        failed = false
        view().loadUrl(target)
    }

    fun back() = web?.goBack()
    fun forward() = web?.goForward()
    fun stop() = web?.stopLoading()
    fun reload() {
        failed = false
        web?.reload()
    }

    fun home() {
        web?.stopLoading()
        web?.loadUrl("about:blank")
        web?.destroy()
        web = null
        url = null
        progress = 100
        found.clear()
        canGoBack = false
        canGoForward = false
    }

    fun destroy() {
        web?.destroy()
        web = null
    }
}

private data class Site(val name: String, val note: String, val url: String)

private val sites = listOf(
    Site("Internet Archive", "Films, music, books and software", "https://archive.org"),
    Site("Project Gutenberg", "Free ebooks", "https://www.gutenberg.org"),
    Site("F-Droid", "Open source Android apps", "https://f-droid.org"),
    Site("Wikimedia Commons", "Free photos, audio and video", "https://commons.wikimedia.org"),
    Site("LibriVox", "Public domain audiobooks", "https://librivox.org"),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserScreen(vm: AppViewModel, browser: BrowserHolder) {
    var sheet by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    val url = browser.url
    var address by remember(url) { mutableStateOf(url.orEmpty()) }
    SideEffect { browser.onDownload = { if (it != null) vm.openAdd(it) else vm.say("This page builds the file itself, so it can't be downloaded here.") } }
    BackHandler(url != null) { if (browser.canGoBack) browser.back() else browser.home() }
    val go = { text: String -> focus.clearFocus(); browser.go(text) }

    Column(Modifier.fillMaxSize().statusBarsPadding().imePadding()) {
        TextField(
            address, { address = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            placeholder = { Text("Search or enter an address", maxLines = 1) }, singleLine = true, shape = MaterialTheme.shapes.extraLarge,
            leadingIcon = { Icon(Icons.Rounded.Search, null) },
            trailingIcon = {
                if (url != null) {
                    if (browser.progress < 100) IconButton({ browser.stop() }) { Icon(Icons.Rounded.Close, "Stop loading") }
                    else IconButton({ browser.reload() }) { Icon(Icons.Rounded.Refresh, "Reload") }
                }
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go, autoCorrectEnabled = false),
            keyboardActions = KeyboardActions(onGo = { go(address) }),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh, unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
            ),
        )
        if (url == null) {
            StartPage(go)
            return@Column
        }
        Box(Modifier.fillMaxWidth().height(3.dp)) {
            if (browser.progress < 100) LinearProgressIndicator({ browser.progress / 100f }, Modifier.fillMaxWidth())
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            key(browser.view()) {
                AndroidView(
                    factory = { browser.view().also { (it.parent as? ViewGroup)?.removeView(it) } },
                    modifier = Modifier.fillMaxSize(),
                )
            }
            if (browser.failed) Surface(Modifier.fillMaxSize()) {
                EmptyState(Icons.Rounded.CloudOff, "This page didn't load", "Check the address and your connection.", Modifier.wrapContentHeight()) {
                    Button({ browser.reload() }) { Text("Try again") }
                }
            }
            androidx.compose.animation.AnimatedVisibility(
                browser.found.isNotEmpty(), Modifier.align(Alignment.BottomEnd).padding(16.dp), enter = scaleIn(), exit = scaleOut(),
            ) {
                ExtendedFloatingActionButton(
                    onClick = { sheet = true }, containerColor = MaterialTheme.colorScheme.tertiary, contentColor = MaterialTheme.colorScheme.onTertiary,
                ) {
                    Icon(Icons.Rounded.Download, null)
                    Text(if (browser.found.size == 1) "1 file found" else "${browser.found.size} files found", Modifier.padding(start = 8.dp))
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), Arrangement.SpaceAround) {
            IconButton({ browser.back() }, enabled = browser.canGoBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
            IconButton({ browser.forward() }, enabled = browser.canGoForward) { Icon(Icons.AutoMirrored.Rounded.ArrowForward, "Forward") }
            IconButton({ browser.home() }) { Icon(Icons.Rounded.Home, "Start page") }
        }
    }

    if (sheet) ModalBottomSheet({ sheet = false }, containerColor = MaterialTheme.colorScheme.surface) {
        Text("Files on this page", Modifier.padding(horizontal = 24.dp, vertical = 8.dp), style = MaterialTheme.typography.headlineSmall)
        LazyColumn(contentPadding = PaddingValues(bottom = 32.dp)) {
            items(browser.found.toList()) { link ->
                val name = remember(link) { Http.fileName(null, null, link) }
                ListItem(
                    headlineContent = { Text(name, maxLines = 1, overflow = TextOverflow.MiddleEllipsis) },
                    supportingContent = { Text(Http.hostOf(link)) },
                    leadingContent = { IconTile(Category.of(name).icon) },
                    modifier = Modifier.clickable { sheet = false; vm.openAdd(browser.request(link)) },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                )
            }
        }
    }
}

@Composable
private fun StartPage(go: (String) -> Unit) {
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        item {
            Column(Modifier.padding(start = 8.dp, end = 8.dp, top = 16.dp, bottom = 16.dp), Arrangement.spacedBy(6.dp)) {
                Text("Browse and catch files", style = MaterialTheme.typography.headlineMedium)
                Text(
                    "Tap any download on a page and it opens here. Video and audio files that a page loads are listed too.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        items(sites) { site ->
            ListItem(
                headlineContent = { Text(site.name, style = MaterialTheme.typography.titleMedium) },
                supportingContent = { Text(site.note) },
                leadingContent = {
                    Surface(Modifier.size(44.dp), shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.primaryContainer) {
                        Box(contentAlignment = Alignment.Center) { Text(site.name.take(1), style = MaterialTheme.typography.titleLarge) }
                    }
                },
                modifier = Modifier.clip(MaterialTheme.shapes.medium).clickable { go(site.url) },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            )
        }
    }
}
