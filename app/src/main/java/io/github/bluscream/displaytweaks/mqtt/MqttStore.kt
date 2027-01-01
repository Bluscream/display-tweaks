package io.github.bluscream.displaytweaks.mqtt

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

data class MqttSettings(
    val enabled: Boolean = false,
    val host: String = "",
    val port: Int = PLAIN_PORT,
    val tls: Boolean = false,
    val user: String = "",
    val password: String = "",
    /** Where Home Assistant looks for devices. */
    val prefix: String = "homeassistant",
    /** Names this device in topics. Random, so that it says nothing about the device. */
    val id: String = "",
) {
    /** A name or address alone: with "mqtt://" before it or a path after it, no client can be made. */
    val isComplete get() = host.isNotBlank() && host.trim().none { it.isWhitespace() || it in "/?#@" } && port in 1..65535 && prefix.isNotBlank()
    val address get() = "${if (tls) "ssl" else "tcp"}://${host.trim()}:$port"

    companion object {
        const val PLAIN_PORT = 1883
        const val TLS_PORT = 8883
    }
}

class MqttStore private constructor(context: Context) {
    private val prefs = context.getSharedPreferences("mqtt", Context.MODE_PRIVATE)
    private val mutable = MutableStateFlow(
        MqttSettings(
            enabled = prefs.getBoolean(ENABLED, false),
            host = prefs.getString(HOST, null).orEmpty(),
            port = prefs.getInt(PORT, MqttSettings.PLAIN_PORT),
            tls = prefs.getBoolean(TLS, false),
            user = prefs.getString(USER, null).orEmpty(),
            password = prefs.getString(PASSWORD, null).orEmpty(),
            prefix = prefs.getString(PREFIX, null) ?: "homeassistant",
            id = prefs.getString(ID, null) ?: "displaytweaks_${UUID.randomUUID().toString().take(8)}",
        ),
    )
    val settings = mutable.asStateFlow()

    init {
        update { this }
    }

    fun update(change: MqttSettings.() -> MqttSettings) = synchronized(this) {
        val next = settings.value.change()
        prefs.edit(commit = true) {
            putBoolean(ENABLED, next.enabled)
            putString(HOST, next.host)
            putInt(PORT, next.port)
            putBoolean(TLS, next.tls)
            putString(USER, next.user)
            putString(PASSWORD, next.password)
            putString(PREFIX, next.prefix)
            putString(ID, next.id)
        }
        mutable.value = next
    }

    companion object {
        private const val ENABLED = "enabled"
        private const val HOST = "host"
        private const val PORT = "port"
        private const val TLS = "tls"
        private const val USER = "user"
        private const val PASSWORD = "password"
        private const val PREFIX = "prefix"
        private const val ID = "id"

        @Volatile
        private var instance: MqttStore? = null

        fun of(context: Context): MqttStore = instance ?: synchronized(this) {
            instance ?: MqttStore(context.applicationContext).also { instance = it }
        }
    }
}
