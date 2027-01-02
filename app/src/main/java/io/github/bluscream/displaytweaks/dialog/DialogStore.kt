package io.github.bluscream.displaytweaks.dialog

import android.content.Context
import androidx.core.content.edit
import io.github.bluscream.displaytweaks.automation.sameToken
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.SecureRandom

private const val KEY_BYTES = 16

/** Apart from automation: whoever may show a window can't change anything else with the same [key]. */
data class DialogSettings(val enabled: Boolean = false, val key: String = "", val hosts: List<String> = emptyList()) {
    /** Why a sender with [givenKey] is turned away, or null. */
    fun refusal(givenKey: String?): String? = when {
        // One text for both, because a sender without the key has no business knowing which.
        !enabled || key.isEmpty() || !sameToken(key, givenKey.orEmpty()) ->
            "Windows are switched off in Display Tweaks, or the key is missing or wrong."
        else -> null
    }
}

class DialogStore private constructor(context: Context) {
    private val prefs = context.getSharedPreferences("dialogs", Context.MODE_PRIVATE)
    private val mutable = MutableStateFlow(
        DialogSettings(prefs.getBoolean(ENABLED, false), prefs.getString(KEY, null).orEmpty(), parseHosts(prefs.getString(HOSTS, null).orEmpty())),
    )
    val settings = mutable.asStateFlow()

    init {
        if (settings.value.key.isEmpty()) newKey()
    }

    fun update(change: DialogSettings.() -> DialogSettings) = synchronized(this) {
        val next = settings.value.change()
        prefs.edit(commit = true) {
            putBoolean(ENABLED, next.enabled)
            putString(KEY, next.key)
            putString(HOSTS, next.hosts.joinToString(","))
        }
        mutable.value = next
    }

    fun newKey() {
        val bytes = ByteArray(KEY_BYTES).also(SecureRandom()::nextBytes)
        update { copy(key = bytes.joinToString("") { "%02x".format(it) }) }
    }

    companion object {
        private const val ENABLED = "enabled"
        private const val KEY = "key"
        private const val HOSTS = "hosts"

        @Volatile
        private var instance: DialogStore? = null

        fun of(context: Context): DialogStore = instance ?: synchronized(this) {
            instance ?: DialogStore(context.applicationContext).also { instance = it }
        }
    }
}
