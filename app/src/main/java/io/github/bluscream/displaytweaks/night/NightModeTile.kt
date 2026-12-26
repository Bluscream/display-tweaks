package io.github.bluscream.displaytweaks.night

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class NightModeTile : TileService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var updates: Job? = null

    override fun onStartListening() {
        updates = scope.launch {
            NightMode.of(this@NightModeTile).state.collect { night ->
                qsTile?.apply {
                    state = if (night.active) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
                    updateTile()
                }
            }
        }
    }

    override fun onStopListening() {
        updates?.cancel()
    }

    override fun onClick() {
        val night = NightMode.of(this)
        // Not tied to the tile: closing the shade must not leave night mode half on.
        CoroutineScope(Dispatchers.IO).launch {
            night.set(!night.state.value.active).forEach { Log.w("NightModeTile", it) }
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
