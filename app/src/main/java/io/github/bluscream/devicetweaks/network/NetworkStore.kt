package io.github.bluscream.devicetweaks.network

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** What others in the network may use. Each switch opens its own paths only. All of them need the automation token. */
data class NetworkSettings(
    val api: Boolean = false,
    val mcp: Boolean = false,
    val dashboard: Boolean = false,
    val port: Int = DEFAULT_PORT,
    /** Off only for programs that refuse a certificate that nobody else has signed. */
    val tls: Boolean = true,
) {
    val scheme get() = if (tls) "https" else "http"
    val isOn get() = (api || mcp || dashboard) && port in PORTS

    companion object {
        const val DEFAULT_PORT = 10_001

        /** Android doesn't let apps open the ones below. */
        val PORTS = 1024..65_535
    }
}

class NetworkStore private constructor(context: Context) {
    private val prefs = context.getSharedPreferences("network", Context.MODE_PRIVATE)
    private val mutable = MutableStateFlow(
        NetworkSettings(
            api = prefs.getBoolean(API, false),
            mcp = prefs.getBoolean(MCP, false),
            dashboard = prefs.getBoolean(DASHBOARD, false),
            port = prefs.getInt(PORT, NetworkSettings.DEFAULT_PORT),
            tls = prefs.getBoolean(TLS, true),
        ),
    )
    val settings = mutable.asStateFlow()

    fun update(change: NetworkSettings.() -> NetworkSettings) = synchronized(this) {
        val next = settings.value.change()
        prefs.edit(commit = true) {
            putBoolean(API, next.api)
            putBoolean(MCP, next.mcp)
            putBoolean(DASHBOARD, next.dashboard)
            putInt(PORT, next.port)
            putBoolean(TLS, next.tls)
        }
        mutable.value = next
    }

    companion object {
        private const val API = "api"
        private const val MCP = "mcp"
        private const val DASHBOARD = "dashboard"
        private const val PORT = "port"
        private const val TLS = "tls"

        @Volatile
        private var instance: NetworkStore? = null

        fun of(context: Context): NetworkStore = instance ?: synchronized(this) {
            instance ?: NetworkStore(context.applicationContext).also { instance = it }
        }
    }
}
