package io.github.bluscream.displaytweaks.button

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import io.github.bluscream.displaytweaks.apps.InstalledApp
import io.github.bluscream.displaytweaks.apps.InstalledApps
import io.github.bluscream.displaytweaks.apps.OpenAppActivity
import io.github.bluscream.displaytweaks.ui.DisplayTweaksTheme

private const val ICON_PIXELS = 128

/** Which app to open, when several are behind the accessibility button. */
class ChooseAppActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val installed = InstalledApps(this)
        val choices = ButtonApps.of(this).apps.value.mapNotNull(installed::find)
            .map { it to installed.icon(it.packageName)?.toBitmap(ICON_PIXELS, ICON_PIXELS)?.asImageBitmap() }
        setContent { DisplayTweaksTheme { Choices(choices, ::open, ::finish) } }
    }

    /** One that stays open in the background would come back later without being asked for. */
    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) finish()
    }

    private fun open(app: InstalledApp) {
        // First next time.
        ButtonApps.of(this).add(app.packageName)
        startActivity(OpenAppActivity.intent(this, app.packageName))
        finish()
    }
}

@Composable
private fun Choices(apps: List<Pair<InstalledApp, ImageBitmap?>>, onOpen: (InstalledApp) -> Unit, onClose: () -> Unit) = Box(
    Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f))
        .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onClose).systemBarsPadding().padding(24.dp),
    // Close to the button, which sits at the bottom.
    contentAlignment = Alignment.BottomEnd,
) {
    Surface(Modifier.widthIn(max = 360.dp), MaterialTheme.shapes.extraLarge, tonalElevation = 6.dp) {
        LazyColumn(Modifier.padding(vertical = 12.dp)) {
            items(apps, key = { it.first.packageName }) { (app, icon) ->
                Row(
                    Modifier.fillMaxWidth().clickable { onOpen(app) }.padding(horizontal = 20.dp, vertical = 10.dp),
                    Arrangement.spacedBy(16.dp), Alignment.CenterVertically,
                ) {
                    if (icon != null) Image(icon, contentDescription = null, Modifier.size(40.dp))
                    Text(app.label, style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
    }
}
