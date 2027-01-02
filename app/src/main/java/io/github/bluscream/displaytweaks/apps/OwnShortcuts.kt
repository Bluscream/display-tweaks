package io.github.bluscream.displaytweaks.apps

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Resources
import android.graphics.drawable.Drawable
import android.util.Log
import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserException
import java.io.IOException

/** A page inside of an app that the app itself offers as a shortcut. */
data class OwnShortcut(val id: String, val label: String, val icon: Drawable?, val intent: Intent)

/** Reads the shortcuts from an app's files, because Android only tells them to the home screen, and not for a frozen app. */
class OwnShortcuts(private val context: Context) {
    private val packages = context.packageManager

    fun of(packageName: String): List<OwnShortcut> = try {
        val flags = PackageManager.GET_ACTIVITIES or PackageManager.GET_META_DATA or PackageManager.MATCH_DISABLED_COMPONENTS or
            PackageManager.MATCH_UNINSTALLED_PACKAGES
        val info = packages.getPackageInfo(packageName, flags)
        val resources = info.applicationInfo?.let(packages::getResourcesForApplication)
        val files = info.activities.orEmpty().mapNotNull { it.metaData?.getInt(META, 0)?.takeIf { id -> id != 0 } }.distinct()
        if (resources == null) emptyList() else files.flatMap { read(resources, it, packageName) }.distinctBy { it.id }
    } catch (e: PackageManager.NameNotFoundException) {
        Log.i(TAG, "$packageName is gone", e)
        emptyList()
    } catch (e: Resources.NotFoundException) {
        Log.i(TAG, "$packageName hides its shortcuts", e)
        emptyList()
    } catch (e: XmlPullParserException) {
        Log.i(TAG, "$packageName has odd shortcuts", e)
        emptyList()
    } catch (e: IOException) {
        Log.i(TAG, "$packageName has unreadable shortcuts", e)
        emptyList()
    }

    private fun read(resources: Resources, file: Int, packageName: String): List<OwnShortcut> = resources.getXml(file).use { xml ->
        val found = mutableListOf<OwnShortcut>()
        var current: OwnShortcut? = null
        while (xml.next() != XmlPullParser.END_DOCUMENT) {
            if (xml.eventType == XmlPullParser.END_TAG && xml.name == "shortcut") {
                current?.takeIf { it.intent.action != null }?.let(found::add)
                current = null
            }
            if (xml.eventType != XmlPullParser.START_TAG) continue
            if (xml.name == "shortcut" && xml.getAttributeBooleanValue(ANDROID, "enabled", true)) {
                fun resource(name: String) = xml.getAttributeResourceValue(ANDROID, name, 0).takeIf { it != 0 }
                current = OwnShortcut(
                    xml.getAttributeValue(ANDROID, "shortcutId").orEmpty(),
                    (resource("shortcutShortLabel") ?: resource("shortcutLongLabel"))?.let(resources::getString).orEmpty(),
                    resource("icon")?.let { drawable(resources, it) },
                    Intent(),
                )
            }
            // The last one is the page itself; the ones before only lie below it.
            if (xml.name == "intent") current = current?.copy(intent = Intent.parseIntent(resources, xml, Xml.asAttributeSet(xml)).apply { if (component == null) setPackage(packageName) })
        }
        found.filter { it.id.isNotEmpty() && it.label.isNotEmpty() }
    }

    private fun drawable(resources: Resources, id: Int): Drawable? = try {
        resources.getDrawable(id, null)
    } catch (e: Resources.NotFoundException) {
        Log.d(TAG, "No icon", e)
        null
    }

    private companion object {
        const val TAG = "OwnShortcuts"
        const val META = "android.app.shortcuts"
        const val ANDROID = "http://schemas.android.com/apk/res/android"
    }
}
