package io.github.bluscream.displaytweaks.automation

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.SecureRandom

private const val TOKEN_BYTES = 16

class AutomationStore private constructor(context: Context) {
    private val prefs = context.getSharedPreferences("automation", Context.MODE_PRIVATE)
    private val mutable = MutableStateFlow(
        AutomationSettings(
            enabled = prefs.getBoolean(ENABLED, false),
            requireToken = prefs.getBoolean(REQUIRE_TOKEN, true),
            panicLiftsPrivacy = prefs.getBoolean(PANIC_LIFTS_PRIVACY, false),
            token = prefs.getString(TOKEN, null).orEmpty(),
        ),
    )
    val settings = mutable.asStateFlow()

    init {
        if (settings.value.token.isEmpty()) newToken()
    }

    fun update(change: AutomationSettings.() -> AutomationSettings) = synchronized(this) {
        val next = settings.value.change()
        prefs.edit(commit = true) {
            putBoolean(ENABLED, next.enabled)
            putBoolean(REQUIRE_TOKEN, next.requireToken)
            putBoolean(PANIC_LIFTS_PRIVACY, next.panicLiftsPrivacy)
            putString(TOKEN, next.token)
        }
        mutable.value = next
    }

    fun newToken() {
        val bytes = ByteArray(TOKEN_BYTES).also(SecureRandom()::nextBytes)
        update { copy(token = bytes.joinToString("") { "%02x".format(it) }) }
    }

    companion object {
        private const val ENABLED = "enabled"
        private const val REQUIRE_TOKEN = "require_token"
        private const val PANIC_LIFTS_PRIVACY = "panic_lifts_privacy"
        private const val TOKEN = "token"

        @Volatile
        private var instance: AutomationStore? = null

        fun of(context: Context): AutomationStore = instance ?: synchronized(this) {
            instance ?: AutomationStore(context.applicationContext).also { instance = it }
        }
    }
}
