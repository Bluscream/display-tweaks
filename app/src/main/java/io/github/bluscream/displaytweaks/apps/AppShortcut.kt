package io.github.bluscream.displaytweaks.apps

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
import io.github.bluscream.displaytweaks.R
import io.github.bluscream.displaytweaks.privilege.SuBackend
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val PACKAGE = "package"
private const val OWN = "own"
private const val ID = "app_"
private const val ICON_PIXELS = 192

/** Puts icons for apps on the home screen that also work while the app is frozen. */
object AppShortcut {
    fun isSupported(context: Context) = ShortcutManagerCompat.isRequestPinShortcutSupported(context)

    /** The home screen asks the user where to put it. */
    fun create(context: Context, app: InstalledApp, own: OwnShortcut? = null) {
        ShortcutManagerCompat.requestPinShortcut(context, shortcut(context, app, own), null)
    }

    /** Shows in the icons on the home screen what is frozen now: for [only] one app, or for all, which others may have changed. */
    fun update(context: Context, only: String? = null) {
        val pinned = ShortcutManagerCompat.getShortcuts(context, ShortcutManagerCompat.FLAG_MATCH_PINNED).map { it.id }.toSet()
        val apps = InstalledApps(context)
        val current = pinned.filter { it.startsWith(ID) }.mapNotNull { id ->
            // An app's own shortcut follows after a slash.
            val name = id.removePrefix(ID).substringBefore('/')
            val own = id.substringAfter('/', "")
            val app = name.takeIf { only == null || it == only }?.let(apps::find) ?: return@mapNotNull null
            if (own.isEmpty()) shortcut(context, app, null) else OwnShortcuts(context).of(name).firstOrNull { it.id == own }?.let { shortcut(context, app, it) }
        }
        if (current.isNotEmpty() && !ShortcutManagerCompat.updateShortcuts(context, current)) Log.w("AppShortcut", "Android refused new icons")
    }

    private fun shortcut(context: Context, app: InstalledApp, own: OwnShortcut?): ShortcutInfoCompat {
        val open = OpenAppActivity.intent(context, app.packageName, own?.id)
        val picture = own?.icon ?: InstalledApps(context).icon(app.packageName)
        val icon = picture?.toBitmap(ICON_PIXELS, ICON_PIXELS)?.let { if (app.frozen) grey(it) else it }
        return ShortcutInfoCompat.Builder(context, ID + app.packageName + own?.let { "/${it.id}" }.orEmpty())
            .setShortLabel(own?.label ?: app.label)
            .setIntent(open)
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
        val app = intent.getStringExtra(PACKAGE) ?: return finish()
        val own = intent.getStringExtra(OWN)
        lifecycleScope.launch {
            open(app, own)?.let { Toast.makeText(this@OpenAppActivity, it, Toast.LENGTH_LONG).show() }
            finish()
        }
    }

    private suspend fun open(name: String, own: String?): String? {
        val app = InstalledApps(this).find(name) ?: return getString(R.string.shortcut_gone)
        if (app.frozen) {
            withContext(Dispatchers.IO) { thaw(name) }?.let { return it }
            RefreezeService.start(this, name)
        }
        // Android needs a moment until a thawed app can be started.
        repeat(START_TRIES) {
            packageManager.getLaunchIntentForPackage(name)?.let { start ->
                val page = own?.let { id -> OwnShortcuts(this).of(name).firstOrNull { it.id == id }?.intent }
                return start((page ?: start).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), app.label)
            }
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

        /** [own] is one of the app's own shortcuts, instead of its first page. */
        fun intent(context: Context, app: String, own: String? = null): Intent =
            Intent(context, OpenAppActivity::class.java).setAction(Intent.ACTION_VIEW).putExtra(PACKAGE, app).putExtra(OWN, own)
    }
}
