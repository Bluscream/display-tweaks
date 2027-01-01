package io.github.bluscream.displaytweaks.power

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import androidx.lifecycle.lifecycleScope
import io.github.bluscream.displaytweaks.R
import io.github.bluscream.displaytweaks.privilege.Privileges
import io.github.bluscream.displaytweaks.ui.DisplayTweaksTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The power menu, over whatever is on the screen. Opened by its shortcut and by [PowerMenuService]. */
class PowerMenuActivity : ComponentActivity() {
    private var working by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        enableEdgeToEdge()
        val locked = getSystemService(KeyguardManager::class.java).isKeyguardLocked
        val actions = PowerAction.offered(this, locked)
        val original = ::showOriginal.takeIf { PowerMenuService.running.value }
        setContent {
            DisplayTweaksTheme {
                Menu(actions, working, onAction = ::run, onOriginal = original, onClose = ::finish)
            }
        }
    }

    /** One that stays open in the background would come back later without being asked for. */
    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) finish()
    }

    private fun run(action: PowerAction) {
        working = true
        lifecycleScope.launch {
            // Shizuku introduces itself a moment after this app has started.
            repeat(ACCESS_TRIES) { if (Privileges.active() == null) delay(TRY_MILLIS) }
            val error = withContext(Dispatchers.IO) { PowerControl.of(this@PowerMenuActivity).run(action) }
            error?.let { Toast.makeText(this@PowerMenuActivity, it, Toast.LENGTH_LONG).show() }
            finish()
        }
    }

    private fun showOriginal() {
        finish()
        PowerMenuService.showOriginal()
    }

    companion object {
        private const val TRY_MILLIS = 100L
        private const val ACCESS_TRIES = 20

        fun intent(context: Context): Intent = Intent(context, PowerMenuActivity::class.java)
            .setAction(Intent.ACTION_VIEW).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)

        /** The home screen asks the user where to put it. */
        fun createShortcut(context: Context) {
            val shortcut = ShortcutInfoCompat.Builder(context, "power_menu")
                .setShortLabel(context.getString(R.string.power_menu))
                .setIntent(intent(context))
                .setIcon(IconCompat.createWithResource(context, R.drawable.ic_power))
                .build()
            ShortcutManagerCompat.requestPinShortcut(context, shortcut, null)
        }
    }
}

private val PowerAction.icon: ImageVector
    get() = when (this) {
        PowerAction.POWER_OFF -> Icons.Rounded.PowerSettingsNew
        PowerAction.REBOOT -> Icons.Rounded.RestartAlt
        PowerAction.RECOVERY -> Icons.Rounded.Build
        PowerAction.BOOTLOADER -> Icons.Rounded.Memory
        PowerAction.SYSTEM_UI -> Icons.Rounded.Wallpaper
        PowerAction.LAUNCHER -> Icons.Rounded.Home
    }

@Composable
private fun Menu(
    actions: List<PowerAction>, working: Boolean, onAction: (PowerAction) -> Unit, onOriginal: (() -> Unit)?, onClose: () -> Unit,
) = Box(
    Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f)).untouched(onClose),
    contentAlignment = Alignment.Center,
) {
    // Taps between the buttons don't close it.
    Surface(Modifier.padding(24.dp).widthIn(max = 400.dp).untouched {}, MaterialTheme.shapes.extraLarge, tonalElevation = 6.dp) {
        Column(Modifier.padding(24.dp), Arrangement.spacedBy(20.dp), Alignment.CenterHorizontally) {
            Text(stringResource(R.string.power_menu), style = MaterialTheme.typography.titleLarge)
            if (working) {
                CircularProgressIndicator()
            } else {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    maxItemsInEachRow = 3,
                ) {
                    actions.forEach { action -> MenuButton(action.icon, action.label) { onAction(action) } }
                    onOriginal?.let { MenuButton(Icons.Rounded.MoreHoriz, R.string.power_original, it) }
                }
            }
        }
    }
}

/** Reacts to taps without showing it. */
@Composable
private fun Modifier.untouched(onClick: () -> Unit) =
    clickable(remember { MutableInteractionSource() }, indication = null, onClick = onClick)

@Composable
private fun MenuButton(icon: ImageVector, @StringRes label: Int, onClick: () -> Unit) =
    Column(Modifier.widthIn(min = 96.dp, max = 96.dp), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
        FilledTonalIconButton(onClick, Modifier.size(64.dp)) { Icon(icon, contentDescription = null, Modifier.size(28.dp)) }
        Text(stringResource(label), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelMedium)
    }
