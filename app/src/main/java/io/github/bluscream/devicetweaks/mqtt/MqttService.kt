package io.github.bluscream.devicetweaks.mqtt

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.database.ContentObserver
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.util.Log
import androidx.core.app.ServiceCompat
import io.github.bluscream.devicetweaks.R
import io.github.bluscream.devicetweaks.apps.InstalledApps
import io.github.bluscream.devicetweaks.light.Flashlight
import io.github.bluscream.devicetweaks.night.NightMode
import io.github.bluscream.devicetweaks.overlay.EffectsStore
import io.github.bluscream.devicetweaks.privilege.Privileges
import io.github.bluscream.devicetweaks.privilege.SuBackend
import io.github.bluscream.devicetweaks.remote.DeviceEntities
import io.github.bluscream.devicetweaks.remote.Kind
import io.github.bluscream.devicetweaks.remote.describeDevice
import io.github.bluscream.devicetweaks.safety.Safeguard
import io.github.bluscream.devicetweaks.ui.MainActivity
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.eclipse.paho.client.mqttv3.IMqttDeliveryToken
import org.eclipse.paho.client.mqttv3.MqttCallback
import org.eclipse.paho.client.mqttv3.MqttClient
import org.eclipse.paho.client.mqttv3.MqttConnectOptions
import org.eclipse.paho.client.mqttv3.MqttException
import org.eclipse.paho.client.mqttv3.MqttMessage
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence
import rikka.shizuku.Shizuku

enum class MqttStatus { OFF, CONNECTING, CONNECTED, FAILED }

data class MqttState(val status: MqttStatus = MqttStatus.OFF, val error: String? = null)

/** Keeps the connection to the broker, shows Home Assistant the state of the device and carries out what it sends. */
class MqttService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val store by lazy { MqttStore.of(this) }

    /** Null in place of a command asks for the state. */
    private val inbox = Channel<Pair<String, String>?>(INBOX)

    /** One request for the state is enough, or many of them would crowd out the commands. */
    private val stateWanted = AtomicBoolean()
    private val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) = stateChanged()
    }
    private val shizukuChanged = Shizuku.OnBinderReceivedListener { rightsChanged() }
    private val shizukuGone = Shizuku.OnBinderDeadListener { rightsChanged() }

    /** Root decides which controls there are, and comes late after a restart of the device. */
    private fun rightsChanged() {
        stateChanged()
        scope.launch {
            val settings = current ?: return@launch
            if (Privileges.hasRoot() != hadRoot) begin(settings)
        }
    }

    @Volatile
    private var hadRoot = false
    private var session: Job? = null
    @Volatile
    private var current: MqttSettings? = null

    override fun onCreate() {
        super.onCreate()
        listOf(Settings.System.CONTENT_URI, Settings.Secure.CONTENT_URI, Settings.Global.CONTENT_URI).forEach {
            contentResolver.registerContentObserver(it, true, observer)
        }
        Shizuku.addBinderReceivedListener(shizukuChanged)
        Shizuku.addBinderDeadListener(shizukuGone)
        scope.launch { SuBackend.isGranted.drop(1).collect { rightsChanged() } }
        scope.launch { EffectsStore.of(this@MqttService).effects.collect { stateChanged() } }
        scope.launch { mutableRefresh.collect { stateChanged() } }
        scope.launch { Flashlight.of(this@MqttService).isOn.collect { stateChanged() } }
        scope.launch { NightMode.of(this@MqttService).state.collect { stateChanged() } }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        try {
            ServiceCompat.startForeground(this, NOTIFICATION, notification(), type)
        } catch (e: IllegalStateException) {
            // When Android brings the service back by itself while the app is in the background.
            Log.w(TAG, "Android doesn't allow it now", e)
            stopSelf()
            return START_NOT_STICKY
        }
        val settings = store.settings.value
        if (!settings.enabled || !settings.isComplete) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (settings == current && session?.isActive == true) return START_STICKY
        begin(settings)
        return START_STICKY
    }

    /** Connects with these [settings], after the connection before has said goodbye. */
    private fun begin(settings: MqttSettings) = synchronized(this) {
        // Before anything else, so that two messages about one change don't start it twice.
        hadRoot = Privileges.hasRoot()
        current = settings
        val before = session
        before?.cancel()
        session = scope.launch {
            before?.join()
            Session(settings).run()
        }
    }

    override fun onDestroy() {
        contentResolver.unregisterContentObserver(observer)
        Shizuku.removeBinderReceivedListener(shizukuChanged)
        Shizuku.removeBinderDeadListener(shizukuGone)
        scope.cancel()
        mutableState.value = MqttState()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private inner class Session(private val settings: MqttSettings) {
        private val base = "$TOPIC/${settings.id}"
        private val device = DeviceEntities(this@MqttService)
        private val entities = device.all.associateBy { it.id }
        private val published = mutableMapOf<String, String>()
        private lateinit var client: MqttClient

        suspend fun run() {
            // Before anything else, because an address that no client accepts won't get better by trying again.
            val unusable = attempt {
                client = MqttClient(settings.address, settings.id, MemoryPersistence()).apply { timeToWait = WAIT_MILLIS }
                client.setCallback(callback)
            }
            if (unusable != null) {
                mutableState.value = MqttState(MqttStatus.FAILED, unusable)
                return
            }
            try {
                var pause = FIRST_PAUSE_MILLIS
                while (true) {
                    mutableState.value = MqttState(MqttStatus.CONNECTING, state.value.error)
                    val error = attempt { connect() }
                    if (error == null) {
                        mutableState.value = MqttState(MqttStatus.CONNECTED)
                        pause = FIRST_PAUSE_MILLIS
                        val lost = serve()
                        mutableState.value = MqttState(MqttStatus.FAILED, lost)
                    } else {
                        mutableState.value = MqttState(MqttStatus.FAILED, error)
                    }
                    delay(pause)
                    pause = (pause * 2).coerceAtMost(LAST_PAUSE_MILLIS)
                }
            } finally {
                attempt { if (client.isConnected) publish("$base/status", "offline") }
                attempt { if (client.isConnected) client.disconnect(QUIESCE_MILLIS) }
                attempt { client.close(true) }
            }
        }

        private fun connect() {
            published.clear()
            client.connect(
                MqttConnectOptions().apply {
                    isCleanSession = true
                    connectionTimeout = CONNECT_SECONDS
                    keepAliveInterval = KEEP_ALIVE_SECONDS
                    if (settings.user.isNotEmpty()) {
                        userName = settings.user
                        password = settings.password.toCharArray()
                    }
                    // The broker sends this when the device vanishes.
                    setWill("$base/status", "offline".toByteArray(), QOS, true)
                },
            )
            client.subscribe(arrayOf("$base/+/set", "${settings.prefix}/status"), intArrayOf(QOS, QOS))
            announce()
        }

        private fun announce() {
            publish(discoveryTopic(settings), discovery(describeDevice(this@MqttService), base, device.all, if (hasCompanion()) KNOWN_TO_COMPANION else emptySet()))
            publish("$base/status", "online")
            published.clear()
            publishState()
        }

        /** Returns why the connection ended. */
        private suspend fun serve(): String? {
            while (true) {
                val message = withTimeoutOrNull(REFRESH_MILLIS) { inbox.receive() }
                if (message == null) {
                    // Settings often change in bursts.
                    delay(BURST_MILLIS)
                    stateWanted.set(false)
                }
                if (!client.isConnected) return getString(R.string.mqtt_lost)
                val error = attempt {
                    if (message != null) handle(message.first, message.second)
                    publishState()
                }
                if (error != null && !client.isConnected) return error
            }
        }

        private fun handle(topic: String, payload: String) {
            if (topic == "${settings.prefix}/status") {
                // Home Assistant has restarted.
                if (payload == "online") announce()
                return
            }
            val entity = entities[topic.removePrefix("$base/").removeSuffix("/set")] ?: return
            try {
                // Home Assistant can't answer the question on the screen, so its command starts from what was confirmed.
                Safeguard.of(this@MqttService).revert()
                entity.command(payload)?.let { Log.w(TAG, "${entity.id}: $it") }
            } catch (e: Exception) {
                // Whatever a command runs into, a message from the network must not end the app.
                Log.w(TAG, entity.id, e)
            }
            // The switch in Home Assistant has moved already, so it has to hear when that didn't work.
            published.remove(entity.id)
            mutableChanged.tryEmit(Unit)
        }

        private fun publishState() {
            val snapshot = device.snapshot()
            device.all.filter { it.kind != Kind.BUTTON }.forEach { entity ->
                val value = entity.state(snapshot)
                if (published[entity.id] != value) {
                    publish("$base/${entity.id}/state", value)
                    published[entity.id] = value
                }
            }
        }

        private fun publish(topic: String, payload: String) = client.publish(topic, payload.toByteArray(), QOS, true)

        private val callback = object : MqttCallback {
            override fun messageArrived(topic: String, message: MqttMessage) {
                // A command that the broker kept would run again after every reconnect.
                if (message.isRetained && topic.startsWith("$base/")) return
                // Not here: publishing from this thread would block forever.
                inbox.trySend(topic to String(message.payload))
            }

            override fun connectionLost(cause: Throwable?) {
                Log.i(TAG, "Connection lost", cause)
                stateChanged()
            }

            override fun deliveryComplete(token: IMqttDeliveryToken?) = Unit
        }
    }

    private fun stateChanged() {
        if (stateWanted.compareAndSet(false, true) && inbox.trySend(null).isFailure) stateWanted.set(false)
    }

    /** Home Assistant's own app, in either edition. */
    private fun hasCompanion() = listOf(COMPANION, "$COMPANION.minimal").any { InstalledApps(this).find(it) != null }

    private fun notification(): Notification {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, getString(R.string.mqtt_channel), NotificationManager.IMPORTANCE_MIN),
        )
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(getString(R.string.mqtt_notification)).setContentIntent(open).setOngoing(true).build()
    }

    companion object {
        private const val TAG = "MqttService"
        private const val TOPIC = "devicetweaks"
        private const val COMPANION = "io.homeassistant.companion.android"
        private const val CHANNEL = "mqtt"
        private const val NOTIFICATION = 2
        private const val INBOX = 64
        private const val QOS = 1
        private const val CONNECT_SECONDS = 15
        private const val KEEP_ALIVE_SECONDS = 120
        private const val WAIT_MILLIS = 15_000L
        private const val QUIESCE_MILLIS = 1000L
        private const val FIRST_PAUSE_MILLIS = 5000L
        private const val LAST_PAUSE_MILLIS = 5 * 60_000L

        /** Blocks and headset properties change without telling anyone. */
        private const val REFRESH_MILLIS = 5 * 60_000L
        private const val BURST_MILLIS = 1000L

        private val mutableState = MutableStateFlow(MqttState())
        val state = mutableState.asStateFlow()
        private val mutableChanged = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)

        private val mutableRefresh = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)

        /** For changes in the app that Android doesn't announce, such as blocks. */
        fun refresh() = mutableRefresh.tryEmit(Unit)

        /** Home Assistant changed something, so an open app should read everything again. */
        val changed = mutableChanged.asSharedFlow()

        private fun discoveryTopic(settings: MqttSettings) = "${settings.prefix}/device/${settings.id}/config"

        /** Starts it, or stops it. Settings that changed make it connect again. */
        fun update(context: Context) {
            val settings = MqttStore.of(context).settings.value
            val service = Intent(context, MqttService::class.java)
            if (settings.enabled && settings.isComplete) context.startForegroundService(service) else context.stopService(service)
        }

        /** Makes Home Assistant forget the device. Returns an error, or null. Blocks. */
        fun remove(settings: MqttSettings): String? = attempt {
            val client = MqttClient(settings.address, "${settings.id}_remove", MemoryPersistence()).apply { timeToWait = WAIT_MILLIS }
            client.connect(
                MqttConnectOptions().apply {
                    connectionTimeout = CONNECT_SECONDS
                    if (settings.user.isNotEmpty()) {
                        userName = settings.user
                        password = settings.password.toCharArray()
                    }
                },
            )
            client.publish(discoveryTopic(settings), ByteArray(0), QOS, true)
            client.disconnect(QUIESCE_MILLIS)
            client.close(true)
        }

        /** Returns the error, or null. */
        private fun attempt(action: () -> Unit): String? = try {
            action()
            null
        } catch (e: MqttException) {
            Log.i(TAG, "The broker can't be used", e)
            listOfNotNull(e.message, e.cause?.message).distinct().joinToString(": ")
        } catch (e: IllegalArgumentException) {
            Log.i(TAG, "The address can't be used", e)
            e.message ?: "The address can't be used."
        }
    }
}
