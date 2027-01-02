package io.github.bluscream.devicetweaks.apps

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.applyCanvas
import androidx.core.graphics.createBitmap
import androidx.core.graphics.drawable.IconCompat
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.lifecycleScope
import io.github.bluscream.devicetweaks.R
import io.github.bluscream.devicetweaks.privilege.SuBackend
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val PACKAGE = "package"
private const val LINK = "link"
private const val ID = "app_"
private const val ICON_PIXELS = 192

/** Puts icons for apps on the home screen that also work while the app is frozen. */
object AppShortcut {
    fun isSupported(context: Context) = ShortcutManagerCompat.isRequestPinShortcutSupported(context)

    /** The home screen asks the user where to put it. Returns false when it doesn't, or when the app no longer offers [target]. */
    fun create(context: Context, app: InstalledApp, target: AppTarget): Boolean =
        shortcut(context, app, target)?.let { ShortcutManagerCompat.requestPinShortcut(context, it, null) } == true

    /** Shows in the icons on the home screen what is frozen now: for [only] one app, or for all, which others may have changed. */
    fun update(context: Context, only: String? = null) {
        val pinned = ShortcutManagerCompat.getShortcuts(context, ShortcutManagerCompat.FLAG_MATCH_PINNED).map { it.id }.toSet()
        val apps = InstalledApps(context)
        val current = pinned.filter { it.startsWith(ID) }.map { AppLink.of(it.removePrefix(ID)) }
            .filter { only == null || it.app == only }.mapNotNull { link -> apps.find(link.app)?.let { shortcut(context, it, link.target) } }
        if (current.isNotEmpty() && !ShortcutManagerCompat.updateShortcuts(context, current)) Log.w("AppShortcut", "Android refused new icons")
    }

    /** Null when the app no longer offers [target]. */
    private fun shortcut(context: Context, app: InstalledApp, target: AppTarget): ShortcutInfoCompat? {
        val link = AppLink(app.packageName, target)
        val offer = AppTargets(context).find(link) ?: return null
        val icon = offer.icon?.toBitmap(ICON_PIXELS, ICON_PIXELS)?.let { if (app.frozen) grey(it) else it }
        return ShortcutInfoCompat.Builder(context, ID + link)
            .setShortLabel(offer.label.ifEmpty { app.label })
            .setIntent(OpenAppActivity.intent(context, link))
            .setIcon(icon?.let(IconCompat::createWithBitmap) ?: IconCompat.createWithResource(context, R.mipmap.ic_launcher))
            .build()
    }

    private fun grey(icon: Bitmap): Bitmap {
        val paint = Paint().apply { colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) }) }
        return createBitmap(icon.width, icon.height).applyCanvas { drawBitmap(icon, 0f, 0f, paint) }
    }
}

/** What a shortcut and the accessibility button open: thaws the app if it is frozen, starts it, and leaves [RefreezeService] to freeze it again. */
class OpenAppActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Older shortcuts only name the app.
        val link = intent.getStringExtra(LINK)?.let(AppLink::of) ?: intent.getStringExtra(PACKAGE)?.let(::AppLink) ?: return finish()
        lifecycleScope.launch {
            open(link)?.let { Toast.makeText(this@OpenAppActivity, it, Toast.LENGTH_LONG).show() }
            finish()
        }
    }

    private suspend fun open(link: AppLink): String? {
        val name = link.app
        val app = InstalledApps(this).find(name) ?: return getString(R.string.shortcut_gone)
        if (app.frozen) {
            withContext(Dispatchers.IO) { thaw(name) }?.let { return it }
            RefreezeService.start(this, name)
        }
        // Android needs a moment until a thawed app can be started.
        repeat(START_TRIES) {
            AppTargets(this).intent(link)?.let { return start(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), app.label) }
            delay(TRY_MILLIS)
        }
        return getString(R.string.shortcut_no_screen, app.label)
    }

    private fun start(intent: Intent, label: String): String? = try {
        startActivity(intent)
        null
    } catch (e: ActivityNotFoundException) {
        Log.w("OpenAppActivity", "Nothing to open", e)
        getString(R.string.shortcut_no_screen, label)
    } catch (e: SecurityException) {
        // Some apps open their pages only to the home screen.
        Log.w("OpenAppActivity", "Not allowed to open", e)
        getString(R.string.shortcut_no_screen, label)
    }

    private suspend fun thaw(name: String): String? {
        // Shizuku introduces itself a moment after this app has started.
        val freezer = Freezer.of(this)
        repeat(ACCESS_TRIES) { if (!freezer.isReady) delay(TRY_MILLIS) }
        if (!freezer.isReady && !SuBackend.requestPermission()) return getString(R.string.app_needs_access)
        return AppTweaks.of(this).setFrozen(name, false)?.also { Log.w("OpenAppActivity", "$name: $it") }
    }

    companion object {
        private const val TRY_MILLIS = 100L
        private const val START_TRIES = 20
        private const val ACCESS_TRIES = 30

        fun intent(context: Context, link: AppLink): Intent =
            Intent(context, OpenAppActivity::class.java).setAction(Intent.ACTION_VIEW).putExtra(LINK, "$link")
    }
}
