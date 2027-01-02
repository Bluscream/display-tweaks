package io.github.bluscream.devicetweaks.ui

import android.app.Application
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.core.net.toUri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.bluscream.devicetweaks.R
import io.github.bluscream.devicetweaks.adb.AccessPoint
import io.github.bluscream.devicetweaks.adb.AdbGuardStore
import io.github.bluscream.devicetweaks.adb.AdbPromptService
import io.github.bluscream.devicetweaks.adb.Wifi
import io.github.bluscream.devicetweaks.apps.AppLink
import io.github.bluscream.devicetweaks.apps.AppShortcut
import io.github.bluscream.devicetweaks.apps.AppState
import io.github.bluscream.devicetweaks.apps.AppTarget
import io.github.bluscream.devicetweaks.apps.AppTweaks
import io.github.bluscream.devicetweaks.apps.FirewallGuide
import io.github.bluscream.devicetweaks.apps.InstalledApp
import io.github.bluscream.devicetweaks.apps.InstalledApps
import io.github.bluscream.devicetweaks.apps.OpenAppActivity
import io.github.bluscream.devicetweaks.audio.AudioRange
import io.github.bluscream.devicetweaks.audio.VERY_QUIET
import io.github.bluscream.devicetweaks.automation.AutomationSettings
import io.github.bluscream.devicetweaks.automation.AutomationStore
import io.github.bluscream.devicetweaks.automation.CommandReceiver
import io.github.bluscream.devicetweaks.button.AppButton
import io.github.bluscream.devicetweaks.button.ButtonApps
import io.github.bluscream.devicetweaks.color.ColorAdjustment
import io.github.bluscream.devicetweaks.color.ColorEngine
import io.github.bluscream.devicetweaks.color.SaturationController
import io.github.bluscream.devicetweaks.dialog.DialogSettings
import io.github.bluscream.devicetweaks.dialog.DialogStore
import io.github.bluscream.devicetweaks.display.Borders
import io.github.bluscream.devicetweaks.display.DisplayController
import io.github.bluscream.devicetweaks.display.DisplayState
import io.github.bluscream.devicetweaks.display.Overrides
import io.github.bluscream.devicetweaks.display.Rotation
import io.github.bluscream.devicetweaks.display.RotationController
import io.github.bluscream.devicetweaks.display.ScreenSize
import io.github.bluscream.devicetweaks.display.UnderscanController
import io.github.bluscream.devicetweaks.light.LightController
import io.github.bluscream.devicetweaks.light.LightKeys
import io.github.bluscream.devicetweaks.light.LightState
import io.github.bluscream.devicetweaks.light.setPreset
import io.github.bluscream.devicetweaks.light.withPreset
import io.github.bluscream.devicetweaks.mqtt.MqttService
import io.github.bluscream.devicetweaks.mqtt.MqttSettings
import io.github.bluscream.devicetweaks.mqtt.MqttStore
import io.github.bluscream.devicetweaks.network.NetworkService
import io.github.bluscream.devicetweaks.network.NetworkSettings
import io.github.bluscream.devicetweaks.network.NetworkStore
import io.github.bluscream.devicetweaks.night.NightMode
import io.github.bluscream.devicetweaks.night.NightPart
import io.github.bluscream.devicetweaks.overlay.Effects
import io.github.bluscream.devicetweaks.overlay.EffectsStore
import io.github.bluscream.devicetweaks.overlay.ServiceAccess
import io.github.bluscream.devicetweaks.overlay.ZoomFrame
import io.github.bluscream.devicetweaks.overlay.tintLayer
import io.github.bluscream.devicetweaks.panic.Panic
import io.github.bluscream.devicetweaks.power.PowerMenuService
import io.github.bluscream.devicetweaks.privacy.Policy
import io.github.bluscream.devicetweaks.privacy.PolicyController
import io.github.bluscream.devicetweaks.privacy.PrivacyController
import io.github.bluscream.devicetweaks.privacy.PrivacyState
import io.github.bluscream.devicetweaks.privilege.DhizukuAccess
import io.github.bluscream.devicetweaks.privilege.Privileges
import io.github.bluscream.devicetweaks.privilege.ShizukuBackend
import io.github.bluscream.devicetweaks.privilege.SuBackend
import io.github.bluscream.devicetweaks.rotation.RotationControl
import io.github.bluscream.devicetweaks.rotation.RotationMode
import io.github.bluscream.devicetweaks.rotation.RotationNotification
import io.github.bluscream.devicetweaks.rotation.RotationSettings
import io.github.bluscream.devicetweaks.rotation.RotationStore
import io.github.bluscream.devicetweaks.safety.Guard
import io.github.bluscream.devicetweaks.safety.Safeguard
import io.github.bluscream.devicetweaks.safety.isRisky
import io.github.bluscream.devicetweaks.safety.isTooCovered
import io.github.bluscream.devicetweaks.safety.isTooDark
import io.github.bluscream.devicetweaks.safety.visibleLight
import io.github.bluscream.devicetweaks.settings.SettingKey
import io.github.bluscream.devicetweaks.settings.SettingsFile
import io.github.bluscream.devicetweaks.settings.SystemSettings
import io.github.bluscream.devicetweaks.settings.load
import io.github.bluscream.devicetweaks.tweaks.NAVIGATION_MODE
import io.github.bluscream.devicetweaks.tweaks.PRIVACY_TWEAKS
import io.github.bluscream.devicetweaks.tweaks.TWEAKS
import io.github.bluscream.devicetweaks.tweaks.Tweak
import io.github.bluscream.devicetweaks.vr.PROPERTY
import io.github.bluscream.devicetweaks.vr.VR_SETTING_KEYS
import io.github.bluscream.devicetweaks.vr.VrController
import io.github.bluscream.devicetweaks.vr.VrShortcut
import io.github.bluscream.devicetweaks.vr.VrState
import java.io.IOException
import kotlin.system.exitProcess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONException
import rikka.shizuku.Shizuku

/** Networks around the device, for choosing the trusted ones. */
data class WifiSearch(
    val searching: Boolean = true,
    val connected: AccessPoint? = null,
    val found: List<AccessPoint> = emptyList(),
    val saved: Set<String> = emptySet(),
) {
    private val inRange = (listOfNotNull(connected) + found).filter { it.secure }

    /** Networks with a password: the connected one, the others in range with saved ones first, and the saved rest. */
    val names: List<String> = listOfNotNull(connected?.ssid.takeIf { connected?.secure == true })
        .plus(inRange.map { it.ssid }.distinct().sortedWith(compareBy({ it !in saved }, { it.lowercase() })))
        .plus(saved.sortedBy { it.lowercase() }).distinct()

    fun accessPoints(ssid: String): List<AccessPoint> = inRange.filter { it.ssid == ssid }.distinctBy { it.bssid }
}

data class UiState(
    val access: AccessState = AccessState(),
    val display: DisplayState? = null,
    val borders: Borders = Borders(),
    val rotation: Rotation = Rotation(),
    /** Decibels beyond the volume, or null when it can't be read. */
    val gain: Int? = null,
    val light: LightState? = null,
    val privacy: PrivacyState = PrivacyState(),
    /** Device owner policies in force, or null without Dhizuku. */
    val policies: Set<Policy>? = null,
    val tweaks: Map<SettingKey, String> = emptyMap(),
    /** The app whose details are open. */
    val app: AppState? = null,
    /** Null on everything that isn't a Quest. */
    val vr: VrState? = null,
    /** Seconds left to keep a display change, or null when none is waiting. */
    val secondsLeft: Int? = null,
    /** The app may see the Wi-Fi by itself, without Shizuku or root. */
    val mayLookForWifi: Boolean = false,
    val message: String? = null,
)

private val TWEAK_KEYS = (PRIVACY_TWEAKS + TWEAKS).flatMap { it.keys } + NAVIGATION_MODE

/** How long SystemUI takes to load the changed frame colour. */
private const val FRAME_MILLIS = 700L

class MainViewModel(private val app: Application) : AndroidViewModel(app) {
    private val controller = DisplayController()
    private val safeguard = Safeguard.of(app)
    private val underscan = UnderscanController()
    private val settings = SystemSettings(app)
    private val zoomFrame = ZoomFrame(settings)
    private val appButton = AppButton(app, settings)
    val buttonLinks = ButtonApps.of(app).links
    private val rotation = RotationController(app, settings)
    private val rotationStore = RotationStore.of(app)
    val rotationButtons = rotationStore.settings
    private val range = AudioRange.of(app)
    val boostProblem = range.problem
    private val light = LightController(settings)
    private val privacy = PrivacyController(app)
    private val policies = PolicyController(app)
    private val vr = VrController.of(app)
    private val appTweaks = AppTweaks.of(app)
    private val installedApps = InstalledApps(app)
    private val mutableApps = MutableStateFlow<List<InstalledApp>?>(null)

    /** Null until the list is loaded for the first time. */
    val apps = mutableApps.asStateFlow()
    private val nightMode = NightMode.of(app)
    val night = nightMode.state
    private val automationStore = AutomationStore.of(app)
    val automation = automationStore.settings
    private val dialogStore = DialogStore.of(app)
    val dialogs = dialogStore.settings
    private val mqttStore = MqttStore.of(app)
    val mqtt = mqttStore.settings
    private val networkStore = NetworkStore.of(app)
    val network = networkStore.settings
    private val store = EffectsStore.of(app)
    val effects = store.effects
    private val guard = AdbGuardStore.of(app)
    val adbGuard = guard.settings
    private val wifi = Wifi(app)
    private val mutableNearby = MutableStateFlow<WifiSearch?>(null)

    /** Null while no search is shown. */
    val nearby = mutableNearby.asStateFlow()
    private val mutableState = MutableStateFlow(UiState())
    val state = mutableState.asStateFlow()

    /** Commands run one at a time, so that a refresh never sees a half-applied change. */
    private val commands = Mutex()

    private val shizukuStarted = Shizuku.OnBinderReceivedListener { refresh() }
    private val shizukuStopped = Shizuku.OnBinderDeadListener { refresh() }
    private val shizukuAnswered = Shizuku.OnRequestPermissionResultListener { _, _ -> refresh() }

    init {
        Shizuku.addBinderReceivedListenerSticky(shizukuStarted)
        Shizuku.addBinderDeadListener(shizukuStopped)
        Shizuku.addRequestPermissionResultListener(shizukuAnswered)
        viewModelScope.launch { CommandReceiver.finished.collect { refresh() } }
        viewModelScope.launch { MqttService.changed.collect { refresh() } }
        viewModelScope.launch { NetworkService.changed.collect { refresh() } }
        viewModelScope.launch {
            safeguard.secondsLeft.collect { seconds ->
                val ended = seconds == null && state.value.secondsLeft != null
                mutableState.update { it.copy(secondsLeft = seconds) }
                if (ended) refresh()
            }
        }
    }

    override fun onCleared() {
        Shizuku.removeBinderReceivedListener(shizukuStarted)
        Shizuku.removeBinderDeadListener(shizukuStopped)
        Shizuku.removeRequestPermissionResultListener(shizukuAnswered)
    }

    fun refresh() = run { }

    fun requestShizuku() = ShizukuBackend.requestPermission()

    fun requestRoot() = run {
        val allowed = SuBackend.requestPermission()
        guard.update { copy(root = allowed) }
        if (!allowed) show("Root was not allowed.")
    }

    fun requestDhizuku() = DhizukuAccess.requestPermission { refresh() }

    fun grantSecureSettings() = run {
        val result = Privileges.grantSecureSettings(app)
        if (!result.ok) show(result.output)
    }

    /**
     * A [change] of the kind [id] that goes back by itself if it [isRisky] and nobody confirms it. One that [isNeutral]
     * is how every device starts, and ends the question.
     */
    private fun guarded(id: String, isRisky: Boolean, isNeutral: Boolean = !isRisky, change: () -> String?) = run {
        (if (isRisky) safeguard.tryOut(id, change) else safeguard.direct(id, isNeutral, change))?.let(::show)
    }

    fun setScreen(wanted: Overrides) = guarded(Guard.SCREEN, wanted != Overrides(null, null)) { controller.set(wanted) }

    fun setBorders(wanted: Borders, panel: ScreenSize) = guarded(Guard.BORDERS, !wanted.isNone) { underscan.set(wanted, panel) }

    fun confirm() {
        viewModelScope.launch(Dispatchers.IO) { if (!safeguard.keep()) show("Too late: the change was already undone.") }
    }

    fun undo() {
        viewModelScope.launch(Dispatchers.IO) { showAll(safeguard.revert()) }
    }

    fun enableService() = run { ServiceAccess.enable(app)?.let(::show) }

    fun changeLight(change: LightController.() -> String?) = run { light.change()?.let(::show) }

    fun setBrightnessPreset(preset: Int) = run {
        val now = light.read() ?: return@run show("The brightness can't be read.")
        val effects = store.effects.value
        val wanted = now.copy(auto = false, brightness = minOf(preset, 100) / 100f)
        val isRisky = isTooDark(visibleLight(now, effects), visibleLight(wanted, effects))
        val set = { light.setPreset(preset, now) }
        (if (isRisky) safeguard.tryOut(Guard.BRIGHTNESS, set) else safeguard.direct(Guard.BRIGHTNESS, change = set))?.let { return@run show(it) }
        val before = store.effects.value.color
        store.update { it.withPreset(preset, Privileges.hasRoot()) }
        val color = store.effects.value.color
        if (color != before) ColorEngine(app).apply(color)?.let(::show)
    }

    fun changePrivacy(change: PrivacyController.() -> String?) = run { privacy.change()?.let(::show) }

    fun setPolicy(policy: Policy, forbidden: Boolean) {
        mutableState.update { it.copy(policies = it.policies?.let { all -> if (forbidden) all + policy else all - policy }) }
        run { policies.set(policy, forbidden)?.let(::show) }
    }

    fun changeTweak(tweak: Tweak, value: String) {
        // Shown at once; reading everything again afterwards corrects it if Android refused.
        mutableState.update { it.copy(tweaks = it.tweaks + tweak.writes(value)) }
        run {
            val (properties, rows) = tweak.writes(value).entries.partition { it.key.namespace == PROPERTY }
            if (properties.isNotEmpty()) vr.write(properties.associate { it.key to it.value })?.let(::show)
            rows.firstNotNullOfOrNull { (key, text) -> settings.write(key, text) }?.let(::show)
        }
    }

    fun changeVr(change: VrController.() -> String?) = run { vr.change()?.let(::show) }

    fun listApps() {
        viewModelScope.launch(Dispatchers.IO) {
            mutableApps.value = installedApps.list()
            AppShortcut.update(app)
        }
    }

    fun openApp(chosen: InstalledApp) {
        mutableState.update { it.copy(app = AppState(chosen)) }
        refresh()
    }

    fun freeze(name: String, on: Boolean) = run {
        appTweaks.freeze(name, on)?.let(::show)
        listApps()
    }

    /** Shizuku-Next starts anew, because the guide knows the way from its first page only. */
    fun openFirewall(chosen: InstalledApp, firewall: Intent) = run {
        FirewallGuide.prepare(app, chosen.packageName)?.let(::show)
        app.startActivity(Intent(firewall).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
    }

    fun launch(link: AppLink) = app.startActivity(OpenAppActivity.intent(app, link).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))

    fun createShortcut(chosen: InstalledApp, target: AppTarget) = run {
        if (!AppShortcut.create(app, chosen, target)) show(app.getString(R.string.shortcut_refused))
    }

    fun putOnButton(link: AppLink, on: Boolean) = run { appButton.set(link, on)?.let(::show) }

    fun closeApp() = mutableState.update { it.copy(app = null) }

    fun changeApp(change: AppTweaks.() -> String?) = run { appTweaks.change()?.let(::show) }

    fun replacePowerMenu(on: Boolean) = run {
        if (on) ServiceAccess.enable(app, PowerMenuService::class.java)?.let(::show) else PowerMenuService.stop()
    }

    fun openPage(url: String) = try {
        app.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: ActivityNotFoundException) {
        Log.w("MainViewModel", "No browser", e)
        show("There is no browser for $url")
    }

    fun open(shortcut: VrShortcut) = run { shortcut.open(app)?.let(::show) }

    fun chooseRotation(mode: RotationMode) = setRotation(RotationControl(app).wanted(mode, state.value.rotation))

    fun changeRotationButtons(change: RotationSettings.() -> RotationSettings) {
        rotationStore.update(change)
        RotationNotification.update(app)
    }

    /** Louder, or so quiet that an alarm could be missed, goes back without an answer. */
    fun setGain(decibels: Int) {
        mutableState.update { it.copy(gain = decibels) }
        guarded(Guard.GAIN, isRisky = decibels > 0 || decibels < VERY_QUIET, isNeutral = decibels == 0) { range.set(decibels) }
    }

    fun setRotation(wanted: Rotation) {
        val before = state.value.rotation
        mutableState.update { it.copy(rotation = wanted) }
        guarded(Guard.ROTATION, isRisky(before, wanted), isNeutral = wanted == Rotation()) { rotation.set(wanted) }
    }

    fun setNightMode(on: Boolean) = run {
        val now = light.read()
        val effects = store.effects.value
        val dims = on && NightPart.EXTRA_DIM in night.value.parts
        if (now != null && dims && isTooDark(visibleLight(now, effects), visibleLight(now.copy(extraDim = true), effects))) {
            safeguard.tryOut(Guard.EXTRA_DIM) {
                // Parts that fail don't undo the others.
                showAll(nightMode.set(true))
                null
            }?.let(::show)
        } else {
            showAll(nightMode.set(on))
        }
    }

    fun setNightPart(part: NightPart, on: Boolean) = nightMode.setPart(part, on)

    /** Undoes everything that would outlast the app, for before it is uninstalled. */
    fun restoreEverything() = run {
        val errors = Panic(app).restore(liftPrivacy = true) + listOfNotNull(vr.restoreUpdates())
        if (errors.isEmpty()) show("Everything is back to how it was.") else showAll(errors)
    }

    private val mutableWithSecrets = MutableStateFlow(false)

    /** Whether the settings file has keys and passwords. Kept only as long as the app runs, so that nobody saves them by accident. */
    val withSecrets = mutableWithSecrets.asStateFlow()

    fun setWithSecrets(on: Boolean) {
        mutableWithSecrets.value = on
    }

    fun choosingFile(launch: () -> Unit) = try {
        launch()
    } catch (e: ActivityNotFoundException) {
        Log.w("MainViewModel", "No file picker", e)
        show(app.getString(R.string.file_no_picker))
    }

    fun saveSettings(to: Uri) = run {
        // Both have records that don't go into the file, so another app couldn't end them properly.
        if (night.value.active) return@run show(app.getString(R.string.file_night))
        if (state.value.secondsLeft != null) return@run show(app.getString(R.string.file_waiting))
        val error = try {
            app.contentResolver.openOutputStream(to, "wt")?.use { it.write(SettingsFile.of(app, Build.MODEL).write(withSecrets.value).toByteArray()) }
            null
        } catch (e: IOException) {
            Log.w("MainViewModel", "The settings can't be saved", e)
            e.message
        }
        show(error ?: app.getString(R.string.file_saved))
    }

    private val mutableChosenFile = MutableStateFlow<SettingsFile?>(null)

    /** Read and waiting for a yes, because it can let others in. */
    val chosenFile = mutableChosenFile.asStateFlow()

    fun readSettings(from: Uri) = run {
        mutableChosenFile.value = try {
            app.contentResolver.openInputStream(from)?.use { SettingsFile.read(it.reader().readText()) }
        } catch (e: IOException) {
            Log.w("MainViewModel", "The settings can't be read", e)
            null
        } catch (e: JSONException) {
            Log.w("MainViewModel", "Not a settings file", e)
            null
        } ?: return@run show(app.getString(R.string.file_wrong))
    }

    fun forgetFile() {
        mutableChosenFile.value = null
    }

    fun loadSettings(file: SettingsFile) = run {
        forgetFile()
        // What was set before would be lost, so neither could be ended any more.
        if (night.value.active) return@run show(app.getString(R.string.file_night))
        if (state.value.secondsLeft != null) return@run show(app.getString(R.string.file_waiting))
        file.load(app, Build.MODEL, withSecrets.value)
        // Everything that runs still has the old settings, and would write them back.
        app.packageManager.getLaunchIntentForPackage(app.packageName)?.component?.let { app.startActivity(Intent.makeRestartActivityTask(it)) }
        exitProcess(0)
    }

    fun panic() = run { showAll(Panic(app).run(liftPrivacy = true)) }

    fun changeEffects(change: Effects.() -> Effects) = store.update(change)

    fun setZoom(percent: Int) = guarded(Guard.ZOOM, percent > 0) {
        if (percent == 0) {
            store.update { it.copy(zoomPercent = 0, shiftX = 0f, shiftY = 0f) }
            zoomFrame.restore()
            return@guarded null
        }
        // First, because Android picks the frame's colour when the zoom starts.
        if (store.effects.value.zoomPercent == 0) {
            zoomFrame.hide()?.let(::show)
            Thread.sleep(FRAME_MILLIS)
        }
        store.update { it.copy(zoomPercent = percent) }
        null
    }

    fun moveZoom(change: Effects.() -> Effects) = guarded(Guard.ZOOM, isRisky = true) {
        store.update(change)
        null
    }

    /** While a finger moves the slider of an overlay. [setTint] follows when it lifts. */
    fun previewTint(change: Effects.() -> Effects) = store.preview(change)

    fun endPreview() = store.endPreview()

    fun setTint(change: Effects.() -> Effects) {
        val before = store.saved()
        val wanted = before.change()
        val light = state.value.light
        val isRisky = isTooDark(visibleLight(light, before), visibleLight(light, wanted)) || isTooCovered(wanted)
        guarded(Guard.TINT, isRisky, isNeutral = tintLayer(wanted) == null) {
            store.update(change)
            null
        }
    }

    /** [dimmed] is what the light would be afterwards. */
    fun changeLight(id: String, dimmed: LightState.() -> LightState, change: LightController.() -> String?) {
        val effects = store.effects.value
        val now = state.value.light
        val isRisky = now != null && isTooDark(visibleLight(now, effects), visibleLight(now.dimmed(), effects))
        guarded(id, isRisky, isNeutral = false) { light.change() }
    }

    fun setInverted(on: Boolean) = guarded(Guard.INVERSION, on) { light.set(LightKeys.INVERSION, on) }

    fun changeColor(change: ColorAdjustment.() -> ColorAdjustment) {
        val wanted = store.effects.value.color.change()
        guarded(Guard.COLOR, isRisky(wanted), isNeutral = wanted == ColorAdjustment()) {
            store.update { it.copy(color = wanted) }
            ColorEngine(app).apply(wanted)
        }
    }

    /** For devices without root; with root the saturation is part of [changeColor]. */
    fun setSaturation(saturation: Float) = run { SaturationController(light, store).set(saturation)?.let(::show) }

    fun setAdbGuard(on: Boolean) = run {
        guard.update { copy(enabled = on) }
        // Without Shizuku or root, the page shows the way to Android's own switch.
        if (on && Privileges.active() != null) ServiceAccess.enable(app, AdbPromptService::class.java)?.let(::show)
    }

    fun lookForWifi() {
        mutableNearby.value = WifiSearch()
        viewModelScope.launch(Dispatchers.IO) {
            val known = WifiSearch(connected = wifi.connected(), saved = wifi.saved())
            // Unless the search was closed meanwhile.
            mutableNearby.update { it?.let { known } }
            val found = wifi.nearby()
            mutableNearby.update { it?.copy(searching = false, found = found) }
        }
    }

    fun stopLookingForWifi() {
        mutableNearby.value = null
    }

    fun trust(ssid: String) {
        val found = nearby.value?.accessPoints(ssid).orEmpty()
        guard.update { trust(ssid, found) }
    }

    fun distrust(ssid: String) = guard.update { copy(trusted = trusted - ssid) }

    fun changeAutomation(change: AutomationSettings.() -> AutomationSettings) = automationStore.update(change)

    fun setMqtt(wanted: MqttSettings) {
        mqttStore.update { wanted }
        MqttService.update(app)
    }

    fun changeNetwork(change: NetworkSettings.() -> NetworkSettings) {
        networkStore.update(change)
        NetworkService.update(app)
    }

    fun removeFromHomeAssistant() = run { show(MqttService.remove(mqtt.value) ?: app.getString(R.string.mqtt_removed)) }

    fun newToken() = automationStore.newToken()

    fun changeDialogs(change: DialogSettings.() -> DialogSettings) = dialogStore.update(change)

    fun newDialogKey() = dialogStore.newKey()

    fun messageShown() = mutableState.update { it.copy(message = null) }

    private fun show(text: String) = mutableState.update { it.copy(message = text) }

    private fun showAll(errors: List<String>) {
        if (errors.isNotEmpty()) show(errors.joinToString("\n"))
    }

    /** Runs [action] off the main thread, then reads everything again. */
    private fun run(action: () -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            commands.withLock {
                action()
                MqttService.refresh()
                val access = AccessState(
                    shizuku = ShizukuBackend.state(),
                    shizukuIsRoot = ShizukuBackend.isRoot(),
                    root = SuBackend.state(),
                    dhizuku = DhizukuAccess.state(app),
                    secureSettings = Privileges.canWriteSecureSettings(app),
                    hasShizukuApp = installedApps.hasShizuku(),
                )
                val display = if (access.canRunCommands) controller.read() else null
                val light = if (access.canRunCommands) light.read() else null
                val borders = if (access.hasRoot) underscan.read() else Borders()
                val privacy = if (access.canRunCommands) privacy.read() else PrivacyState()
                val policies = policies.read()
                val tweaks =
                    if (access.canRunCommands) settings.read(TWEAK_KEYS + VR_SETTING_KEYS) else emptyMap()
                val vr = vr.read()
                val opened = state.value.app?.app
                val current = opened?.let { installedApps.find(it.packageName) } ?: opened
                val details = current?.let { if (access.canRunCommands) appTweaks.read(it) else AppState(it) }
                    ?.let { it.copy(info = installedApps.info(it.app.packageName)) }
                val rotation = if (access.canRunCommands) rotation.read() else Rotation()
                val gain = range.read()
                mutableState.update {
                    it.copy(
                        access = access, display = display, borders = borders, rotation = rotation, gain = gain,
                        light = light, privacy = privacy, policies = policies,
                        tweaks = tweaks + vr?.properties.orEmpty(), vr = vr,
                        // Unless another app was opened meanwhile, or none.
                        app = if (it.app?.app?.packageName == opened?.packageName) details else it.app,
                        mayLookForWifi = wifi.mayLook(),
                    )
                }
            }
        }
    }
}
