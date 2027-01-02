package io.github.bluscream.displaytweaks.overlay

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.database.ContentObserver
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.Settings
import android.util.Log
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import io.github.bluscream.displaytweaks.automation.Command
import io.github.bluscream.displaytweaks.automation.CommandReceiver
import io.github.bluscream.displaytweaks.color.ColorAdjustment
import io.github.bluscream.displaytweaks.color.ColorEngine
import io.github.bluscream.displaytweaks.color.MirrorFilter
import io.github.bluscream.displaytweaks.dialog.DialogHost
import io.github.bluscream.displaytweaks.light.LightKeys
import io.github.bluscream.displaytweaks.night.NightMode
import io.github.bluscream.displaytweaks.night.NightPart
import io.github.bluscream.displaytweaks.night.TorchGuard
import io.github.bluscream.displaytweaks.panic.BootGuard
import io.github.bluscream.displaytweaks.panic.KeyChord
import io.github.bluscream.displaytweaks.panic.Panic
import io.github.bluscream.displaytweaks.privilege.Privileges
import io.github.bluscream.displaytweaks.safety.Safeguard
import io.github.bluscream.displaytweaks.tasker.QueryReceiver
import io.github.bluscream.displaytweaks.vr.Headset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import rikka.shizuku.Shizuku

/**
 * Draws the overlays, runs the touch lock and keeps the colour matrix applied. It is an accessibility service
 * because only those can cover the whole screen without blocking touches, and see hardware keys.
 */
class EffectsService : AccessibilityService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val windows by lazy { getSystemService(WindowManager::class.java) }
    private val store by lazy { EffectsStore.of(this) }
    private val lock by lazy { TouchLock(this, onKeyWorked = { key -> store.update { it.copy(provenKey = key) } }, onEnd = { mutableStatus.update { it.copy(locked = false) } }) }
    private val night by lazy { NightMode.of(this) }
    private val torch by lazy {
        TorchGuard(this) { night.state.value.run { active && NightPart.TORCH_OFF in parts } }
    }
    private val zoom by lazy { Zoom(this) { pinned -> mutableStatus.update { it.copy(zoomPinned = pinned) } } }
    private val mirror by lazy { MirrorFilter(this) }
    private val dialogs by lazy { DialogHost(this) }
    private val prompt by lazy {
        KeepPrompt(
            this,
            onKeep = { Safeguard.inBackground(this) { if (keep()) emptyList() else listOf("Too late, the change was already undone.") } },
            onUndo = { Safeguard.inBackground(this) { revert() } },
        )
    }
    private var tint: View? = null
    private var connected = false
    private var reapply: Job? = null
    private var chordHeld: Job? = null
    private val chord by lazy { KeyChord(store.effects.value.seenKeys) }

    /** Counts Shizuku's starts, because the mirror ends with Shizuku and has to be started again. */
    private val shizukuStarts = MutableStateFlow(0)
    private val shizukuStarted = Shizuku.OnBinderReceivedListener { shizukuStarts.update { it + 1 } }

    private val settingsObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) = reapplyColors()
    }
    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == Intent.ACTION_SCREEN_OFF) lock.end() else reapplyColors()
        }
    }

    override fun onServiceConnected() {
        connected = true
        // After a restart, Android may start the service before it tells the app about the unlock.
        Safeguard.of(this).restoreAtStart()
        BootGuard(this).finishPanic()
        mutableStatus.value = Status(running = true)
        LightKeys.COLOR_TRANSFORMS.forEach {
            contentResolver.registerContentObserver(Settings.Secure.getUriFor(it.name), false, settingsObserver)
        }
        registerReceiver(
            screenReceiver,
            IntentFilter(Intent.ACTION_SCREEN_OFF).apply { addAction(Intent.ACTION_SCREEN_ON) },
        )
        scope.launch { store.effects.collect(::showTint) }
        // A headset shows apps as windows in a room, and the magnifier moves them out of view.
        if (Headset.of(this) == null) scope.launch { store.effects.collect(zoom::set) }
        else store.update { it.copy(zoomPercent = 0, shiftX = 0f, shiftY = 0f) }
        // On a headset, nothing shows windows of a service. The app asks by itself there.
        if (Headset.of(this) == null) {
            dialogs.start(scope)
            scope.launch { Safeguard.of(this@EffectsService).secondsLeft.collect(prompt::show) }
            scope.launch {
                combine(store.effects, status) { effects, status -> hiddenEdges(effects, status.zoomPinned) }.collect(prompt::setHidden)
            }
        }
        Shizuku.addBinderReceivedListenerSticky(shizukuStarted)
        scope.launch(Dispatchers.IO) {
            combine(store.effects.map { it.mirrorSaturation }.distinctUntilChanged(), shizukuStarts) { saturation, _ -> saturation }
                .collect { saturation ->
                    val error = mirror.set(saturation)
                    error?.let { Log.w(TAG, it) }
                    mutableStatus.update { it.copy(mirrorError = error) }
                }
        }
        scope.launch { lockRequests.collect { if (it) startLock() else lock.end() } }
        torch.start()
        scope.launch { night.state.collect { torch.check() } }
        scope.launch(Dispatchers.IO) { night.reapply()?.let { Log.w(TAG, it) } }
        scope.launch {
            // Automation apps only look again when they are told that something changed.
            combine(night.state, status, store.effects) { night, status, effects ->
                Triple(night.active, status.locked, effects.darkPercent > 0 || effects.whitePercent > 0)
            }.distinctUntilChanged().collect { QueryReceiver.changed(this@EffectsService) }
        }
        reapplyColors()
    }

    override fun onDestroy() {
        if (connected) {
            mutableStatus.value = Status()
            contentResolver.unregisterContentObserver(settingsObserver)
            unregisterReceiver(screenReceiver)
            torch.stop()
            zoom.stop()
            Shizuku.removeBinderReceivedListener(shizukuStarted)
        }
        lock.end()
        tint?.let(windows::removeView)
        scope.cancel()
        prompt.hide()
        dialogs.stop()
        mirror.stop()
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) = Unit

    override fun onInterrupt() = Unit

    override fun onKeyEvent(event: KeyEvent): Boolean {
        if (status.value.learningKey && event.keyCode != KeyEvent.KEYCODE_BACK) {
            if (event.action == KeyEvent.ACTION_UP) {
                mutableStatus.update { it.copy(learningKey = false) }
                store.update { it.copy(unlockKey = event.keyCode) }
            }
            return true
        }
        // Bluetooth keyboards and headsets are external.
        if (event.device?.isExternal == false) checkChord(event)
        return lock.onKey(event)
    }

    private fun checkChord(event: KeyEvent) {
        val before = chord.keys
        val complete = chord.onKey(event.keyCode, event.action == KeyEvent.ACTION_DOWN)
        if (chord.keys != before) store.update { it.copy(seenKeys = chord.keys) }
        if (!complete) {
            chordHeld?.cancel()
            chordHeld = null
        } else if (chordHeld == null) {
            chordHeld = scope.launch {
                delay(CHORD_MILLIS)
                getSystemService(Vibrator::class.java).vibrate(VibrationEffect.createOneShot(CHORD_BUZZ_MILLIS, 255))
                val panic = scope.async(Dispatchers.IO) { Panic(this@EffectsService).run(liftPrivacy = true) }
                panic.await().forEach { Log.w(TAG, it) }
                CommandReceiver.announce(Command.PANIC)
            }
        }
    }

    private fun startLock() {
        performGlobalAction(GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE)
        lock.start(store.effects.value)
        mutableStatus.update { it.copy(locked = true) }
        prompt.rebuild()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        prompt.rebuild()
    }

    private fun showTint(effects: Effects) {
        val color = when {
            effects.darkPercent > 0 -> Color.argb(effects.darkPercent * 255 / 100, 0, 0, 0)
            effects.whitePercent > 0 -> Color.argb(effects.whitePercent * 255 / 100, 255, 255, 255)
            else -> {
                tint?.let(windows::removeView)
                tint = null
                return
            }
        }
        val view = tint ?: View(this).also {
            windows.addView(it, overlayParams(WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE))
            tint = it
            // The newest window is on top, and this must not darken the question.
            prompt.rebuild()
        }
        view.setBackgroundColor(color)
    }

    /** Android rewrites the colour matrix when its own colour settings change, and fades some of them in. */
    private fun reapplyColors() {
        reapply?.cancel()
        reapply = scope.launch(Dispatchers.IO) {
            for (wait in REAPPLY_AFTER_MILLIS) {
                delay(wait)
                // Asked after waiting: the colours may have been changed during Android's fade.
                if (store.effects.value.color == ColorAdjustment()) continue
                if (!getSystemService(PowerManager::class.java).isInteractive || !Privileges.hasRoot()) return@launch
                ColorEngine(this@EffectsService).apply(store.effects.value.color)?.let { Log.w(TAG, it) }
            }
        }
    }

    data class Status(
        val running: Boolean = false,
        val locked: Boolean = false,
        val learningKey: Boolean = false,
        /** Android zooms from the top left corner and ignores the chosen position. */
        val zoomPinned: Boolean = false,
        /** Why the saturation filter isn't shown, or null. */
        val mirrorError: String? = null,
    )

    companion object {
        private const val TAG = "EffectsService"

        /** Long enough not to happen by accident, and shorter than Android's own 3 second shortcut. */
        private const val CHORD_MILLIS = 1000L
        private const val CHORD_BUZZ_MILLIS = 300L
        private val REAPPLY_AFTER_MILLIS = longArrayOf(700, 3500)
        private val lockRequests = MutableSharedFlow<Boolean>(extraBufferCapacity = 1)
        private val mutableStatus = MutableStateFlow(Status())
        val status = mutableStatus.asStateFlow()

        /** Blocks touches until the unlock key or button is held. False when the service isn't running. */
        fun lockTouches(): Boolean = status.value.running && lockRequests.tryEmit(true)

        fun unlockTouches(): Boolean = lockRequests.tryEmit(false)

        fun learnKey(learn: Boolean) = mutableStatus.update { it.copy(learningKey = learn && it.running) }
    }
}
