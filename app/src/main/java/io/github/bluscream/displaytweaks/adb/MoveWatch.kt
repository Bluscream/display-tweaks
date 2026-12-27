package io.github.bluscream.displaytweaks.adb

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Handler
import android.os.Looper
import android.os.PowerManager

/**
 * Knows whether the Wi-Fi changed while the device was locked. A prompt waits behind the lock screen, so one from a
 * public Wi-Fi could otherwise be found, and accepted, after coming home.
 */
class MoveWatch(private val context: Context) {
    private val main = Handler(Looper.getMainLooper())
    private val connections = context.getSystemService(ConnectivityManager::class.java)
    private val forget = Runnable { moved = false }

    /** Only used on the main thread. */
    var moved = false
        private set

    private val network = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) = changed()

        override fun onLost(network: Network) = changed()
    }

    private val unlocked = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            // Prompts that waited show up now, one after the other.
            main.postDelayed(forget, WAITING_MILLIS)
        }
    }

    fun start() {
        // What happened before is unknown.
        moved = isLocked()
        val request = NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build()
        connections.registerNetworkCallback(request, network, main)
        context.registerReceiver(unlocked, IntentFilter(Intent.ACTION_USER_PRESENT))
    }

    fun stop() {
        connections.unregisterNetworkCallback(network)
        context.unregisterReceiver(unlocked)
        main.removeCallbacks(forget)
    }

    private fun changed() {
        if (!isLocked()) return
        main.removeCallbacks(forget)
        moved = true
    }

    private fun isLocked() = !context.getSystemService(PowerManager::class.java).isInteractive ||
        context.getSystemService(KeyguardManager::class.java).isKeyguardLocked

    private companion object {
        const val WAITING_MILLIS = 30_000L
    }
}
