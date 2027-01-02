package io.github.bluscream.devicetweaks.network

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.SystemClock
import android.util.Base64
import android.util.Log
import androidx.core.graphics.drawable.toBitmap
import io.github.bluscream.devicetweaks.R
import io.github.bluscream.devicetweaks.apps.AppLink
import io.github.bluscream.devicetweaks.apps.AppShortcut
import io.github.bluscream.devicetweaks.apps.AppTargets
import io.github.bluscream.devicetweaks.apps.AppTweaks
import io.github.bluscream.devicetweaks.apps.FirewallGuide
import io.github.bluscream.devicetweaks.apps.Freezer
import io.github.bluscream.devicetweaks.apps.GAME_FRAME_RATES
import io.github.bluscream.devicetweaks.apps.GAME_SCALES
import io.github.bluscream.devicetweaks.apps.GameLimits
import io.github.bluscream.devicetweaks.apps.InstalledApp
import io.github.bluscream.devicetweaks.apps.InstalledApps
import io.github.bluscream.devicetweaks.apps.OpenAppActivity
import io.github.bluscream.devicetweaks.apps.appTable
import io.github.bluscream.devicetweaks.button.AppButton
import io.github.bluscream.devicetweaks.button.AppButtonService
import io.github.bluscream.devicetweaks.button.ButtonApps
import io.github.bluscream.devicetweaks.overlay.EffectsService
import io.github.bluscream.devicetweaks.power.PowerMenuService
import io.github.bluscream.devicetweaks.privilege.Privileges
import io.github.bluscream.devicetweaks.settings.SystemSettings
import io.github.bluscream.devicetweaks.vr.Headset
import java.io.ByteArrayOutputStream
import org.json.JSONArray
import org.json.JSONObject

/** What others in the network can see and do with the installed apps. Null where there is no such app. Blocks. */
interface Apps {
    fun list(): JSONArray

    /** Small pictures as data addresses. Apps without one are left out. */
    fun icons(names: List<String>): JSONObject
    fun details(name: String): JSONObject?
    fun targets(name: String): JSONArray?

    /** Returns an error, or null on success. Throws an [HttpException] for orders that make no sense. */
    fun order(name: String, order: AppOrder): String?
}

/** [changed] runs after everything that an open list would have to show. */
class RemoteApps(private val context: Context, private val changed: () -> Unit) : Apps {
    private val installed = InstalledApps(context)
    private val tweaks = AppTweaks.of(context)
    private val targets = AppTargets(context)
    private val button = AppButton(context, SystemSettings(context))
    private var last: Pair<Long, JSONArray>? = null

    /** Reading hundreds of apps takes seconds, so requests that come together share one answer. */
    override fun list(): JSONArray = synchronized(this) {
        val now = SystemClock.elapsedRealtime()
        last?.takeIf { now - it.first < SHARED_MILLIS }?.second
            ?: appTable(installed.list(), installed::info).also { last = SystemClock.elapsedRealtime() to it }
    }

    override fun icons(names: List<String>) = JSONObject().apply { names.forEach { name -> icon(name)?.let { put(name, it) } } }

    private fun icon(name: String): String? = try {
        installed.icon(name)?.toBitmap(ICON_PIXELS, ICON_PIXELS)?.let { bitmap ->
            val bytes = ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.WEBP_LOSSY, QUALITY, it) }
            "data:image/webp;base64," + Base64.encodeToString(bytes.toByteArray(), Base64.NO_WRAP)
        }
    } catch (e: RuntimeException) {
        // Other apps drew these.
        Log.i(TAG, "No icon for $name", e)
        null
    } catch (e: OutOfMemoryError) {
        Log.w(TAG, "The icon of $name is too large", e)
        null
    }

    override fun details(name: String): JSONObject? {
        val app = installed.find(name) ?: return null
        val state = tweaks.read(app)
        val info = installed.info(name)
        return appTable(listOf(app)) { info }.getJSONObject(0).apply {
            put("canFreeze", info?.mayFreeze == true && Freezer.of(context).isReady)
            put("muted", state.muted ?: JSONObject.NULL).put("mayPauseOthers", state.mayPauseOthers ?: JSONObject.NULL)
            put("notifications", state.notifications ?: JSONObject.NULL)
            state.game?.let { limits ->
                put("game", JSONObject().put("scale", limits.scale ?: JSONObject.NULL).put("fps", limits.fps ?: JSONObject.NULL))
                put("scales", JSONArray(GAME_SCALES.filterNotNull())).put("frameRates", JSONArray(GAME_FRAME_RATES.filterNotNull()))
            }
            put("hasButton", Headset.of(context) == null && (Privileges.active() != null || Privileges.canWriteSecureSettings(context)))
            put("onButton", JSONArray(ButtonApps.of(context).links.value.filter { it.app == name }.map { "$it" }))
            put("hasShortcut", AppShortcut.isSupported(context)).put("hasFirewall", installed.firewallApp() != null)
        }
    }

    override fun targets(name: String): JSONArray? {
        installed.find(name) ?: return null
        return JSONArray(
            targets.of(name, withIcons = false).map {
                JSONObject().put("link", "${AppLink(name, it.target)}").put("label", it.label.take(LONGEST_LABEL)).put("detail", it.detail)
            },
        )
    }

    override fun order(name: String, order: AppOrder): String? {
        val app = installed.find(name) ?: throw HttpException(NOT_FOUND, "There is no app with this name.")
        val error = when (order) {
            is AppOrder.Freeze -> tweaks.freeze(name, order.on)
            is AppOrder.Mute -> tweaks.mute(name, order.on)
            is AppOrder.PauseOthers -> tweaks.allowPausingOthers(name, order.on)
            is AppOrder.Notifications ->
                if (Headset.of(context) == null) throw HttpException(BAD_REQUEST, "Only a headset has this.") else tweaks.showNotifications(name, order.on)
            is AppOrder.Scale -> limit(name) { copy(scale = order.scale) }
            is AppOrder.Fps -> limit(name) { copy(fps = order.fps) }
            // What is on the button already may also come off when the app no longer offers it.
            is AppOrder.OnButton -> button.set(if (order.on) offered(name, order.link) else AppLink.of(order.link).copy(app = name), order.on)
            is AppOrder.Launch -> launch(app, offered(name, order.link))
            is AppOrder.Shortcut -> offered(name, order.link).let { link ->
                open(null) ?: if (AppShortcut.create(context, app, link.target)) null else context.getString(R.string.shortcut_refused)
            }
            AppOrder.Firewall -> firewall(name)
        }
        synchronized(this) { last = null }
        changed()
        return error
    }

    private fun limit(name: String, change: GameLimits.() -> GameLimits): String? {
        val now = installed.find(name)?.let(tweaks::read)?.game ?: throw HttpException(BAD_REQUEST, "Android has no limits for this app.")
        return tweaks.limitGame(name, now.change())
    }

    /** What fails later only shows on the device, so what can be known before is checked here. */
    private fun launch(app: InstalledApp, link: AppLink): String? {
        val error = when {
            app.frozen && !Freezer.of(context).isReady -> context.getString(R.string.app_needs_access)
            !app.frozen && targets.intent(link) == null -> context.getString(R.string.shortcut_no_screen, app.label)
            else -> open { OpenAppActivity.intent(context, link) }
        }
        if (error != null || !app.frozen) return error
        // It is thawed on the way, and the answer shows how the app is then.
        repeat(THAW_TRIES) {
            if (installed.find(app.packageName)?.frozen == false) return null
            Thread.sleep(THAW_MILLIS)
        }
        return context.getString(R.string.remote_still_frozen, app.label)
    }

    /** Only what the app itself offers: a link could also hold any intent, which a stranger must not be able to send. */
    private fun offered(name: String, text: String): AppLink {
        val link = AppLink.of(text)
        val isOffered = link.app == name && targets.of(name, withIcons = false).any { it.target == link.target }
        return if (isOffered) link else throw HttpException(BAD_REQUEST, "The app doesn't offer this.")
    }

    private fun firewall(name: String): String? {
        val firewall = installed.firewallApp() ?: throw HttpException(BAD_REQUEST, "There is no Shizuku with a firewall.")
        return open(null) ?: FirewallGuide.prepare(context, name)
            ?: open { Intent(firewall).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK) }
    }

    /** Opens something on the device. Android ignores that without a word when it comes from the background, unless a service of this app runs. */
    private fun open(intent: (() -> Intent)?): String? {
        val mayOpen = EffectsService.status.value.running || AppButtonService.running.value || PowerMenuService.running.value
        if (!mayOpen) return context.getString(R.string.remote_open_needs_service)
        intent?.let { context.startActivity(it().addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        return null
    }

    private companion object {
        const val TAG = "RemoteApps"
        const val SHARED_MILLIS = 5000L
        const val ICON_PIXELS = 72
        const val QUALITY = 80
        const val LONGEST_LABEL = 200
        const val THAW_TRIES = 25
        const val THAW_MILLIS = 200L
    }
}
