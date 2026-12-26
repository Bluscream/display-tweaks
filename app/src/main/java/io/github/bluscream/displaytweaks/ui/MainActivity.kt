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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
    LIGHT(R.string.page_light, Icons.Rounded.LightMode),
    MODES(R.string.page_modes, Icons.Rounded.Bedtime),
    PRIVACY(R.string.page_privacy, Icons.Rounded.PrivacyTip),
    TWEAKS(R.string.page_tweaks, Icons.Rounded.Tune),
    ACCESS(R.string.page_access, Icons.Rounded.Key),
}

@Composable
private fun AppRoot(model: MainViewModel) {
    val state by model.state.collectAsStateWithLifecycle()
    val effects by model.effects.collectAsStateWithLifecycle()
    val night by model.night.collectAsStateWithLifecycle()
    val service by EffectsService.status.collectAsStateWithLifecycle()
    var page by rememberSaveable { mutableStateOf(Page.DISPLAY) }
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(state.message) {
        state.message?.let {
            snackbar.showSnackbar(it)
            model.messageShown()
        }
    }
    NavigationSuiteScaffold(
        navigationSuiteItems = {
            // Access has its own button: five entries are the most a bottom bar has room for.
            (Page.entries - Page.ACCESS).forEach { entry ->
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
                    Modifier.widthIn(max = 720.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(page.title), Modifier.weight(1f),
                            style = MaterialTheme.typography.headlineMedium,
                        )
                        IconButton(onClick = { page = Page.ACCESS }) {
                            Icon(Page.ACCESS.icon, stringResource(Page.ACCESS.title))
                        }
                    }
                    when (page) {
                        Page.DISPLAY -> DisplayPage(state, model, onOpenAccess = { page = Page.ACCESS })
                        Page.LIGHT -> LightPage(state, effects, service.running, model)
                        Page.MODES -> {
                            NightSection(night, state.access, service.running, model)
                            LockPage(effects, service, model)
                        }
                        Page.PRIVACY -> PrivacyPage(state, model)
                        Page.TWEAKS -> TweaksPage(state, model)
                        Page.ACCESS -> AccessPage(state.access, service.running, model)
                    }
                }
            }
        }
    }
    state.secondsLeft?.let { ConfirmDialog(it, onKeep = model::confirm, onUndo = model::undo) }
}
