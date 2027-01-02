package io.github.bluscream.displaytweaks.dialog

import android.Manifest
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.Build
import android.os.PowerManager
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
import android.util.Log
import android.widget.Toast
import io.github.bluscream.displaytweaks.R
import io.github.bluscream.displaytweaks.overlay.EffectsService
import io.github.bluscream.displaytweaks.overlay.EffectsStore
import io.github.bluscream.displaytweaks.overlay.hiddenEdges
import io.github.bluscream.displaytweaks.safety.Safeguard
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val WAKE_MILLIS = 10_000L
private const val ANSWER_TRIES = 3
private const val ANSWER_PAUSE_MILLIS = 3000L

/** Shows the windows of [DialogQueue.shared] one after another, whenever nothing more important is on the screen. */
@OptIn(ExperimentalCoroutinesApi::class)
class DialogHost(private val service: Context) {
    private val queue = DialogQueue.shared
    private val store = DialogStore.of(service)
    private var shown: DialogQueue.Entry? = null
    private var mayAnswer = true
    private var window: DialogWindow? = null
    private var woken: DialogRequest? = null

    fun start(scope: CoroutineScope) {
        scope.launch {
            combine(queue.entries, surroundings()) { entries, around -> entries.next(around)?.let { it to around.mayAnswer(it.request) } }
                .collect { next -> show(next?.first, next?.second != false) }
        }
        // What was allowed when it arrived may not be any more.
        scope.launch {
            store.settings.collect { settings ->
                queue.retain { settings.enabled && listOfNotNull(it.answerUrl, it.image).all { url -> refusedUrl(url, settings.hosts) == null } }
            }
        }
        scope.launch {
            // Also when the screen turns on, because time may stand still for apps while the device sleeps.
            combine(queue.entries, screen()) { entries, _ -> entries }.collectLatest {
                while (true) {
                    queue.takeExpired().forEach { entry -> answer(entry.request, DialogResult.TimedOut) }
                    delay(queue.untilNextEnd() ?: break)
                }
            }
        }
    }

    /** When the service ends. What waits would otherwise appear much later, when nobody expects it any more. */
    fun stop() {
        queue.clear()
        hide()
    }

    private fun hide() {
        window?.hide()
        window = null
        shown = null
    }

    private fun show(entry: DialogQueue.Entry?, answerable: Boolean) {
        if (entry === shown && answerable == mayAnswer) return
        hide()
        shown = entry ?: return
        mayAnswer = answerable
        val edges = hiddenEdges(EffectsStore.of(service).effects.value, EffectsService.status.value.zoomPinned)
        val next = DialogWindow(service, entry.request, edges, answerable, onUnlock = { queue.waitForUnlock(entry) }) { result ->
            window = null
            shown = null
            if (queue.remove(entry)) answer(entry.request, result)
        }
        try {
            next.show()
        } catch (e: RuntimeException) {
            // Android refuses windows of a service that is just ending.
            Log.w(TAG, "The window can't be shown", e)
            shown = null
            return
        }
        window = next
        if (entry.request.wake && entry.request !== woken) wake()
        woken = entry.request
    }

    // Android's newer ways only work for activities.
    @Suppress("DEPRECATION")
    private fun wake() {
        val power = service.getSystemService(PowerManager::class.java)
        if (power.isInteractive) return
        power.newWakeLock(PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP, "displaytweaks:dialog").acquire(WAKE_MILLIS)
    }

    private fun answer(request: DialogRequest, result: DialogResult) {
        val url = request.answerUrl ?: return
        if (refusedUrl(url, store.settings.value.hosts) == null) answers.trySend(Answer(service.applicationContext, url, answerJson(request, result, Build.MODEL), result))
    }

    private fun surroundings(): Flow<Surroundings> = combine(
        screen(), calls(), EffectsService.status.map { it.locked }.distinctUntilChanged(),
        Safeguard.of(service).secondsLeft.map { it != null }.distinctUntilChanged(),
    ) { lock, inCall, locked, asks -> lock.copy(inCall = inCall, touchesLocked = locked, safeguardAsks = asks) }.distinctUntilChanged()

    /** Only what the screen and its lock are like. */
    private fun screen(): Flow<Surroundings> = callbackFlow {
        val power = service.getSystemService(PowerManager::class.java)
        val guard = service.getSystemService(KeyguardManager::class.java)
        fun send() = trySend(Surroundings(power.isInteractive, !guard.isKeyguardLocked, guard.isDeviceLocked))
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                send()
            }
        }
        // The service may be gone before this ends.
        val context = service.applicationContext
        context.registerReceiver(receiver, IntentFilter(Intent.ACTION_SCREEN_ON).apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
        })
        send()
        awaitClose { context.unregisterReceiver(receiver) }
    }.distinctUntilChanged()

    /**
     * Phone calls, from the first ring on. On silent, only Android's own word for it helps, and that needs a permission.
     * Asked again with every change of the settings, because the permission is given there. A running call in a messenger
     * doesn't count, or a voice chat would hold up everything for hours.
     */
    private fun calls(): Flow<Boolean> = store.settings.flatMapLatest { combine(audioCalls(), phoneCalls()) { audio, phone -> audio || phone } }
        .distinctUntilChanged()

    private fun audioCalls(): Flow<Boolean> = callbackFlow {
        val audio = service.getSystemService(AudioManager::class.java)
        fun isCall(mode: Int) = mode == AudioManager.MODE_RINGTONE || mode == AudioManager.MODE_IN_CALL || mode == AudioManager.MODE_CALL_SCREENING
        val listener = AudioManager.OnModeChangedListener { trySend(isCall(it)) }
        audio.addOnModeChangedListener(Dispatchers.Default.asExecutor(), listener)
        trySend(isCall(audio.mode))
        awaitClose { audio.removeOnModeChangedListener(listener) }
    }

    private fun phoneCalls(): Flow<Boolean> {
        val phone = service.getSystemService(TelephonyManager::class.java)
        val isAllowed = service.checkSelfPermission(Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED
        if (phone == null || !isAllowed) return flowOf(false)
        return callbackFlow {
            val callback = object : TelephonyCallback(), TelephonyCallback.CallStateListener {
                override fun onCallStateChanged(state: Int) {
                    trySend(state != TelephonyManager.CALL_STATE_IDLE)
                }
            }
            // It calls back with the current state at once, but the others shouldn't have to wait for that.
            trySend(false)
            phone.registerTelephonyCallback(Dispatchers.Default.asExecutor(), callback)
            awaitClose { phone.unregisterTelephonyCallback(callback) }
        }
    }

    private class Answer(val context: Context, val url: String, val json: String, val result: DialogResult)

    private companion object {
        const val TAG = "DialogHost"

        /** One after another, so that a late answer never overtakes a newer one. They outlive the service: they were given. */
        val answers = Channel<Answer>(Channel.UNLIMITED).also { channel ->
            CoroutineScope(SupervisorJob() + Dispatchers.IO).launch { for (answer in channel) deliver(answer) }
        }

        suspend fun deliver(answer: Answer) {
            var error: String? = null
            repeat(ANSWER_TRIES) { attempt ->
                if (attempt > 0) delay(ANSWER_PAUSE_MILLIS)
                error = Web.post(answer.url, answer.json) ?: return
            }
            Log.w(TAG, "The answer didn't arrive: $error")
            if (answer.result !is DialogResult.Pressed) return
            val text = answer.context.getString(R.string.dialog_lost, error)
            withContext(Dispatchers.Main) { Toast.makeText(answer.context, text, Toast.LENGTH_LONG).show() }
        }
    }
}
