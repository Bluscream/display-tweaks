package io.github.bluscream.displaytweaks.vr

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.util.Log
import androidx.annotation.StringRes
import io.github.bluscream.displaytweaks.R
import io.github.bluscream.displaytweaks.privilege.Privileges

private const val META_SETTINGS = "com.oculus.panelapp.settings"
private const val ANDROID_SETTINGS = "com.android.settings"

/**
 * A screen that Horizon OS has but hides, or that takes many steps to reach. The package is always named: Horizon OS
 * sends Android's own settings actions to its own panel otherwise.
 */
enum class VrShortcut(
    @param:StringRes val label: Int,
    private val packageName: String,
    private val action: String = Intent.ACTION_MAIN,
    private val activity: String? = null,
    private val path: String? = null,
) {
    QUICK(R.string.vr_open_quick, META_SETTINGS, "com.oculus.action.QUICK_SETTINGS"),
    QUEST(R.string.vr_open_quest, META_SETTINGS, "com.oculus.action.SETTINGS"),
    POWER(R.string.vr_open_power, META_SETTINGS, "com.oculus.action.SETTINGS", path = "/power"),
    UPDATE(R.string.vr_open_update, META_SETTINGS, "com.oculus.action.SOFTWARE_UPDATE_SETTINGS"),
    BOUNDARY(R.string.vr_open_boundary, "com.oculus.guardiansetup", activity = ".MainActivity"),
    DEVELOPER(R.string.vr_open_developer, ANDROID_SETTINGS, Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS),
    APPS(R.string.vr_open_apps, ANDROID_SETTINGS, activity = ".Settings\$ManageApplicationsActivity"),
    ACCESSIBILITY(R.string.vr_open_accessibility, ANDROID_SETTINGS, activity = ".Settings\$AccessibilitySettingsActivity"),
    DATE(R.string.vr_open_date, ANDROID_SETTINGS, activity = ".Settings\$DateTimeSettingsActivity"),
    VPN(R.string.vr_open_vpn, ANDROID_SETTINGS, activity = ".Settings\$VpnSettingsActivity"),
    KEYBOARDS(R.string.vr_open_keyboards, ANDROID_SETTINGS, activity = ".Settings\$AvailableVirtualKeyboardActivity"),
    FILES(R.string.vr_open_files, "com.android.documentsui", activity = ".files.FilesActivity"),
    METRICS(R.string.vr_open_metrics, "com.oculus.ovrmonitormetricsservice", activity = ".MainActivity"),
    ;

    /** Opens the screen as this app, or through a shell when only that may. Returns an error, or null. */
    fun open(context: Context): String? {
        val intent = Intent(action).setPackage(packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        activity?.let { intent.component = ComponentName(packageName, packageName + it) }
        path?.let { intent.putExtra("uri", it) }
        return try {
            context.startActivity(intent)
            null
        } catch (e: ActivityNotFoundException) {
            Log.i("VrShortcut", "$name doesn't exist here", e)
            "This headset doesn't have that screen."
        } catch (e: SecurityException) {
            Log.i("VrShortcut", "$name needs a shell", e)
            openThroughShell()
        }
    }

    private fun openThroughShell(): String? {
        val target = activity?.let { listOf("-n", "$packageName/$packageName$it") } ?: listOf("-p", packageName)
        val argv = listOf("am", "start", "-a", action) + target + path?.let { listOf("--es", "uri", it) }.orEmpty()
        val result = Privileges.exec(*argv.toTypedArray())
        // `am` reports some failures only in its text.
        return if (result.ok && "Error" !in result.output) null else "The screen can't be opened: ${result.output}"
    }
}
