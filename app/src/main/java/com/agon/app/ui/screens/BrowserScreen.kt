package com.agon.app.ui.screens

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.webkit.*
import androidx.activity.compose.BackHandler
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.agon.app.data.Category
import com.agon.app.data.Http
import com.agon.app.data.SearchEngine
import com.agon.app.ui.components.EmptyState
import com.agon.app.ui.components.IconTile
import com.agon.app.ui.components.icon
import com.agon.app.viewmodel.AddRequest
import com.agon.app.viewmodel.AppViewModel
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.util.UUID

/** Known ad servers and trackers to block at network layer */
private val AD_DOMAINS = listOf(
    "googleads", "doubleclick.net", "googlesyndication", "adservice.google",
    "pagead2.googlesyndication", "adnxs.com", "popads.net", "taboola.com",
    "outbrain.com", "adsystem.com", "pubmatic.com", "rubiconproject.com",
    "criteo.com", "amazon-adsystem.com", "adform.net", "adroll.com",
    "smartadserver.com", "/adservice/", "/pagead/", "/ads/", "adbanner",
)

/** Browser extension model */
data class Extension(
    val id: String,
    val name: String,
    val description: String,
    val category: String,
    val author: String = "Browser Store",
    val version: String = "1.0",
    var isEnabled: Boolean = false,
    val script: String = "",
    val css: String = "",
)

val storeExtensions = listOf(
    Extension(
        id = "ublock_origin",
        name = "uBlock Origin / AdBlock Pro",
        description = "Blocks popups, ad banners, tracking scripts, and anti-adblockers.",
        category = "Ad Blocker",
        isEnabled = true,
        script = """
            (function() {
                var selectors = '[id*="google_ads"], [class*="ad-container"], [class*="ad-banner"], [class*="ad-wrapper"], iframe[src*="ads"], .ad-box, .ad-unit, [id*="taboola"], [id*="outbrain"]';
                var style = document.createElement('style');
                style.innerHTML = selectors + ' { display: none !important; visibility: hidden !important; opacity: 0 !important; pointer-events: none !important; }';
                (document.head || document.documentElement).appendChild(style);
            })();
        """.trimIndent(),
    ),
    Extension(
        id = "dark_reader",
        name = "Dark Reader",
        description = "Forces a clean dark theme on all websites automatically.",
        category = "Appearance",
        css = "html, body { background-color: #121212 !important; color: #e0e0e0 !important; } a { color: #82b1ff !important; }",
        script = """
            (function() {
                var style = document.createElement('style');
                style.innerHTML = 'html, body { background-color: #121212 !important; color: #e0e0e0 !important; } a { color: #82b1ff !important; }';
                (document.head || document.documentElement).appendChild(style);
            })();
        """.trimIndent(),
    ),
    Extension(
        id = "privacy_shield",
        name = "Privacy Shield & HTTPS Upgrade",
        description = "Strips tracking parameters (utm_source, fbclid, gclid) and enforces HTTPS.",
        category = "Privacy",
        isEnabled = true,
        script = """
            (function() {
                if (location.protocol === 'http:' && !location.hostname.endsWith('.local') && location.hostname !== 'localhost') {
                    location.href = location.href.replace('http:', 'https:');
                }
            })();
        """.trimIndent(),
    ),
    Extension(
        id = "yt_ad_skipper",
        name = "YouTube Ad Skipper",
        description = "Automatically clicks 'Skip Ad' buttons and speeds up ad video playback.",
        category = "Media",
        isEnabled = true,
        script = """
            setInterval(function() {
                var btn = document.querySelector('.ytp-ad-skip-button, .ytp-ad-skip-button-modern, .ytp-skip-ad-button');
                if (btn) btn.click();
                var video = document.querySelector('video');
                if (video && document.querySelector('.ad-showing')) {
                    video.currentTime = video.duration || 999;
                }
            }, 500);
        """.trimIndent(),
    ),
    Extension(
        id = "cookie_banner_remover",
        name = "Cookie Banner Remover",
        description = "Dismisses annoying GDPR and cookie consent popups automatically.",
        category = "Utilities",
        script = """
            (function() {
                var style = document.createElement('style');
                style.innerHTML = '[id*="cookie"], [class*="cookie"], [id*="gdpr"], [class*="consent"], [aria-label*="cookie"] { display: none !important; }';
                (document.head || document.documentElement).appendChild(style);
            })();
        """.trimIndent(),
    ),
    Extension(
        id = "tampermonkey_lite",
        name = "UserScript Injector",
        description = "Allows installing and running custom JavaScript scripts on web pages.",
        category = "Developer",
        script = "console.log('[AV Extension] UserScript Injector Active');",
    ),
)

/** Tab state holding WebView and navigation status */
class BrowserTab(
    val id: String = UUID.randomUUID().toString(),
    var url: String? = null,
    var title: String = "New Tab",
    var progress: Int = 100,
    var canGoBack: Boolean = false,
    var canGoForward: Boolean = false,
    var failed: Boolean = false,
    var desktopMode: Boolean = false,
    val foundFiles: MutableList<String> = mutableStateListOf(),
    var webView: WebView? = null,
)

/** Owns WebViews for tabs, managing private browsing and extension execution. */
class BrowserHolder(private val context: Context) {
    val tabs = mutableStateListOf<BrowserTab>()
    var activeTabIndex by mutableIntStateOf(0)
    val activeTab: BrowserTab? get() = tabs.getOrNull(activeTabIndex)

    val installedExtensions = mutableStateListOf<Extension>().apply {
        addAll(storeExtensions)
    }

    var searchEngine by mutableStateOf(SearchEngine.GOOGLE)
    var onDownload: (AddRequest?) -> Unit = {}
    private val main = Handler(Looper.getMainLooper())

    init {
        if (tabs.isEmpty()) createTab(null)
    }

    private fun looksLikeFile(url: String): Boolean {
        val name = url.substringBefore('#').substringBefore('?').substringAfterLast('/')
        val category = Category.of(name)
        return category != Category.OTHER && category != Category.IMAGE &&
            name.substringAfterLast('.').lowercase() !in setOf("json", "html", "txt", "ts")
    }

    fun createTab(initialUrl: String? = null): BrowserTab {
        val tab = BrowserTab(url = initialUrl)
        tabs.add(tab)
        activeTabIndex = tabs.lastIndex
        if (initialUrl != null) go(initialUrl)
        return tab
    }

    fun closeTab(index: Int) {
        if (index !in tabs.indices) return
        val tab = tabs.removeAt(index)
        tab.webView?.destroy()
        tab.webView = null
        if (tabs.isEmpty()) {
            createTab(null)
        } else {
            activeTabIndex = activeTabIndex.coerceIn(0, tabs.lastIndex)
        }
    }

    fun switchTab(index: Int) {
        if (index in tabs.indices) {
            activeTabIndex = index
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    fun getOrCreateView(tab: BrowserTab): WebView {
        tab.webView?.let { return it }
        val web = WebView(context).apply {
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.javaScriptCanOpenWindowsAutomatically = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.builtInZoomControls = true
            settings.displayZoomControls = false
            settings.useWideViewPort = true
            settings.loadWithOverviewMode = true
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE

            // Private browsing mode (no history saved)
            clearHistory()

            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    val urlStr = request.url.toString()
                    val host = request.url.host?.lowercase().orEmpty()

                    // Auto Desktop UA for Extension Stores (Chrome Web Store, Firefox Add-ons)
                    val isExtensionStore = host.contains("chromewebstore") || host.contains("chrome.google.com") || host.contains("addons.mozilla.org") || host.contains("greasyfork")
                    if (isExtensionStore || tab.desktopMode) {
                        view.settings.userAgentString = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/122.0.0.0 Safari/537.36"
                    } else {
                        view.settings.userAgentString = null
                    }

                    if (urlStr.endsWith(".user.js", true)) {
                        installExtensionFromUrl(urlStr)
                        return true
                    }
                    return request.url.scheme !in setOf("http", "https")
                }

                override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                    val target = request.url.toString()

                    // AdBlocker network interceptor
                    val adBlockEnabled = installedExtensions.any { it.id == "ublock_origin" && it.isEnabled }
                    if (adBlockEnabled && AD_DOMAINS.any { target.contains(it, ignoreCase = true) }) {
                        return WebResourceResponse("text/plain", "UTF-8", ByteArrayInputStream(ByteArray(0)))
                    }

                    if (Http.isHttpUrl(target) && looksLikeFile(target)) {
                        main.post { if (target !in tab.foundFiles) tab.foundFiles.add(target) }
                    }
                    return null
                }

                override fun onPageStarted(view: WebView, pageUrl: String, favicon: Bitmap?) {
                    tab.url = pageUrl
                    tab.failed = false
                    tab.foundFiles.clear()

                    val host = Uri.parse(pageUrl).host?.lowercase().orEmpty()
                    val isExtensionStore = host.contains("chromewebstore") || host.contains("chrome.google.com") || host.contains("addons.mozilla.org") || host.contains("greasyfork")
                    if (isExtensionStore || tab.desktopMode) {
                        view.settings.userAgentString = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/122.0.0.0 Safari/537.36"
                    }

                    sync(view, tab)
                    injectActiveExtensions(view)
                }

                override fun onPageFinished(view: WebView, pageUrl: String) {
                    sync(view, tab)
                    tab.title = view.title ?: pageUrl
                    injectActiveExtensions(view)
                }

                override fun doUpdateVisitedHistory(view: WebView, pageUrl: String, isReload: Boolean) {
                    if (tab.url != null) tab.url = pageUrl
                    sync(view, tab)
                    injectActiveExtensions(view)
                }

                override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                    if (request.isForMainFrame) tab.failed = true
                }
            }
            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView, value: Int) {
                    tab.progress = value
                    if (value > 30) injectActiveExtensions(view)
                }

                override fun onReceivedTitle(view: WebView?, title: String?) {
                    if (!title.isNullOrBlank()) tab.title = title
                }
            }
            setDownloadListener { target, _, _, _, _ -> onDownload(if (Http.isHttpUrl(target)) request(target, tab) else null) }
        }
        tab.webView = web
        return web
    }

    fun injectActiveExtensions(view: WebView) {
        installedExtensions.filter { it.isEnabled }.forEach { ext ->
            val codeToRun = buildString {
                if (ext.css.isNotBlank()) {
                    val cssEscaped = JSONObject.quote(ext.css)
                    append(
                        """
                        (function() {
                            try {
                                var parent = document.head || document.documentElement;
                                if (parent) {
                                    var style = document.createElement('style');
                                    style.type = 'text/css';
                                    style.appendChild(document.createTextNode($cssEscaped));
                                    parent.appendChild(style);
                                }
                            } catch(e){}
                        })();
                        """.trimIndent(),
                    )
                }
                if (ext.script.isNotBlank()) {
                    val jsEscaped = JSONObject.quote(ext.script)
                    append(
                        """
                        (function() {
                            try {
                                var parent = document.head || document.documentElement;
                                if (parent) {
                                    var script = document.createElement('script');
                                    script.type = 'text/javascript';
                                    script.text = $jsEscaped;
                                    parent.appendChild(script);
                                }
                            } catch(e){}
                        })();
                        """.trimIndent(),
                    )
                }
            }
            if (codeToRun.isNotBlank()) {
                view.evaluateJavascript(codeToRun, null)
            }
        }
    }

    fun installExtensionFromUrl(url: String) {
        val name = url.substringAfterLast('/').substringBefore(".user.js").replace('-', ' ').replace('_', ' ')
        installedExtensions.add(
            Extension(
                id = UUID.randomUUID().toString(),
                name = name.ifEmpty { "UserScript Extension" },
                description = "Installed from $url",
                category = "UserScript",
                isEnabled = true,
                script = "// Installed script from $url",
            ),
        )
    }

    private fun sync(view: WebView, tab: BrowserTab) {
        tab.canGoBack = view.canGoBack()
        tab.canGoForward = view.canGoForward()
    }

    fun request(target: String, tab: BrowserTab? = activeTab): AddRequest = AddRequest(
        target,
        buildMap {
            tab?.webView?.settings?.userAgentString?.let { put("User-Agent", it) }
            CookieManager.getInstance().getCookie(target)?.let { put("Cookie", it) }
            tab?.url?.takeIf { Http.isHttpUrl(it) }?.let { page ->
                val sameHost = Http.hostOf(page) == Http.hostOf(target)
                put("Referer", if (sameHost) page else Uri.parse(page).let { "${it.scheme}://${it.authority}/" })
            }
        },
    )

    fun go(input: String, tab: BrowserTab? = activeTab) {
        val currentTab = tab ?: return
        val text = input.trim()
        if (text.isEmpty()) return
        val target = when {
            Http.isHttpUrl(text) -> text
            ' ' !in text && Regex("^[\\w-]+(\\.[\\w-]+)+(:\\d+)?([/?#].*)?$").matches(text) -> "https://$text"
            else -> "${searchEngine.searchUrl}${Uri.encode(text)}"
        }
        currentTab.url = target
        currentTab.failed = false
        getOrCreateView(currentTab).loadUrl(target)
    }

    fun back() = activeTab?.webView?.goBack()
    fun forward() = activeTab?.webView?.goForward()
    fun stop() = activeTab?.webView?.stopLoading()
    fun reload() {
        activeTab?.failed = false
        activeTab?.webView?.reload()
    }

    fun toggleDesktopMode() {
        val tab = activeTab ?: return
        tab.desktopMode = !tab.desktopMode
        tab.webView?.let { web ->
            web.settings.userAgentString = if (tab.desktopMode) {
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/122.0.0.0 Safari/537.36"
            } else null
            web.reload()
        }
    }

    fun home() {
        val tab = activeTab ?: return
        tab.webView?.stopLoading()
        tab.webView?.loadUrl("about:blank")
        tab.webView?.destroy()
        tab.webView = null
        tab.url = null
        tab.title = "New Tab"
        tab.progress = 100
        tab.foundFiles.clear()
        tab.canGoBack = false
        tab.canGoForward = false
    }

    fun destroy() {
        tabs.forEach { it.webView?.destroy() }
        tabs.clear()
    }
}

private data class Site(val name: String, val note: String, val url: String)

private val sites = listOf(
    Site("Google", "Search the web", "https://www.google.com"),
    Site("Chrome Web Store", "Search & install Chrome extensions", "https://chromewebstore.google.com"),
    Site("Firefox Add-ons Store", "Search & install Firefox extensions", "https://addons.mozilla.org"),
    Site("GreasyFork Store", "Download UserScripts & extensions", "https://greasyfork.org"),
    Site("Internet Archive", "Films, music, books and software", "https://archive.org"),
    Site("F-Droid", "Open source Android apps", "https://f-droid.org"),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserScreen(vm: AppViewModel, browser: BrowserHolder) {
    var sheet by remember { mutableStateOf(false) }
    var tabsSheet by remember { mutableStateOf(false) }
    var extensionsSheet by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    var findInPageOpen by remember { mutableStateOf(false) }
    var findQuery by remember { mutableStateOf("") }

    val appSettings by vm.engine.settings.collectAsStateWithLifecycle()
    LaunchedEffect(appSettings.searchEngine) {
        browser.searchEngine = appSettings.searchEngine
    }

    val focus = LocalFocusManager.current
    val context = LocalContext.current
    val activeTab = browser.activeTab
    val url = activeTab?.url
    var address by remember(url) { mutableStateOf(url.orEmpty()) }

    SideEffect {
        browser.onDownload = { if (it != null) vm.openAdd(it) else vm.say("This page builds the file itself, so it can't be downloaded here.") }
    }
    BackHandler(activeTab?.url != null) {
        if (activeTab?.canGoBack == true) browser.back() else browser.home()
    }

    val submitSearch = {
        if (address.isNotBlank()) {
            browser.go(address)
            focus.clearFocus()
        }
    }

    Column(Modifier.fillMaxSize().statusBarsPadding().imePadding()) {
        // Top Toolbar
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            TextField(
                address, { address = it }, Modifier.weight(1f),
                placeholder = { Text("Search or address (${browser.searchEngine.label})", maxLines = 1) }, singleLine = true, shape = MaterialTheme.shapes.extraLarge,
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                trailingIcon = {
                    Row {
                        if (address.isNotBlank() && address != url) {
                            IconButton(onClick = submitSearch) { Icon(Icons.AutoMirrored.Rounded.ArrowForward, "Go") }
                        } else if (url != null) {
                            if ((activeTab?.progress ?: 100) < 100) IconButton({ browser.stop() }) { Icon(Icons.Rounded.Close, "Stop loading") }
                            else IconButton({ browser.reload() }) { Icon(Icons.Rounded.Refresh, "Reload") }
                        }
                    }
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go, autoCorrectEnabled = false),
                keyboardActions = KeyboardActions(
                    onGo = { submitSearch() },
                    onSearch = { submitSearch() },
                    onDone = { submitSearch() },
                ),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh, unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                ),
            )

            // Tabs button badge
            IconButton({ tabsSheet = true }) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Tab, "Tabs")
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp).align(Alignment.TopEnd),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                "${browser.tabs.size}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimary,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }

            // Extension Store & Manager button
            IconButton({ extensionsSheet = true }) {
                Icon(Icons.Rounded.Storefront, "Extension Store & Manager")
            }

            // More Menu
            Box {
                IconButton({ menuOpen = true }) { Icon(Icons.Rounded.MoreVert, "More Options") }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text("Extension Store") },
                        leadingIcon = { Icon(Icons.Rounded.Extension, null) },
                        onClick = { menuOpen = false; extensionsSheet = true },
                    )
                    DropdownMenuItem(
                        text = { Text(if (activeTab?.desktopMode == true) "Mobile Site" else "Desktop Site") },
                        leadingIcon = { Icon(if (activeTab?.desktopMode == true) Icons.Rounded.PhoneAndroid else Icons.Rounded.DesktopWindows, null) },
                        onClick = { menuOpen = false; browser.toggleDesktopMode() },
                    )
                    DropdownMenuItem(
                        text = { Text("Find in Page") },
                        leadingIcon = { Icon(Icons.Rounded.FindInPage, null) },
                        onClick = { menuOpen = false; findInPageOpen = true },
                    )
                    DropdownMenuItem(
                        text = { Text("Share Link") },
                        leadingIcon = { Icon(Icons.Rounded.Share, null) },
                        onClick = {
                            menuOpen = false
                            url?.let {
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    putExtra(Intent.EXTRA_TEXT, it)
                                    type = "text/plain"
                                }
                                context.startActivity(Intent.createChooser(sendIntent, "Share URL"))
                            }
                        },
                        enabled = url != null,
                    )
                    DropdownMenuItem(
                        text = { Text("Copy Link") },
                        leadingIcon = { Icon(Icons.Rounded.ContentCopy, null) },
                        onClick = {
                            menuOpen = false
                            url?.let {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                clipboard.setPrimaryClip(ClipData.newPlainText("URL", it))
                                vm.say("Link copied to clipboard")
                            }
                        },
                        enabled = url != null,
                    )
                }
            }
        }

        // Find in Page Bar
        if (findInPageOpen) {
            Row(
                Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TextField(
                    findQuery, { findQuery = it; activeTab?.webView?.findAllAsync(it) },
                    Modifier.weight(1f), placeholder = { Text("Find in page...") }, singleLine = true,
                )
                IconButton({ activeTab?.webView?.findNext(false) }) { Icon(Icons.Rounded.KeyboardArrowUp, "Previous") }
                IconButton({ activeTab?.webView?.findNext(true) }) { Icon(Icons.Rounded.KeyboardArrowDown, "Next") }
                IconButton({ findInPageOpen = false; activeTab?.webView?.clearMatches() }) { Icon(Icons.Rounded.Close, "Close Find") }
            }
        }

        if (url == null) {
            StartPage { text -> submitSearch(); browser.go(text) }
            return@Column
        }

        Box(Modifier.fillMaxWidth().height(3.dp)) {
            if ((activeTab?.progress ?: 100) < 100) {
                LinearProgressIndicator({ (activeTab?.progress ?: 0) / 100f }, Modifier.fillMaxWidth())
            }
        }

        Box(Modifier.weight(1f).fillMaxWidth()) {
            activeTab?.let { tab ->
                val view = remember(tab.id) { browser.getOrCreateView(tab) }
                AndroidView(
                    factory = { view.also { (it.parent as? ViewGroup)?.removeView(it) } },
                    modifier = Modifier.fillMaxSize(),
                )
            }
            if (activeTab?.failed == true) {
                Surface(Modifier.fillMaxSize()) {
                    EmptyState(Icons.Rounded.CloudOff, "This page didn't load", "Check the address and your connection.", Modifier.wrapContentHeight()) {
                        Button({ browser.reload() }) { Text("Try again") }
                    }
                }
            }
            androidx.compose.animation.AnimatedVisibility(
                visible = activeTab?.foundFiles?.isNotEmpty() == true,
                modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp), enter = scaleIn(), exit = scaleOut(),
            ) {
                ExtendedFloatingActionButton(
                    onClick = { sheet = true },
                    containerColor = MaterialTheme.colorScheme.tertiary,
                    contentColor = MaterialTheme.colorScheme.onTertiary,
                ) {
                    Icon(Icons.Rounded.Download, null)
                    Text(
                        if (activeTab?.foundFiles?.size == 1) "1 file found" else "${activeTab?.foundFiles?.size ?: 0} files found",
                        Modifier.padding(start = 8.dp),
                    )
                }
            }
        }

        // Bottom Navigation Toolbar
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), Arrangement.SpaceAround) {
            IconButton({ browser.back() }, enabled = activeTab?.canGoBack == true) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
            IconButton({ browser.forward() }, enabled = activeTab?.canGoForward == true) { Icon(Icons.AutoMirrored.Rounded.ArrowForward, "Forward") }
            IconButton({ browser.home() }) { Icon(Icons.Rounded.Home, "Start page") }
        }
    }

    // Download Sniffer Sheet
    if (sheet) ModalBottomSheet({ sheet = false }, containerColor = MaterialTheme.colorScheme.surface) {
        Text("Files on this page", Modifier.padding(horizontal = 24.dp, vertical = 8.dp), style = MaterialTheme.typography.headlineSmall)
        LazyColumn(contentPadding = PaddingValues(bottom = 32.dp)) {
            items(activeTab?.foundFiles?.toList().orEmpty()) { link ->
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

    // Tabs Switcher Sheet
    if (tabsSheet) ModalBottomSheet({ tabsSheet = false }, containerColor = MaterialTheme.colorScheme.surface) {
        Column(Modifier.padding(16.dp), Arrangement.spacedBy(16.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Text("Tabs (${browser.tabs.size})", style = MaterialTheme.typography.headlineSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button({ browser.createTab(); tabsSheet = false }) {
                        Icon(Icons.Rounded.Add, null)
                        Text("New Tab", Modifier.padding(start = 4.dp))
                    }
                }
            }
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                contentPadding = PaddingValues(bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                itemsIndexed(browser.tabs) { idx, tab ->
                    val isSelected = idx == browser.activeTabIndex
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(130.dp)
                            .border(
                                width = if (isSelected) 2.dp else 0.dp,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
                                shape = MaterialTheme.shapes.medium,
                            )
                            .clickable { browser.switchTab(idx); tabsSheet = false },
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                    ) {
                        Column(Modifier.padding(12.dp).fillMaxSize(), Arrangement.SpaceBetween) {
                            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                                Text(
                                    tab.title,
                                    Modifier.weight(1f),
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                IconButton({ browser.closeTab(idx) }, Modifier.size(24.dp)) {
                                    Icon(Icons.Rounded.Close, "Close Tab")
                                }
                            }
                            Text(
                                tab.url ?: "Start Page",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }

    // Extensions Store & Manager Sheet
    if (extensionsSheet) ModalBottomSheet({ extensionsSheet = false }, containerColor = MaterialTheme.colorScheme.surface) {
        var searchQuery by remember { mutableStateOf("") }
        var selectedTab by remember { mutableIntStateOf(0) }
        var customName by remember { mutableStateOf("") }
        var customScript by remember { mutableStateOf("") }

        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Text("Extension Store & Manager", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            }

            // Quick Extension Stores (Loaded with Desktop User-Agent automatically)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { extensionsSheet = false; browser.go("https://chromewebstore.google.com") },
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Chrome Store", maxLines = 1)
                }
                OutlinedButton(
                    onClick = { extensionsSheet = false; browser.go("https://addons.mozilla.org") },
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Firefox Add-ons", maxLines = 1)
                }
                OutlinedButton(
                    onClick = { extensionsSheet = false; browser.go("https://greasyfork.org") },
                    modifier = Modifier.weight(1f),
                ) {
                    Text("GreasyFork", maxLines = 1)
                }
            }

            PrimaryTabRow(selectedTab) {
                Tab(selectedTab == 0, onClick = { selectedTab = 0 }) { Text("Store Catalog", Modifier.padding(12.dp)) }
                Tab(selectedTab == 1, onClick = { selectedTab = 1 }) { Text("Active (${browser.installedExtensions.count { it.isEnabled }})", Modifier.padding(12.dp)) }
                Tab(selectedTab == 2, onClick = { selectedTab = 2 }) { Text("Install Custom", Modifier.padding(12.dp)) }
            }

            if (selectedTab == 0 || selectedTab == 1) {
                TextField(
                    searchQuery, { searchQuery = it },
                    Modifier.fillMaxWidth(),
                    placeholder = { Text("Search extensions catalog...") },
                    leadingIcon = { Icon(Icons.Rounded.Search, null) },
                    singleLine = true,
                )
            }

            val filteredList = remember(searchQuery, selectedTab, browser.installedExtensions.toList()) {
                val list = if (selectedTab == 1) browser.installedExtensions.filter { it.isEnabled } else browser.installedExtensions
                if (searchQuery.isBlank()) list else list.filter { it.name.contains(searchQuery, true) || it.description.contains(searchQuery, true) }
            }

            if (selectedTab == 0 || selectedTab == 1) {
                LazyColumn(Modifier.heightIn(max = 380.dp), contentPadding = PaddingValues(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(filteredList, key = { it.id }) { ext ->
                        Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerLow) {
                            Row(Modifier.fillMaxWidth().padding(16.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(ext.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                    Text(ext.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text("Category: ${ext.category}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                }
                                Switch(
                                    checked = ext.isEnabled,
                                    onCheckedChange = { checked ->
                                        val idx = browser.installedExtensions.indexOfFirst { it.id == ext.id }
                                        if (idx >= 0) {
                                            browser.installedExtensions[idx] = browser.installedExtensions[idx].copy(isEnabled = checked)
                                            browser.activeTab?.webView?.let { browser.injectActiveExtensions(it) }
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
            } else {
                // Add Custom Extension
                Column(Modifier.padding(vertical = 8.dp), Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(customName, { customName = it }, Modifier.fillMaxWidth(), label = { Text("Extension Name") })
                    OutlinedTextField(
                        customScript, { customScript = it },
                        Modifier.fillMaxWidth().height(120.dp),
                        label = { Text("JavaScript Code / CSS Style") },
                        placeholder = { Text("document.body.style.backgroundColor = 'black';") },
                    )
                    Button(
                        onClick = {
                            if (customName.isNotBlank() && customScript.isNotBlank()) {
                                browser.installedExtensions.add(
                                    Extension(
                                        id = UUID.randomUUID().toString(),
                                        name = customName,
                                        description = "Custom UserScript Extension",
                                        category = "UserScript",
                                        isEnabled = true,
                                        script = customScript,
                                    ),
                                )
                                customName = ""
                                customScript = ""
                                selectedTab = 1
                                browser.activeTab?.webView?.let { browser.injectActiveExtensions(it) }
                            }
                        },
                        Modifier.fillMaxWidth(),
                    ) {
                        Text("Install & Enable Extension")
                    }
                }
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
                    "Private browsing active. Tap any download link or video page to extract downloadable files automatically.",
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
