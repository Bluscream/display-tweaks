package io.github.bluscream.displaytweaks.apps

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import io.github.bluscream.displaytweaks.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Runs while an app is open that a shortcut thawed, and freezes it again when the screen turns off or its notification
 * is tapped. Only a running service hears about the screen.
 */
class RefreezeService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Kept on disk, so that nothing stays thawed when Android ends the service in between. */
    private val prefs by lazy { getSharedPreferences(PREFS, MODE_PRIVATE) }
    private val screenOff = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = refreeze()
    }

    override fun onCreate() {
        super.onCreate()
        val filter = IntentFilter(Intent.ACTION_SCREEN_OFF)
        ContextCompat.registerReceiver(this, screenOff, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        intent?.getStringExtra(APP)?.let { prefs.edit(commit = true) { putBoolean(it, true) } }
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        ServiceCompat.startForeground(this, NOTIFICATION, notification(), type)
        if (intent?.action == FREEZE || prefs.all.isEmpty()) refreeze()
        return START_STICKY
    }

    override fun onDestroy() {
        unregisterReceiver(screenOff)
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun refreeze() {
        scope.launch {
            freezeNow(this@RefreezeService)?.let { Log.w("RefreezeService", it) }
        }
    }

    private fun notification(): Notification {
        val manager = getSystemService(NotificationManager::class.java)
        val name = getString(R.string.refreeze_channel)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, name, NotificationManager.IMPORTANCE_LOW))
        val apps = InstalledApps(this)
        val labels = prefs.all.keys.map { apps.find(it)?.label ?: it }.sorted().joinToString()
        val freeze = Intent(this, RefreezeService::class.java).setAction(FREEZE)
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_frozen)
            .setContentTitle(getString(R.string.refreeze_title, labels))
            .setContentText(getString(R.string.refreeze_text))
            .setContentIntent(PendingIntent.getService(this, 0, freeze, PendingIntent.FLAG_IMMUTABLE))
            .setOngoing(true)
            .build()
    }

    companion object {
        private const val APP = "app"
        private const val PREFS = "thawed"
        private const val FREEZE = "freeze"
        private const val CHANNEL = "thawed"
        private const val NOTIFICATION = 1

        fun start(context: Context, app: String) {
            context.startForegroundService(Intent(context, RefreezeService::class.java).putExtra(APP, app))
        }

        /** Freezes everything that shortcuts thawed. Returns the errors, or null. Blocks. */
        fun freezeNow(context: Context): String? {
            val prefs = context.getSharedPreferences(PREFS, MODE_PRIVATE)
            val tweaks = AppTweaks.of(context)
            val apps = InstalledApps(context)
            val errors = prefs.all.keys.mapNotNull { app ->
                // Something that became the keyboard or home screen meanwhile, or is gone, stays as it is.
                val error = if (apps.mayFreeze(app)) tweaks.setFrozen(app, true) else null
                // What fails stays on the list for the next time the screen turns off.
                if (error == null) prefs.edit(commit = true) { remove(app) }
                error?.let { "$app: $it" }
            }
            if (prefs.all.isEmpty()) context.stopService(Intent(context, RefreezeService::class.java))
            return errors.joinToString("\n").ifEmpty { null }
        }

        /** After a restart, for apps that were still thawed. What fails now is tried again when the screen turns off. */
        fun resume(context: Context) {
            if (context.getSharedPreferences(PREFS, MODE_PRIVATE).all.isEmpty()) return
            context.startForegroundService(Intent(context, RefreezeService::class.java).setAction(FREEZE))
        }
    }
}
