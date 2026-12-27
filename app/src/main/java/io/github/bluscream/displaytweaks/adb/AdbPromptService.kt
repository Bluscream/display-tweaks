package io.github.bluscream.displaytweaks.adb

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.content.res.Resources
import android.os.Build
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast
import io.github.bluscream.displaytweaks.R
import io.github.bluscream.displaytweaks.privilege.BackendState
import io.github.bluscream.displaytweaks.privilege.ShizukuBackend
import io.github.bluscream.displaytweaks.privilege.SuBackend
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Answers Android's adb prompts: yes on a trusted Wi-Fi, no everywhere else. It answers through root, else through
 * Shizuku, and in any case presses the matching button, which closes the prompt and is the answer without either.
 *
 * Apart from [io.github.bluscream.displaytweaks.overlay.EffectsService], because this one has to read the prompt.
 */
class AdbPromptService : AccessibilityService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val store by lazy { AdbGuardStore.of(this) }
    private val watch by lazy { MoveWatch(this) }
    private var connected = false
    private var looking: Job? = null
    private var answering: Job? = null

    override fun onServiceConnected() {
        connected = true
        watch.start()
        mutableRunning.value = true
        scope.launch {
            store.settings.collect { if (!it.enabled) disableSelf() }
        }
        scope.launch(Dispatchers.IO) {
            if (store.settings.value.root && SuBackend.state() != BackendState.READY) SuBackend.requestPermission()
        }
        look()
    }

    override fun onDestroy() {
        mutableRunning.value = false
        if (connected) watch.stop()
        scope.cancel()
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) = look()

    override fun onInterrupt() = Unit

    /** The window is announced before its content is there. */
    private fun look() {
        if (answering?.isActive == true || !store.settings.value.enabled) return
        looking?.cancel()
        looking = scope.launch {
            for (wait in LOOK_AFTER_MILLIS) {
                delay(wait)
                val prompt = visiblePrompt() ?: continue
                answering = scope.launch {
                    answer(prompt)
                    // Several computers can wait in line.
                    delay(NEXT_MILLIS)
                    answering = null
                    look()
                }
                return@launch
            }
        }
    }

    private suspend fun answer(prompt: AdbPrompt) {
        val network = withContext(Dispatchers.IO) { Wifi(this@AdbPromptService).connected() }
        val moved = watch.moved
        val accepted = network?.takeIf {
            !moved && store.settings.value.trusts(it) && (prompt !is AdbPrompt.Network || prompt.bssid == it.bssid)
        }
        // Android 17 remembers a network by name as well, and anyone can copy a name. This service answers every time.
        val always = prompt is AdbPrompt.Computer || Build.VERSION.SDK_INT < NAMES_TRUSTED_SDK
        val sent = withContext(Dispatchers.IO) { send(prompt, accepted, always) }
        val pressed = press(prompt, accepted != null, always)
        val result = when {
            !sent && !pressed -> getString(R.string.adb_failed)
            accepted != null -> getString(R.string.adb_accepted, accepted.ssid)
            moved && store.settings.value.trusts(network) -> getString(R.string.adb_rejected_moved)
            network == null -> getString(R.string.adb_rejected_unknown)
            network.ssid in store.settings.value.trusted && network.secure ->
                getString(R.string.adb_rejected_access_point, network.ssid)
            else -> getString(R.string.adb_rejected, network.ssid)
        }
        Log.i(TAG, "sent=$sent pressed=$pressed accepted=${accepted != null}")
        store.update {
            val learned = accepted?.let { trust(it.ssid, listOf(it)) } ?: this
            learned.copy(last = result, lastMillis = System.currentTimeMillis())
        }
        Toast.makeText(this, result, Toast.LENGTH_LONG).show()
    }

    /** Root first, then Shizuku. */
    private fun send(prompt: AdbPrompt, trusted: AccessPoint?, always: Boolean): Boolean =
        listOf(SuBackend, ShizukuBackend).filter { it.state() == BackendState.READY }.any { backend ->
            val error = AdbAnswer.send(this, backend, prompt, trusted, always)
            Log.i(TAG, "${backend.name}: ${error ?: "answered"}")
            error == null
        }

    /** Gives the same answer again if it was already sent, which Android ignores, and so closes the prompt. */
    private suspend fun press(prompt: AdbPrompt, accept: Boolean, always: Boolean): Boolean {
        // Another prompt may have taken its place meanwhile.
        if (visiblePrompt() != prompt) return false
        val window = rootInActiveWindow ?: return false
        if (accept) {
            val box = window.byId("alwaysUse") ?: return false
            if (box.ticked != always) {
                box.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                delay(CLICK_MILLIS)
                if (!box.refresh() || box.ticked != always) return false
            }
        }
        return window.byId(if (accept) "button1" else "button2")?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true
    }

    private fun visiblePrompt(): AdbPrompt? {
        val window = rootInActiveWindow?.takeIf { it.packageName == SYSTEM_UI } ?: return null
        val title = window.byId("alertTitle")?.text ?: return null
        val message = window.byId("message")?.text ?: return null
        return parsePrompt("$title", "$message", titles() ?: return null)
    }

    // The replacement needs Android 16.
    @Suppress("DEPRECATION")
    private val AccessibilityNodeInfo.ticked get() = isChecked

    private fun AccessibilityNodeInfo.byId(id: String) = findAccessibilityNodeInfosByViewId("android:id/$id").firstOrNull()

    /** Read every time, because the language can change. */
    @SuppressLint("DiscouragedApi") // Another app's resources have no constants here.
    private fun titles(): PromptTitles? = try {
        val resources = packageManager.getResourcesForApplication(SYSTEM_UI)
        fun text(name: String) = resources.getString(resources.getIdentifier(name, "string", SYSTEM_UI))
        PromptTitles(text("usb_debugging_title"), text("wifi_debugging_title"))
    } catch (e: PackageManager.NameNotFoundException) {
        Log.w(TAG, "No system UI", e)
        null
    } catch (e: Resources.NotFoundException) {
        Log.w(TAG, "This system UI has other prompts", e)
        null
    }

    companion object {
        private const val TAG = "AdbPromptService"
        private const val SYSTEM_UI = "com.android.systemui"
        private const val NAMES_TRUSTED_SDK = 37
        private const val CLICK_MILLIS = 150L
        private const val NEXT_MILLIS = 700L
        private val LOOK_AFTER_MILLIS = longArrayOf(0, 200, 600)
        private val mutableRunning = MutableStateFlow(false)
        val running = mutableRunning.asStateFlow()
    }
}
