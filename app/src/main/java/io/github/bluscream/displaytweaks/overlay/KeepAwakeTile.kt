package io.github.bluscream.displaytweaks.overlay

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import io.github.bluscream.displaytweaks.R
import io.github.bluscream.displaytweaks.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** Keeps the screen on for a while; more taps in a row make it longer. */
class KeepAwakeTile : TileService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var updates: Job? = null

    override fun onStartListening() {
        updates = scope.launch {
            KeepAwake.state.collect { awake ->
                qsTile?.apply {
                    state = if (awake != null) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
                    subtitle = awake?.run { minutes?.let { getString(R.string.awake_minutes, it) } ?: getString(R.string.awake_endless) }
                    updateTile()
                }
            }
        }
    }

    override fun onStopListening() {
        updates?.cancel()
    }

    override fun onClick() {
        if (EffectsService.status.value.running) return KeepAwake.tap()
        // The service still has to be switched on.
        val intent = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE))
        } else {
            @Suppress("DEPRECATION", "StartActivityAndCollapseDeprecated")
            startActivityAndCollapse(intent)
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
