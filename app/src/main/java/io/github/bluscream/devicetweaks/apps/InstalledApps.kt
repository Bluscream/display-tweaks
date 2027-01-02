package io.github.bluscream.devicetweaks.apps

import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.provider.Settings
import android.util.Log
import androidx.annotation.StringRes
import androidx.core.content.pm.PackageInfoCompat
import io.github.bluscream.devicetweaks.R
import rikka.shizuku.ShizukuProvider
import java.io.File

/** Who put an app on the device. */
enum class AppKind(@param:StringRes val label: Int) {
    USER(R.string.app_user),
    SYSTEM(R.string.app_system),

    /** Added to Android by the maker of the device or of its chip. */
    VENDOR(R.string.app_vendor),
    ;

    companion object {
        private val VENDOR_FOLDERS = listOf("/vendor/", "/odm/", "/oem/", "/product/", "/system/vendor/", "/system/product/")

        /** An updated app has moved to /data, which hides who it came from: it then counts as a system app. */
        fun of(isSystem: Boolean, path: String): AppKind = when {
            !isSystem -> USER
            VENDOR_FOLDERS.any { path.startsWith(it) } -> VENDOR
            else -> SYSTEM
        }
    }
}

/** An [offline] app is cut off from every network. */
data class InstalledApp(
    val packageName: String,
    val label: String,
    val kind: AppKind,
    val frozen: Boolean,
    val offline: Boolean = false,
) {
    fun matches(search: String): Boolean =
        search.trim().let { label.contains(it, ignoreCase = true) || packageName.contains(it, ignoreCase = true) }
}

/** What Android knows about an app. Times are in milliseconds; [installer] is null when it came with the device or over adb. */
data class AppInfo(
    val version: String,
    val versionCode: Long,
    val installed: Long,
    val updated: Long,
    val targetSdk: Int,
    val minSdk: Int,
    val uid: Int,
    val apkBytes: Long,
    val installer: String?,
    /** False where freezing could lock the user out. */
    val mayFreeze: Boolean,
)

/** Android, Horizon OS or root stop working without them. Meta's updater has its own switch, because it may be one-way. */
private val KEPT = setOf(
    "android", "com.android.systemui", "com.android.settings", "com.android.phone", "com.android.shell",
    "com.android.providers.settings", "com.android.packageinstaller", "com.google.android.packageinstaller",
    "com.android.permissioncontroller", "com.google.android.permissioncontroller",
    "com.android.bluetooth", "com.google.android.networkstack", "com.oculus.horizon", "com.oculus.shellenv", "com.oculus.vrpowermanager",
    "com.oculus.vrshell", "com.oculus.systemux", "com.oculus.guardian", "com.oculus.panelapp.settings", "com.oculus.updater",
    "com.topjohnwu.magisk", "me.weishu.kernelsu",
)

private const val PROVIDERS = "com.android.providers."

/** Below this, a user id belongs to a part of Android itself, such as the network, and not to an app. */
private const val FIRST_APP_UID = 10_000
private const val UIDS_PER_USER = 100_000

/** Parts of Android and whatever it keeps running all the time, on every device and headset. */
fun isCore(packageName: String, uid: Int, isSystem: Boolean, isPersistent: Boolean): Boolean =
    packageName in KEPT || packageName.startsWith(PROVIDERS) || uid % UIDS_PER_USER < FIRST_APP_UID || isSystem && isPersistent

private const val ANY = PackageManager.MATCH_UNINSTALLED_PACKAGES

class InstalledApps(private val context: Context) {
    private val packages = context.packageManager

    /** Everything on the device, including what is frozen, by name. */
    fun list(): List<InstalledApp> {
        val isBlocked = NetworkBlocks.reader()
        // Android leaves out hidden apps, unless it is asked for uninstalled ones too.
        val visible = packages.getInstalledApplications(0).map { it.packageName }.toSet()
        return packages.getInstalledApplications(ANY).filter { it.isOnDevice }
            .map { describe(it, it.packageName !in visible, isBlocked) }
            .sortedWith(compareBy({ it.label.lowercase() }, { it.packageName }))
    }

    /** Null when it isn't installed. */
    fun find(packageName: String): InstalledApp? = try {
        packages.getApplicationInfo(packageName, ANY).takeIf { it.isOnDevice }
            ?.let { describe(it, Freezer.of(context).isFrozen(packageName), NetworkBlocks.reader()) }
    } catch (e: PackageManager.NameNotFoundException) {
        Log.i("InstalledApps", "$packageName is gone", e)
        null
    }

    private fun describe(app: ApplicationInfo, hidden: Boolean, isBlocked: ((Int) -> Boolean)?) = InstalledApp(
        app.packageName,
        app.loadLabel(packages).toString(),
        AppKind.of(app.flags and ApplicationInfo.FLAG_SYSTEM != 0, app.sourceDir.orEmpty()),
        frozen = !app.enabled || hidden,
        offline = isBlocked?.invoke(app.uid) == true,
    )

    /** Null when the app was uninstalled meanwhile. */
    fun info(packageName: String): AppInfo? = try {
        val info = packages.getPackageInfo(packageName, ANY)
        info.applicationInfo?.let { app ->
            AppInfo(
                info.versionName.orEmpty(), PackageInfoCompat.getLongVersionCode(info),
                info.firstInstallTime, info.lastUpdateTime, app.targetSdkVersion, app.minSdkVersion, app.uid,
                (listOfNotNull(app.sourceDir) + app.splitSourceDirs.orEmpty()).sumOf { File(it).length() },
                installer(packageName),
                mayFreeze(app),
            )
        }
    } catch (e: PackageManager.NameNotFoundException) {
        Log.i("InstalledApps", "$packageName is gone", e)
        null
    }

    /** False where freezing could lock the user out, and for an app that isn't there. */
    fun mayFreeze(packageName: String): Boolean = try {
        mayFreeze(packages.getApplicationInfo(packageName, ANY))
    } catch (e: PackageManager.NameNotFoundException) {
        Log.i("InstalledApps", "$packageName is gone", e)
        false
    }

    private fun mayFreeze(app: ApplicationInfo): Boolean {
        fun has(flag: Int) = app.flags and flag != 0
        return !isCore(app.packageName, app.uid, has(ApplicationInfo.FLAG_SYSTEM), has(ApplicationInfo.FLAG_PERSISTENT)) &&
            app.packageName !in inUse() && !context.getSystemService(DevicePolicyManager::class.java).isDeviceOwnerApp(app.packageName)
    }

    private fun installer(packageName: String): String? = try {
        packages.getInstallSourceInfo(packageName).installingPackageName
    } catch (e: PackageManager.NameNotFoundException) {
        Log.d("InstalledApps", "$packageName is hidden", e)
        null
    }

    /** What the screen and this app can't do without right now. */
    private fun inUse(): Set<String?> = homeScreens() + setOf(
        context.packageName,
        Settings.Secure.getString(context.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)?.substringBefore('/'),
        shizuku(),
    )

    /** The one in use, or all of them while none is the default: Android then names its own chooser. */
    private fun homeScreens(): Set<String> {
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val all = packages.queryIntentActivities(home, 0).map { it.activityInfo.packageName }.toSet()
        val current = packages.resolveActivity(home, 0)?.activityInfo?.packageName
        return if (current in all) setOfNotNull(current) else all
    }

    /** Whichever app provides Shizuku, because it has forks. */
    private fun shizuku(): String? = try {
        packages.getPermissionInfo(ShizukuProvider.PERMISSION, 0).packageName
    } catch (e: PackageManager.NameNotFoundException) {
        Log.d("InstalledApps", "No Shizuku", e)
        null
    }

    fun hasShizuku() = shizuku() != null

    /** Opens Shizuku-Next, which has a firewall but no direct way to it. Null when it isn't that Shizuku. */
    fun firewallApp(): Intent? = shizuku()?.takeIf { packages.getPackageInfo(it, 0).versionName.orEmpty().endsWith("-next") }
        ?.let(packages::getLaunchIntentForPackage)

    fun icon(packageName: String): Drawable? = try {
        packages.getApplicationInfo(packageName, ANY).loadIcon(packages)
    } catch (e: PackageManager.NameNotFoundException) {
        Log.i("InstalledApps", "$packageName is gone", e)
        null
    }
}
