package io.github.bluscream.displaytweaks.automation

import android.content.Intent
import android.util.Log

/**
 * A simple value that came along, as text: Tasker sends text, adb and Home Assistant also numbers and switches. Anything
 * else counts as missing. Any app may put an object in there that only it knows, and Android fails at reading those.
 */
fun Intent.textExtra(name: String): String? = try {
    @Suppress("DEPRECATION")
    when (val value = extras?.get(name)) {
        is String, is Number, is Boolean -> value.toString()
        else -> null
    }
} catch (e: RuntimeException) {
    Log.w("Extras", "$name can't be read: ${e.javaClass.simpleName}")
    null
}

/** The texts in the bundle [name], which plugin apps send along. Null without one, or when it can't be read. */
fun Intent.textBundle(name: String): Map<String, String>? = try {
    @Suppress("DEPRECATION")
    getBundleExtra(name)?.run { keySet().mapNotNull { key -> (get(key) as? String)?.let { key to it } }.toMap() }
} catch (e: RuntimeException) {
    Log.w("Extras", "$name can't be read: ${e.javaClass.simpleName}")
    null
}
