package io.github.bluscream.devicetweaks.network

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.util.Log
import androidx.core.app.ServiceCompat
import io.github.bluscream.devicetweaks.R
import io.github.bluscream.devicetweaks.apps.InstalledApps
import io.github.bluscream.devicetweaks.apps.appTable
import io.github.bluscream.devicetweaks.automation.AutomationStore
import io.github.bluscream.devicetweaks.dialog.closeWindow
import io.github.bluscream.devicetweaks.dialog.showWindow
import io.github.bluscream.devicetweaks.mqtt.MqttService
import io.github.bluscream.devicetweaks.privilege.BackendState
import io.github.bluscream.devicetweaks.privilege.Privileges
import io.github.bluscream.devicetweaks.privilege.SuBackend
import io.github.bluscream.devicetweaks.remote.ControlDesk
import io.github.bluscream.devicetweaks.remote.DeviceEntities
import io.github.bluscream.devicetweaks.remote.describeDevice
import io.github.bluscream.devicetweaks.safety.Safeguard
import io.github.bluscream.devicetweaks.ui.MainActivity
import java.io.IOException
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.SocketException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray

enum class NetworkStatus { OFF, RUNNING, FAILED }

data class NetworkState(val status: NetworkStatus = NetworkStatus.OFF, val error: String? = null)

/** Keeps the API, the MCP endpoint and the dashboard within reach while at least one of them is on. */
class NetworkService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val starting = Mutex()
    private val appsLock = Any()

    @Volatile
    private var server: HttpServer? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        val mayStay = try {
            ServiceCompat.startForeground(this, NOTIFICATION, notification(), type)
            true
        } catch (e: IllegalStateException) {
            // When Android brings the service back by itself while the app is in the background.
            Log.w(TAG, "Android doesn't allow it now", e)
            false
        }
        if (!mayStay || !mayRun(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        scope.launch { starting.withLock { serve(NetworkStore.of(this@NetworkService).settings.value) } }
        return START_STICKY
    }

    private fun CoroutineScope.serve(settings: NetworkSettings) {
        val port = settings.port
        if (server?.let { it.port == port && it.isEncrypted == settings.tls } == true) return
        server?.stop()
        server = null
        try {
            val next = HttpServer(tls = if (settings.tls) Certificate.sockets() else null, log = ::log, answer = { siteNow().answer(it) })
            next.start(port)
            server = next
            mutableState.value = NetworkState(NetworkStatus.RUNNING)
            // The service may have ended meanwhile.
            if (!isActive) {
                next.stop()
                mutableState.value = NetworkState()
            }
        } catch (e: IOException) {
            Log.w(TAG, "Port $port can't be opened", e)
            mutableState.value = NetworkState(NetworkStatus.FAILED, e.message)
            stopSelf()
        } catch (e: Exception) {
            // Android's key store reports a failure as almost anything. Never without encryption instead: nobody would notice.
            Log.w(TAG, "No certificate", e)
            mutableState.value = NetworkState(NetworkStatus.FAILED, e.message ?: e.javaClass.simpleName)
            stopSelf()
        }
    }

    private var built: Pair<Boolean, Site>? = null

    /** Built anew when root comes or goes, such as after a restart of the device, because it decides which controls there are. */
    private fun siteNow(): Site = synchronized(starting) {
        val hasRoot = Privileges.hasRoot()
        built?.takeIf { it.first == hasRoot }?.second ?: site().also { built = hasRoot to it }
    }

    private val gate by lazy { TokenGate({ AutomationStore.of(this).settings.value.token }, SystemClock::elapsedRealtime) }

    private fun site(): Site {
        val context: Context = this
        val entities = DeviceEntities(context)
        // Hidden as in the app where the device can't ever offer them.
        val canHaveRoot = Privileges.hasRoot() || SuBackend.state() != BackendState.MISSING
        val desk = ControlDesk(
            describeDevice(context), if (canHaveRoot) entities.placed else entities.placed.filterNot { it.entity.id in ROOT_ONLY }, context::getString, entities::snapshot,
            // Nobody at the other end can answer the question on the screen, so an order starts from what was confirmed.
            prepare = { Safeguard.of(context).revert() },
            changed = {
                mutableChanged.tryEmit(Unit)
                MqttService.refresh()
            },
            log = ::log,
        )
        return Site(
            settings = { NetworkStore.of(context).settings.value },
            gate = gate,
            desk = desk,
            windows = Windows({ showWindow(context, it) }, { closeWindow(context, it) }),
            apps = ::appList,
            file = { name -> assets.open("dashboard/$name").use { it.readBytes() } },
        )
    }

    private var lastApps: Pair<Long, JSONArray>? = null

    /** Reading hundreds of apps takes seconds, so requests that come together share one answer. */
    private fun appList(): JSONArray = synchronized(appsLock) {
        val now = SystemClock.elapsedRealtime()
        lastApps?.takeIf { now - it.first < APPS_MILLIS }?.second
            ?: InstalledApps(this).run { appTable(list(), ::info) }.also { lastApps = SystemClock.elapsedRealtime() to it }
    }

    private fun log(text: String, cause: Throwable?) {
        Log.w(TAG, text, cause)
    }

    override fun onDestroy() {
        scope.cancel()
        server?.stop()
        // A failure stays visible, because it is why the service ended.
        if (state.value.status == NetworkStatus.RUNNING) mutableState.value = NetworkState()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun notification(): Notification {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, getString(R.string.network_channel), NotificationManager.IMPORTANCE_MIN))
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(getString(R.string.network_notification)).setContentIntent(open).setOngoing(true).build()
    }

    companion object {
        private const val TAG = "NetworkService"
        private const val CHANNEL = "network"
        private const val APPS_MILLIS = 5000L
        private val ROOT_ONLY = setOf("contrast", "boost")
        private const val NOTIFICATION = 4

        private val mutableState = MutableStateFlow(NetworkState())
        val state = mutableState.asStateFlow()
        private val mutableChanged = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)

        /** Someone in the network changed something, so an open app should read everything again. */
        val changed = mutableChanged.asSharedFlow()

        /** Never without a token, or everyone in the network could control the device. */
        private fun mayRun(context: Context) =
            NetworkStore.of(context).settings.value.isOn && AutomationStore.of(context).settings.value.token.isNotEmpty()

        /** Starts it, or stops it. The switches themselves are looked at with every request. */
        fun update(context: Context) {
            val service = Intent(context, NetworkService::class.java)
            if (mayRun(context)) {
                context.startForegroundService(service)
            } else {
                mutableState.value = NetworkState()
                context.stopService(service)
            }
        }

        /** Where others find this device. Without IPv6, whose addresses nobody types. */
        fun addresses(): List<String> = try {
            NetworkInterface.getNetworkInterfaces()?.toList().orEmpty().filter { it.isUp && !it.isLoopback }
                .flatMap { it.inetAddresses.toList() }.filterIsInstance<Inet4Address>().mapNotNull { it.hostAddress }
        } catch (e: SocketException) {
            Log.w(TAG, "The addresses can't be read", e)
            emptyList()
        }
    }
}
