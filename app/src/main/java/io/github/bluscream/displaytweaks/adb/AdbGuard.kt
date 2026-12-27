package io.github.bluscream.displaytweaks.adb

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

data class AdbGuardSettings(
    val enabled: Boolean = false,
    /**
     * The access points of every trusted network, by network name. A saved network that was out of range has none yet:
     * the first one that asks is added.
     */
    val trusted: Map<String, Set<String>> = emptyMap(),
    /** Root was allowed before. Magisk remembers that too, so asking again after a restart shows no prompt. */
    val root: Boolean = false,
    /** What happened to the last request, and when. */
    val last: String? = null,
    val lastMillis: Long = 0,
) {
    /**
     * Only a known access point of a network with a password counts. No Wi-Fi or an unknown one is never trusted.
     * [network] has to be the connected one: that it knows the saved password is what makes a first access point safe.
     */
    fun trusts(network: AccessPoint?): Boolean =
        network != null && network.secure && trusted[network.ssid]?.let { it.isEmpty() || network.bssid in it } == true

    /** Trusts every access point of [ssid] in [nearby], and keeps the ones that were trusted before. */
    fun trust(ssid: String, nearby: List<AccessPoint>): AdbGuardSettings {
        val found = nearby.filter { it.ssid == ssid && it.secure }.map { it.bssid }
        return copy(trusted = trusted + (ssid to trusted[ssid].orEmpty() + found))
    }
}

class AdbGuardStore private constructor(context: Context) {
    private val prefs = context.getSharedPreferences("adb_guard", Context.MODE_PRIVATE)
    private val mutable = MutableStateFlow(
        AdbGuardSettings(
            enabled = prefs.getBoolean(ENABLED, false),
            // Stored as "bssid ssid", because a name can contain anything and a BSSID has no spaces.
            trusted = prefs.getStringSet(TRUSTED, null).orEmpty()
                .groupBy({ it.substringAfter(' ') }, { it.substringBefore(' ') }).mapValues { it.value.toSet() - NONE_YET },
            root = prefs.getBoolean(ROOT, false),
            last = prefs.getString(LAST, null),
            lastMillis = prefs.getLong(LAST_MILLIS, 0),
        ),
    )
    val settings = mutable.asStateFlow()

    fun update(change: AdbGuardSettings.() -> AdbGuardSettings) = synchronized(this) {
        val next = settings.value.change()
        prefs.edit(commit = true) {
            putBoolean(ENABLED, next.enabled)
            putStringSet(TRUSTED, next.trusted.flatMap { (ssid, all) -> all.ifEmpty { setOf(NONE_YET) }.map { "$it $ssid" } }.toSet())
            putBoolean(ROOT, next.root)
            putString(LAST, next.last)
            putLong(LAST_MILLIS, next.lastMillis)
        }
        mutable.value = next
    }

    companion object {
        private const val ENABLED = "enabled"
        private const val TRUSTED = "trusted"
        private const val NONE_YET = "?"
        private const val ROOT = "root"
        private const val LAST = "last"
        private const val LAST_MILLIS = "last_millis"

        @Volatile
        private var instance: AdbGuardStore? = null

        fun of(context: Context): AdbGuardStore = instance ?: synchronized(this) {
            instance ?: AdbGuardStore(context.applicationContext).also { instance = it }
        }
    }
}
