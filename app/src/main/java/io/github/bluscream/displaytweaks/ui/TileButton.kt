package io.github.bluscream.displaytweaks.ui

import android.app.StatusBarManager
import android.content.ComponentName
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.TileService
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource

/** Asks Android to add [tile] to the quick settings. Older versions only let the user do that by hand. */
@Composable
fun TileButton(tile: Class<out TileService>, @StringRes label: Int, @DrawableRes icon: Int) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    val context = LocalContext.current
    val text = stringResource(label)
    OutlinedButton(
        onClick = {
            context.getSystemService(StatusBarManager::class.java).requestAddTileService(
                ComponentName(context, tile), text, Icon.createWithResource(context, icon), context.mainExecutor,
            ) { }
        },
    ) { Text(text) }
}
