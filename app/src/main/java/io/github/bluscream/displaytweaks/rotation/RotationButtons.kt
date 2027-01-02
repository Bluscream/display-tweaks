package io.github.bluscream.displaytweaks.rotation

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.display.DisplayManager
import android.os.Build
import android.provider.Settings
import android.view.Display
import android.widget.RemoteViews
import io.github.bluscream.displaytweaks.R
import io.github.bluscream.displaytweaks.automation.Command
import io.github.bluscream.displaytweaks.automation.CommandReceiver
import io.github.bluscream.displaytweaks.display.Rotation
import io.github.bluscream.displaytweaks.display.RotationController
import io.github.bluscream.displaytweaks.display.panelSize
import io.github.bluscream.displaytweaks.overlay.EffectsService
import io.github.bluscream.displaytweaks.safety.Guard
import io.github.bluscream.displaytweaks.safety.Safeguard
import io.github.bluscream.displaytweaks.settings.SystemSettings
import io.github.bluscream.displaytweaks.ui.MainActivity

/** Turns the screen for the notification, commands and the page. Blocks. */
class RotationControl(private val context: Context) {
    private val controller = RotationController(context, SystemSettings(context))
    private val isBuiltUpright get() = panelSize(context).run { width <= height }

    /** At once and without a question: a button that is always in reach turns it back just as fast. Returns an error, or null. */
    fun choose(mode: RotationMode): String? {
        val wanted = wanted(mode, controller.read())
        if (wanted.sensor != null && !EffectsService.status.value.running) return "The overlay service isn't running."
        return Safeguard.of(context).direct(Guard.ROTATION, isNeutral = true) { controller.set(wanted) }
    }

    fun wanted(mode: RotationMode, now: Rotation): Rotation {
        val display = context.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
        return mode.applyTo(now, isBuiltUpright, display.rotation * 90)
    }

    /** What is lit in the notification. Reads Android's settings directly, which needs no shell. */
    fun active(): Set<RotationMode> {
        val stored = RotationStore.of(context).settings.value
        fun setting(name: String) = Settings.System.getInt(context.contentResolver, name, 0)
        val degrees = if (setting(Settings.System.ACCELEROMETER_ROTATION) == 1) null else setting(Settings.System.USER_ROTATION).coerceIn(0, 3) * 90
        val now = Rotation(degrees, forced = stored.forced && degrees != null, sensor = stored.sensor)
        return setOfNotNull(RotationMode.of(now, isBuiltUpright), RotationMode.GUARD.takeIf { now.isGuarded })
    }
}

/** The rotation buttons in the notification shade. */
object RotationNotification {
    private const val CHANNEL = "rotation"
    private const val NOTIFICATION = 3

    /** As many as fit next to each other: on a phone the closed notification has room for four. */
    private const val PHONE_BUTTONS = 4
    private const val WIDE_DP = 600

    fun isAllowed(context: Context) = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /** Shows it with the current direction, or takes it away. */
    fun update(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        val settings = RotationStore.of(context).settings.value
        if (!settings.showsNotification || !isAllowed(context)) return manager.cancel(NOTIFICATION)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, context.getString(R.string.rotation_notification), NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(false) },
        )
        val buttons = RotationMode.entries.filter { it in settings.buttons }
        val active = RotationControl(context).active()
        val isWide = context.resources.configuration.smallestScreenWidthDp >= WIDE_DP
        val perRow = if (isWide) RotationMode.entries.size else PHONE_BUTTONS
        val notification = Notification.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_rotation_auto)
            .setStyle(Notification.DecoratedCustomViewStyle())
            .setCustomContentView(rows(context, listOf(buttons.take(perRow)), active))
            .setCustomBigContentView(rows(context, buttons.chunked(perRow), active))
            .setContentIntent(PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE))
            // Android lets everyone swipe away what should stay. It comes back until it is switched off in the app.
            .setDeleteIntent(send(context, null))
            .setOngoing(true).setShowWhen(false).setOnlyAlertOnce(true).setVisibility(Notification.VISIBILITY_PUBLIC)
            .build()
        manager.notify(NOTIFICATION, notification)
    }

    private fun rows(context: Context, rows: List<List<RotationMode>>, active: Set<RotationMode>) = RemoteViews(context.packageName, R.layout.rotation_rows).apply {
        rows.forEach { modes ->
            val row = RemoteViews(context.packageName, R.layout.rotation_row)
            modes.forEach { mode ->
                val isActive = mode in active
                row.addView(
                    R.id.row,
                    RemoteViews(context.packageName, if (isActive) R.layout.rotation_button_active else R.layout.rotation_button).apply {
                        setImageViewResource(R.id.button, mode.icon)
                        setContentDescription(R.id.button, context.getString(mode.label))
                        setOnClickPendingIntent(R.id.button, send(context, mode))
                    },
                )
            }
            addView(R.id.rows, row)
        }
    }

    private fun send(context: Context, mode: RotationMode?) = PendingIntent.getBroadcast(
        context, mode?.ordinal ?: RotationMode.entries.size,
        Intent(context, RotationReceiver::class.java).setAction(mode?.name ?: RotationReceiver.SHOW), PendingIntent.FLAG_IMMUTABLE,
    )
}

/** Hears the buttons of [RotationNotification]. */
class RotationReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val mode = RotationMode.entries.firstOrNull { it.name == intent.action }
        if (mode == null) return RotationNotification.update(context)
        val done = goAsync()
        Safeguard.inBackground(context) {
            try {
                listOfNotNull(RotationControl(context).choose(mode))
            } finally {
                RotationNotification.update(context)
                CommandReceiver.announce(Command.ROTATION)
                done.finish()
            }
        }
    }

    companion object {
        const val SHOW = "show"
    }
}
