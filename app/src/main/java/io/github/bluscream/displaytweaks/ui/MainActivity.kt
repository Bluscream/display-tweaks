package io.github.bluscream.displaytweaks.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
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
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.bluscream.displaytweaks.R
import io.github.bluscream.displaytweaks.overlay.EffectsService

class MainActivity : ComponentActivity() {
    private val model: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { DisplayTweaksTheme { AppRoot(model) } }
    }

    override fun onStart() {
        super.onStart()
        // Permissions and overrides can change while another app is in front.
        model.refresh()
    }
}

private enum class Page(@param:StringRes val title: Int, val icon: ImageVector) {
    DISPLAY(R.string.page_display, Icons.Rounded.Smartphone),
    LOCK(R.string.page_lock, Icons.Rounded.Lock),
    PRIVACY(R.string.page_privacy, Icons.Rounded.PrivacyTip),
    TWEAKS(R.string.page_tweaks, Icons.Rounded.Tune),
    /** Only on a Quest. */
    VR(R.string.page_vr, Icons.Rounded.ViewInAr),
    SETTINGS(R.string.page_settings, Icons.Rounded.Settings),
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
    // Every page starts at its own top.
    val scroll = key(page) { rememberScrollState() }
    NavigationSuiteScaffold(
        navigationSuiteItems = {
            Page.entries.filter { it != Page.VR || state.vr != null }.forEach { entry ->
                item(
                    selected = page == entry,
                    onClick = { page = entry },
                    icon = { Icon(entry.icon, contentDescription = null) },
                    label = { Text(stringResource(entry.title)) },
                )
            }
        },
    ) {
        Scaffold(snackbarHost = { SnackbarHost(snackbar) }) { insets ->
            Box(Modifier.fillMaxSize().padding(insets), contentAlignment = Alignment.TopCenter) {
                Column(
                    Modifier.fillMaxWidth().verticalScroll(scroll).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(stringResource(page.title), style = MaterialTheme.typography.headlineMedium)
                    when (page) {
                        Page.DISPLAY -> DisplayTabs(
                            displayTab, { displayTab = it }, state, effects, night, service, model,
                        ) { page = Page.SETTINGS }
                        Page.LOCK -> CardGrid { LockPage(effects, service, model) }
                        Page.PRIVACY -> CardGrid { PrivacyPage(state, model) { page = Page.SETTINGS } }
                        Page.TWEAKS -> CardGrid { TweaksPage(state, model) }
                        Page.VR -> state.vr?.let { vr -> CardGrid { VrPage(vr, state, model) { page = Page.SETTINGS } } }
                        Page.SETTINGS -> CardGrid { SettingsPage(state.access, service.running, automation, model) }
                    }
                }
            }
        }
    }
    state.secondsLeft?.let { ConfirmDialog(it, onKeep = model::confirm, onUndo = model::undo) }
}
