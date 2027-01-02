package io.github.bluscream.devicetweaks.network

import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import java.net.InetAddress
import java.util.concurrent.ConcurrentHashMap

/** The addresses this device has in mobile networks, where strangers can knock. A VPN over mobile data doesn't count. */
class MobileAddresses(private val manager: ConnectivityManager) : ConnectivityManager.NetworkCallback() {
    private val known = ConcurrentHashMap<Network, Set<InetAddress>>()

    /** Requests leave out VPNs unless they ask for them. */
    fun start() = manager.registerNetworkCallback(NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_CELLULAR).build(), this)

    fun stop() = manager.unregisterNetworkCallback(this)

    operator fun contains(address: InetAddress) = known.values.any { address in it }

    override fun onLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) {
        known[network] = linkProperties.linkAddresses.map { it.address }.toSet()
    }

    override fun onLost(network: Network) {
        known.remove(network)
    }
}
