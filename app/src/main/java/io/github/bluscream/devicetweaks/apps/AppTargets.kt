package io.github.bluscream.devicetweaks.apps

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.res.Resources
import android.graphics.drawable.Drawable
import android.util.Log
import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserException
import java.io.IOException
import java.net.URISyntaxException

/** A [target] as the user sees it. [detail] tells pages with the same name apart. */
data class OfferedTarget(val target: AppTarget, val label: String, val detail: String, val icon: Drawable?)

/** Finds what can be opened in an app, also while it is frozen, when Android tells nobody. Blocks. */
class AppTargets(private val context: Context) {
    private val packages = context.packageManager
    private val app = InstalledApps(context)

    /** The app itself first, then its shortcuts, then its pages by name. Large apps have hundreds, so [withIcons] is only for showing them. */
    fun of(packageName: String, withIcons: Boolean = true): List<OfferedTarget> {
        val info = info(packageName) ?: return emptyList()
        val name = info.applicationInfo?.loadLabel(packages)?.toString() ?: packageName
        val main = OfferedTarget(AppTarget.Main, name, packageName, if (withIcons) app.icon(packageName) else null)
        val pages = info.activities.orEmpty().filter { it.exported && it.permission == null && it.enabled }.map {
            val icon = if (withIcons) it.loadIcon(packages) else null
            OfferedTarget(AppTarget.Page(it.name), it.loadLabel(packages).toString(), it.name.removePrefix(packageName), icon)
        }
        return listOf(main) + shortcuts(info, withIcons).map { it.first } + pages.sortedWith(compareBy({ it.label.lowercase() }, { it.detail }))
    }

    /** The app's wizards for shortcuts, which ask what exactly to open. */
    fun wizards(packageName: String): List<ActivityInfo> =
        packages.queryIntentActivities(Intent(Intent.ACTION_CREATE_SHORTCUT).setPackage(packageName), 0).map { it.activityInfo }

    /** Null when the app no longer offers it. */
    fun find(link: AppLink): OfferedTarget? = when (val target = link.target) {
        is AppTarget.Made -> OfferedTarget(target, target.label, link.app, app.icon(link.app))
        else -> of(link.app).firstOrNull { it.target == target }
    }

    /** What opens [link], or null when it is gone or not safe to open. */
    fun intent(link: AppLink): Intent? = when (val target = link.target) {
        AppTarget.Main -> packages.getLaunchIntentForPackage(link.app)
        is AppTarget.Page -> Intent(Intent.ACTION_MAIN).setComponent(ComponentName(link.app, target.name))
        is AppTarget.Shortcut -> info(link.app)?.let { shortcuts(it, withIcons = false) }?.firstOrNull { it.first.target == target }?.second?.let(::safe)
        is AppTarget.Made -> try {
            safe(Intent.parseUri(target.uri, Intent.URI_INTENT_SCHEME))
        } catch (e: URISyntaxException) {
            Log.w(TAG, "Not an intent", e)
            null
        }
    }

    /**
     * Other apps wrote these intents, and they are started in the name of this app. So they must not reach its own private
     * parts, nor hand out access to files.
     */
    fun safe(foreign: Intent): Intent? {
        val intent = Intent(foreign).apply {
            selector = null
            clipData = null
            flags = flags and GRANTS.inv()
        }
        val target = intent.resolveActivityInfo(packages, 0) ?: return null
        // Nor anything that asks for a permission, which this app might have and the other one not.
        return intent.takeIf { target.packageName != context.packageName && target.permission == null }
    }

    private fun info(packageName: String): PackageInfo? = try {
        val flags = PackageManager.GET_ACTIVITIES or PackageManager.GET_META_DATA or PackageManager.MATCH_DISABLED_COMPONENTS or
            PackageManager.MATCH_UNINSTALLED_PACKAGES
        packages.getPackageInfo(packageName, flags)
    } catch (e: PackageManager.NameNotFoundException) {
        Log.i(TAG, "$packageName is gone", e)
        null
    } catch (e: RuntimeException) {
        // Too much for one answer of Android, with very large apps.
        Log.w(TAG, "$packageName can't be read", e)
        null
    }

    /** Whatever is wrong with the files of another app, it only costs its shortcuts. */
    private fun shortcuts(info: PackageInfo, withIcons: Boolean): List<Pair<OfferedTarget, Intent>> = try {
        val resources = info.applicationInfo?.let(packages::getResourcesForApplication)
        val files = info.activities.orEmpty().mapNotNull { it.metaData?.getInt(META, 0)?.takeIf { id -> id != 0 } }.distinct()
        if (resources == null) emptyList() else files.flatMap { read(resources, it, info.packageName, withIcons) }.distinctBy { it.first.target }
    } catch (e: PackageManager.NameNotFoundException) {
        unreadable(info, e)
    } catch (e: XmlPullParserException) {
        unreadable(info, e)
    } catch (e: IOException) {
        unreadable(info, e)
    } catch (e: RuntimeException) {
        unreadable(info, e)
    }

    private fun unreadable(info: PackageInfo, e: Exception): List<Pair<OfferedTarget, Intent>> {
        Log.i(TAG, "The shortcuts of ${info.packageName} can't be read", e)
        return emptyList()
    }

    private fun read(
        resources: Resources, file: Int, packageName: String, withIcons: Boolean,
    ): List<Pair<OfferedTarget, Intent>> = resources.getXml(file).use { xml ->
        val found = mutableListOf<Pair<OfferedTarget, Intent>>()
        var offered: OfferedTarget? = null
        var intent: Intent? = null
        while (xml.next() != XmlPullParser.END_DOCUMENT) {
            if (xml.eventType == XmlPullParser.END_TAG && xml.name == "shortcut") {
                val complete = offered
                val opens = intent
                if (complete != null && opens != null && complete.label.isNotEmpty()) found += complete to opens
                offered = null
                intent = null
            }
            if (xml.eventType != XmlPullParser.START_TAG) continue
            if (xml.name == "shortcut" && xml.getAttributeBooleanValue(ANDROID, "enabled", true)) {
                fun resource(name: String) = xml.getAttributeResourceValue(ANDROID, name, 0).takeIf { it != 0 }
                val id = xml.getAttributeValue(ANDROID, "shortcutId").orEmpty()
                val label = (resource("shortcutShortLabel") ?: resource("shortcutLongLabel"))?.let(resources::getString).orEmpty()
                val icon = if (withIcons) resource("icon")?.let { drawable(resources, it) } else null
                offered = OfferedTarget(AppTarget.Shortcut(id), label, id, icon).takeIf { id.isNotEmpty() }
            }
            // The last one is the page itself; the ones before only lie below it.
            if (xml.name == "intent" && offered != null) {
                intent = Intent.parseIntent(resources, xml, Xml.asAttributeSet(xml)).apply { if (component == null) setPackage(packageName) }
            }
        }
        found
    }

    private fun drawable(resources: Resources, id: Int): Drawable? = try {
        resources.getDrawable(id, null)
    } catch (e: Resources.NotFoundException) {
        Log.d(TAG, "No icon", e)
        null
    }

    private companion object {
        const val TAG = "AppTargets"
        const val META = "android.app.shortcuts"
        const val ANDROID = "http://schemas.android.com/apk/res/android"
        const val GRANTS = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
            Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or Intent.FLAG_GRANT_PREFIX_URI_PERMISSION
    }
}
