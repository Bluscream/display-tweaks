package io.github.bluscream.displaytweaks.apps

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
private const val ID = "app_"
private const val ICON_PIXELS = 192

/** Puts icons for apps on the home screen that also work while the app is frozen. */
object AppShortcut {
    fun isSupported(context: Context) = ShortcutManagerCompat.isRequestPinShortcutSupported(context)

    /** The home screen asks the user where to put it. */
    fun create(context: Context, app: InstalledApp) {
        ShortcutManagerCompat.requestPinShortcut(context, shortcut(context, app), null)
    }

    /** Shows in the icons on the home screen what is frozen now: for [only] one app, or for all, which others may have changed. */
    fun update(context: Context, only: String? = null) {
        val pinned = ShortcutManagerCompat.getShortcuts(context, ShortcutManagerCompat.FLAG_MATCH_PINNED).map { it.id }.toSet()
        val names = pinned.filter { it.startsWith(ID) }.map { it.removePrefix(ID) }.filter { only == null || it == only }
        val current = names.mapNotNull(InstalledApps(context)::find).map { shortcut(context, it) }
        if (current.isNotEmpty() && !ShortcutManagerCompat.updateShortcuts(context, current)) Log.w("AppShortcut", "Android refused new icons")
    }

    private fun shortcut(context: Context, app: InstalledApp): ShortcutInfoCompat {
        val open = Intent(context, OpenAppActivity::class.java).setAction(Intent.ACTION_VIEW).putExtra(PACKAGE, app.packageName)
        val icon = InstalledApps(context).icon(app.packageName)?.toBitmap(ICON_PIXELS, ICON_PIXELS)?.let { if (app.frozen) grey(it) else it }
        return ShortcutInfoCompat.Builder(context, ID + app.packageName)
            .setShortLabel(app.label)
            .setIntent(open)
            .setIcon(icon?.let(IconCompat::createWithBitmap) ?: IconCompat.createWithResource(context, R.mipmap.ic_launcher))
            .build()
    }

    private fun grey(icon: Bitmap): Bitmap {
        val paint = Paint().apply { colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) }) }
        return createBitmap(icon.width, icon.height).applyCanvas { drawBitmap(icon, 0f, 0f, paint) }
    }
}

/** What a shortcut opens: thaws the app if it is frozen, starts it, and leaves [RefreezeService] to freeze it again. */
class OpenAppActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = intent.getStringExtra(PACKAGE) ?: return finish()
        lifecycleScope.launch {
            open(app)?.let { Toast.makeText(this@OpenAppActivity, it, Toast.LENGTH_LONG).show() }
            finish()
        }
    }

    private suspend fun open(name: String): String? {
        val app = InstalledApps(this).find(name) ?: return getString(R.string.shortcut_gone)
        if (app.frozen) {
            withContext(Dispatchers.IO) { thaw(name) }?.let { return it }
            RefreezeService.start(this, name)
        }
        // Android needs a moment until a thawed app can be started.
        repeat(START_TRIES) {
            packageManager.getLaunchIntentForPackage(name)?.let { start ->
                startActivity(start.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return null
            }
            delay(TRY_MILLIS)
        }
        return getString(R.string.shortcut_no_screen, app.label)
    }

    private suspend fun thaw(name: String): String? {
        // Shizuku introduces itself a moment after this app has started.
        val freezer = Freezer.of(this)
        repeat(ACCESS_TRIES) { if (!freezer.isReady) delay(TRY_MILLIS) }
        if (!freezer.isReady && !SuBackend.requestPermission()) return getString(R.string.app_needs_access)
        return AppTweaks.of(this).setFrozen(name, false)?.also { Log.w("OpenAppActivity", "$name: $it") }
    }

    private companion object {
        const val TRY_MILLIS = 100L
        const val START_TRIES = 20
        const val ACCESS_TRIES = 30
    }
}
