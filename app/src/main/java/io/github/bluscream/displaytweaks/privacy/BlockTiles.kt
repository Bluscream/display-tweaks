package io.github.bluscream.displaytweaks.privacy

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.util.Log
import io.github.bluscream.displaytweaks.automation.Command
import io.github.bluscream.displaytweaks.automation.CommandReceiver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A quick setting that is lit while something is blocked. */
abstract class BlockTile : TileService() {
    protected val privacy by lazy { PrivacyController(this) }

    protected abstract fun blocked(): Boolean?

    protected abstract fun block(blocked: Boolean): String?

    override fun onStartListening() = launch { null }

    // Unlocking first: Android ignores camera and microphone changes while the device is locked.
    override fun onClick() = unlockAndRun {
        launch {
            val error = block(blocked() != true)
            CommandReceiver.announce(Command.BLOCK)
            error
        }
    }

    // Not tied to the tile: closing the shade must not interrupt a change.
    private fun launch(action: () -> String?) {
        CoroutineScope(Dispatchers.IO).launch {
            action()?.let { Log.w("BlockTile", it) }
            val now = blocked()
            withContext(Dispatchers.Main) {
                qsTile?.apply {
                    state = when (now) {
                        true -> Tile.STATE_ACTIVE
                        false -> Tile.STATE_INACTIVE
                        null -> Tile.STATE_UNAVAILABLE
                    }
                    updateTile()
                }
            }
        }
    }
}

class SensorsTile : BlockTile() {
    override fun blocked() = privacy.read().sensors
    override fun block(blocked: Boolean) = privacy.setSensors(blocked)
}

class CameraTile : BlockTile() {
    override fun blocked() = privacy.read().camera
    override fun block(blocked: Boolean) = privacy.setCamera(blocked)
}

class MicrophoneTile : BlockTile() {
    override fun blocked() = privacy.read().microphone
    override fun block(blocked: Boolean) = privacy.setMicrophone(blocked)
}
