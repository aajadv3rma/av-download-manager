package com.agon.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.agon.app.data.DownloadEngine
import com.agon.app.data.Http
import com.agon.app.data.ThemeMode
import com.agon.app.ui.components.AddSheet
import com.agon.app.ui.screens.BrowserHolder
import com.agon.app.ui.screens.BrowserScreen
import com.agon.app.ui.screens.DetailScreen
import com.agon.app.ui.screens.DownloadsScreen
import com.agon.app.ui.screens.InsightsScreen
import com.agon.app.ui.screens.SettingsScreen
import com.agon.app.ui.theme.AgonAppTheme
import com.agon.app.viewmodel.AddRequest
import com.agon.app.viewmodel.AppViewModel

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()
    private var browser: BrowserHolder? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) handleIntent(intent)
        val holder = BrowserHolder(this).also { browser = it }
        setContent {
            val settings by DownloadEngine.settings.collectAsStateWithLifecycle()
            val dark = when (settings.theme) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            AgonAppTheme(dark) { MainApp(vm, holder) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    override fun onDestroy() {
        browser?.destroy()
        super.onDestroy()
    }

    private fun handleIntent(intent: Intent?) {
        if (intent == null) return
        val action = intent.action ?: return
        val rawUrl = when (action) {
            Intent.ACTION_VIEW -> intent.dataString ?: intent.getStringExtra(Intent.EXTRA_TEXT)
            Intent.ACTION_SEND -> intent.getStringExtra(Intent.EXTRA_TEXT)
            else -> null
        }
        val urls = Http.extractUrls(rawUrl.orEmpty())
        if (urls.isNotEmpty()) {
            val headers = extractHeaders(intent)
            vm.openAdd(AddRequest(urls.joinToString("\n"), headers))
        } else if (action == Intent.ACTION_SEND) {
            vm.say("There was no link in what you shared.")
        }
    }

    private fun extractHeaders(intent: Intent): Map<String, String> {
        val headers = mutableMapOf<String, String>()
        val bundle = intent.getBundleExtra("com.android.browser.headers")
        if (bundle != null) {
            for (key in bundle.keySet()) {
                val value = bundle.getString(key)
                if (!value.isNullOrBlank()) {
                    headers[key] = value
                }
            }
        }
        if (!headers.containsKey("User-Agent")) {
            intent.getStringExtra("user_agent")?.let { headers["User-Agent"] = it }
        }
        if (!headers.containsKey("Referer")) {
            intent.getStringExtra("android.intent.extra.REFERRER_NAME")?.let { headers["Referer"] = it }
                ?: intent.getStringExtra("referrer")?.let { headers["Referer"] = it }
        }
        return headers
    }
}

private data class Destination(val route: String, val label: String, val icon: ImageVector)

private val destinations = listOf(
    Destination("downloads", "Downloads", Icons.Rounded.Download),
    Destination("browser", "Browser", Icons.Rounded.Language),
    Destination("insights", "Insights", Icons.Rounded.BarChart),
    Destination("settings", "Settings", Icons.Rounded.Settings),
)

@Composable
fun MainApp(vm: AppViewModel, browser: BrowserHolder) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val request by vm.addRequest.collectAsStateWithLifecycle()
    val probe by vm.probe.collectAsStateWithLifecycle()
    val settings by vm.engine.settings.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }

    val context = LocalContext.current
    val permission = when {
        Build.VERSION.SDK_INT >= 33 -> Manifest.permission.POST_NOTIFICATIONS
        Build.VERSION.SDK_INT < 29 -> Manifest.permission.WRITE_EXTERNAL_STORAGE
        else -> null
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted && Build.VERSION.SDK_INT >= 33) vm.say("Progress notifications are off. Downloads still work.")
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            AnimatedVisibility(
                route == null || destinations.any { it.route == route },
                enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut(),
            ) {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                    destinations.forEach { d ->
                        NavigationBarItem(
                            selected = route == d.route,
                            onClick = {
                                nav.navigate(d.route) {
                                    popUpTo("downloads") { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(d.icon, null) },
                            label = { Text(d.label, maxLines = 1, softWrap = false, overflow = TextOverflow.Visible) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        NavHost(
            nav, "downloads", Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding),
            enterTransition = { fadeIn(tween(200)) }, exitTransition = { fadeOut(tween(120)) },
        ) {
            composable("downloads") { DownloadsScreen(vm) { nav.navigate("detail/$it") { launchSingleTop = true } } }
            composable("browser") { BrowserScreen(vm, browser) }
            composable("insights") { InsightsScreen(vm) }
            composable("settings") { SettingsScreen(vm) }
            composable(
                "detail/{id}",
                enterTransition = { slideInHorizontally(tween(280)) { it / 5 } + fadeIn(tween(200)) },
                popExitTransition = { slideOutHorizontally(tween(220)) { it / 5 } + fadeOut(tween(160)) },
            ) { DetailScreen(vm, it.arguments?.getString("id").orEmpty()) { nav.popBackStack("downloads", false) } }
        }
    }

    request?.let { r ->
        AddSheet(
            r, probe, settings.connections, onCheck = { vm.check(it, r.headers) }, onDismiss = vm::closeAdd,
            onAdd = { urls, name, connections, start ->
                if (permission != null && ContextCompat.checkSelfPermission(context, permission) != PackageManager.PERMISSION_GRANTED) launcher.launch(permission)
                // Page cookies only belong with the link they came from.
                val headers = if (urls == Http.extractUrls(r.text)) r.headers else emptyMap()
                vm.add(urls, name, headers, connections, start)
                if (route != "downloads") nav.navigate("downloads") { popUpTo("downloads") { inclusive = true } }
            },
        )
    }
}
