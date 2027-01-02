package io.github.bluscream.displaytweaks.panic

import android.content.Context
import android.provider.Settings
import android.util.Log
import io.github.bluscream.displaytweaks.adb.AdbGuardStore
import io.github.bluscream.displaytweaks.apps.AppTweaks
import io.github.bluscream.displaytweaks.audio.AudioRange
import io.github.bluscream.displaytweaks.button.AppButton
import io.github.bluscream.displaytweaks.color.ColorAdjustment
import io.github.bluscream.displaytweaks.color.ColorEngine
import io.github.bluscream.displaytweaks.dialog.DialogQueue
import io.github.bluscream.displaytweaks.display.DisplayController
import io.github.bluscream.displaytweaks.display.RotationController
import io.github.bluscream.displaytweaks.display.UnderscanController
import io.github.bluscream.displaytweaks.light.LightController
import io.github.bluscream.displaytweaks.light.LightKeys
import io.github.bluscream.displaytweaks.light.brightnessSetting
import io.github.bluscream.displaytweaks.night.NightMode
import io.github.bluscream.displaytweaks.overlay.EffectsService
import io.github.bluscream.displaytweaks.overlay.EffectsStore
import io.github.bluscream.displaytweaks.overlay.KeepAwake
import io.github.bluscream.displaytweaks.overlay.ZoomFrame
import io.github.bluscream.displaytweaks.privacy.PolicyController
import io.github.bluscream.displaytweaks.privacy.PrivacyController
import io.github.bluscream.displaytweaks.privilege.Privileges
import io.github.bluscream.displaytweaks.rotation.RotationStore
import io.github.bluscream.displaytweaks.safety.Safeguard
import io.github.bluscream.displaytweaks.settings.SystemSettings
import io.github.bluscream.displaytweaks.tweaks.PRIVACY_TWEAKS
import io.github.bluscream.displaytweaks.vr.VrController

private const val PANIC_BRIGHTNESS = 0.5f

/** Turns everything off that this app can turn on. */
class Panic(private val context: Context) {
    private val settings = SystemSettings(context)

    /**
     * Makes the screen usable whatever the state. [liftPrivacy] says whether the trigger is trusted enough to
     * unblock the camera, microphone and the rest. Returns the errors; no part stops the others.
     */
    fun run(liftPrivacy: Boolean): List<String> {
        clearOverlays(context)
        if (Privileges.active() == null) {
            resetWithoutShell(context)
            // The boost needs no shell, so it ends without one.
            AudioRange.of(context).set(0)
            return listOf("Without Shizuku or root, only the overlays, the touch lock and the colours were reset.")
        }
        val light = LightController(settings)
        return restore(liftPrivacy) + listOfNotNull(
            light.set(LightKeys.EXTRA_DIM, false),
            light.set(LightKeys.INVERSION, false),
            light.set(LightKeys.BRIGHTNESS, brightnessSetting(PANIC_BRIGHTNESS)),
        )
    }

    /** Puts back everything this app changed, for a panic or before it is uninstalled. */
    fun restore(liftPrivacy: Boolean): List<String> {
        Safeguard.of(context).run {
            revert()
            forgetAll()
        }
        clearOverlays(context)
        DisplayController().resetToPanel()
        ZoomFrame(settings).restore()
        RotationController(context, settings).restore()
        // The quiet side outlives the app.
        val errors = (NightMode.of(context).set(false) + listOfNotNull(AudioRange.of(context).set(0), AppButton(context, settings).release())).toMutableList()
        if (Privileges.hasRoot()) {
            UnderscanController().reset()
            ColorEngine(context).apply(ColorAdjustment())?.let(errors::add)
        }
        val kept = if (liftPrivacy) emptySet() else PRIVACY_TWEAKS.flatMap { it.keys }.toSet()
        errors += settings.restoreAll(kept) + VrController.of(context).restore() + AppTweaks.of(context).restoreAll()
        if (liftPrivacy) {
            AdbGuardStore.of(context).update { copy(enabled = false) }
            errors += PolicyController(context).liftOwn() + PrivacyController(context).liftOwn()
        }
        return errors
    }

    companion object {
        /** Needs no privileges and takes effect at once. */
        fun clearOverlays(context: Context) {
            EffectsStore.of(context).update {
                it.copy(
                    darkPercent = 0, whitePercent = 0, filterPercent = 0, color = ColorAdjustment(), mirrorSaturation = 1f,
                    zoomPercent = 0, shiftX = 0f, shiftY = 0f,
                )
            }
            EffectsService.unlockTouches()
            DialogQueue.shared.clear()
            KeepAwake.set(false)
            RotationStore.of(context).update { copy(sensor = null, forced = false) }
        }

        /** What the app's own WRITE_SECURE_SETTINGS can do, even before the device is unlocked after a restart. */
        fun resetWithoutShell(context: Context) {
            if (!Privileges.canWriteSecureSettings(context)) return
            listOf(LightKeys.EXTRA_DIM, LightKeys.INVERSION, LightKeys.CORRECTION, LightKeys.NIGHT_LIGHT).forEach {
                try {
                    Settings.Secure.putInt(context.contentResolver, it.name, 0)
                } catch (e: SecurityException) {
                    Log.w("Panic", "${it.name} can't be reset", e)
                }
            }
        }
    }
}
