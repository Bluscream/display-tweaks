package io.github.bluscream.devicetweaks.ui

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.bluscream.devicetweaks.R
import io.github.bluscream.devicetweaks.help.ABOUT
import io.github.bluscream.devicetweaks.mqtt.MqttService
import io.github.bluscream.devicetweaks.network.NetworkService
import io.github.bluscream.devicetweaks.overlay.Effects
import io.github.bluscream.devicetweaks.overlay.EffectsService
import io.github.bluscream.devicetweaks.overlay.coveredEnds
import io.github.bluscream.devicetweaks.overlay.hiddenEdges

class MainActivity : ComponentActivity() {
    private val model: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { DeviceTweaksTheme { Consent(onLeave = ::finish) { AppRoot(model) } } }
    }

    override fun onStart() {
        super.onStart()
        // In case Android ended it.
        MqttService.update(this)
        NetworkService.update(this)
    }

    override fun onStop() {
        super.onStop()
        // A slider that was let go outside of the app.
        model.endPreview()
    }

    /** Not when it starts: a prompt over the app, such as Dhizuku's, only pauses it. */
    override fun onResume() {
        super.onResume()
        // Permissions and overrides can change while another app is in front.
        model.refresh()
        if (model.apps.value != null) model.listApps()
    }
}

private enum class Page(@param:StringRes val title: Int, val icon: ImageVector) {
    DISPLAY(R.string.page_display, Icons.Rounded.Smartphone),
    LOCK(R.string.page_lock, Icons.Rounded.Lock),
    PRIVACY(R.string.page_privacy, Icons.Rounded.PrivacyTip),
    TWEAKS(R.string.page_tweaks, Icons.Rounded.Tune),
    AUDIO(R.string.page_audio, Icons.AutoMirrored.Rounded.VolumeUp),
    APPS(R.string.page_apps, Icons.Rounded.Apps),
    /** Only on a Quest. */
    VR(R.string.page_vr, Icons.Rounded.ViewInAr),
    SETTINGS(R.string.page_settings, Icons.Rounded.Settings),
    HELP(R.string.page_help, Icons.AutoMirrored.Rounded.HelpOutline),
    ABOUT(R.string.page_about, Icons.Rounded.Info),
}

/** Keeps every control on the part of the screen that a zoom leaves visible, also in a window that fills only some of it. */
@Composable
private fun zoomPadding(effects: Effects, service: EffectsService.Status): PaddingValues {
    if (!service.running || effects.zoomPercent == 0) return PaddingValues()
    val window = LocalWindowInfo.current.containerSize
    val view = LocalView.current
    val screen = view.context.getSystemService(WindowManager::class.java).maximumWindowMetrics.bounds
    val corner = IntArray(2).also(view::getLocationOnScreen)
    val hidden = hiddenEdges(effects, service.zoomPinned)
    val (left, right) = coveredEnds(screen.width(), hidden.left, hidden.right, corner[0], window.width)
    val (top, bottom) = coveredEnds(screen.height(), hidden.top, hidden.bottom, corner[1], window.height)
    return with(LocalDensity.current) { PaddingValues.Absolute(left.toDp(), top.toDp(), right.toDp(), bottom.toDp()) }
}

@Composable
private fun AppRoot(model: MainViewModel) {
    val state by model.state.collectAsStateWithLifecycle()
    val effects by model.effects.collectAsStateWithLifecycle()
    val automation by model.automation.collectAsStateWithLifecycle()
    val night by model.night.collectAsStateWithLifecycle()
    val service by EffectsService.status.collectAsStateWithLifecycle()
    var page by rememberSaveable { mutableStateOf(Page.DISPLAY) }
    // Kept here, so that it survives a visit to another page.
    var displayTab by rememberSaveable { mutableStateOf(DisplayTab.SCREEN) }
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(state.message) {
        state.message?.let {
            snackbar.showSnackbar(it)
            model.messageShown()
        }
    }
    val apps by model.apps.collectAsStateWithLifecycle()
    var search by rememberSaveable { mutableStateOf("") }
    val appList = rememberLazyListState()
    // Again on every visit, because apps come and go.
    LaunchedEffect(page) { if (page == Page.APPS) model.listApps() }
    val app = state.app.takeIf { page == Page.APPS }
    var helpPage by rememberSaveable { mutableStateOf<String?>(null) }
    // Where a card's "?" was tapped, and how far down, so that Back leads there again.
    var cameFrom by rememberSaveable { mutableStateOf<Page?>(null) }
    var cameFromPosition by rememberSaveable { mutableIntStateOf(0) }
    val openSettings = {
        cameFrom = null
        page = Page.SETTINGS
    }
    // Every page starts at its own top.
    val scroll = key(page, app?.app?.packageName, helpPage) { rememberScrollState(if (page == cameFrom) cameFromPosition else 0) }
    val openHelp = { name: String ->
        page = if (name == ABOUT) Page.ABOUT else Page.HELP
        if (name != ABOUT) helpPage = name
    }
    val leaveHelp = {
        helpPage = null
        cameFrom?.let { page = it }
        Unit
    }
    val visible = zoomPadding(effects, service)
    val pages = Page.entries.filter { it != Page.VR || state.vr != null }
    ScrollingNavigation(pages.size, pages.indexOf(page), Modifier.padding(visible), items = {
        pages.forEach { entry ->
            item(
                selected = page == entry,
                onClick = {
                    // A second tap leads back to the list of pages.
                    if (entry == Page.HELP && page == entry) helpPage = null
                    cameFrom = null
                    page = entry
                },
                icon = { Icon(entry.icon, contentDescription = null) },
                label = { Text(stringResource(entry.title), maxLines = 1) },
            )
        }
    }) {
        Scaffold(snackbarHost = { SnackbarHost(snackbar) }) { insets ->
            Box(Modifier.fillMaxSize().padding(insets), contentAlignment = Alignment.TopCenter) {
                if (page == Page.APPS && app == null) {
                    Column(Modifier.fillMaxSize().padding(16.dp), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
                        Text(stringResource(page.title), Modifier.fillMaxWidth(), style = MaterialTheme.typography.headlineMedium)
                        AppList(apps, search, { search = it }, appList, onOpen = model::openApp)
                    }
                    return@Box
                }
                Column(
                    Modifier.fillMaxWidth().verticalScroll(scroll).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (app == null) Text(stringResource(page.title), style = MaterialTheme.typography.headlineMedium)
                    val links = CardLinks(
                        state.access,
                        openHelp = {
                            cameFromPosition = scroll.value
                            cameFrom = page
                            openHelp(it)
                        },
                        openAccess = openSettings,
                    )
                    CompositionLocalProvider(LocalCardLinks provides links) {
                        when (page) {
                            Page.DISPLAY -> DisplayTabs(
                                displayTab, { displayTab = it }, state, effects, night, service, model, openSettings,
                            )
                            Page.LOCK -> CardGrid { LockPage(effects, service, model) }
                            Page.PRIVACY -> CardGrid { PrivacyPage(state, model, openSettings) }
                            Page.TWEAKS -> CardGrid { TweaksPage(state, model, openSettings) }
                            Page.AUDIO -> CardGrid { AudioPage(state, model) }
                            Page.APPS -> app?.let {
                                AppDetails(it, state.access, model, openSettings)
                            }
                            Page.VR -> state.vr?.let { vr -> CardGrid { VrPage(vr, state, model, openSettings) } }
                            Page.SETTINGS -> CardGrid { SettingsPage(state.access, service.running, automation, model) }
                            Page.HELP -> HelpContent(helpPage, {
                            helpPage = it
                            cameFrom = null
                        }, leaveHelp, openHelp, model::openPage)
                            Page.ABOUT -> AboutContent(openHelp, model::openPage)
                        }
                    }
                }
            }
        }
    }
    // Otherwise the service asks, above its own overlays and also outside of the app.
    if (!service.running || state.vr != null) state.secondsLeft?.let { ConfirmDialog(it, visible, onKeep = model::confirm, onUndo = model::undo) }
}
