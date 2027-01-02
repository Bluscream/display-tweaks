package io.github.bluscream.devicetweaks.network

import android.net.ConnectivityManager
import android.net.LinkAddress
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.util.Log
import java.net.Inet6Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.SocketException
import java.util.concurrent.ConcurrentHashMap

/**
 * How makers name the interfaces of modems, also with what Android puts before them to translate IPv4. Android doesn't
 * tell apps about all mobile networks: those for calls and for some carriers' hotspots are only visible here.
 */
private val MODEM = Regex("(v4-)?(rmnet|ccmni|seth|sipa_eth|pdp|ppp|wwan|qmi|clat).*")

fun isModem(interfaceName: String) = MODEM.matches(interfaceName)

/**
 * Whether [address] belongs to a mobile network where the device has [own] with this [prefix]. With IPv6, a hotspot gets
 * its address out of the same range, and strangers reach that one too. Private IPv4 ranges may also be those of a Wi-Fi.
 */
fun isInMobile(address: InetAddress, own: InetAddress, prefix: Int): Boolean {
    if (address == own) return true
    if (address !is Inet6Address || own !is Inet6Address || own.isLinkLocalAddress || prefix <= 0) return false
    val mine = own.address
    return address.address.withIndex().all { (index, byte) ->
        val bits = (prefix - index * Byte.SIZE_BITS).coerceIn(0, Byte.SIZE_BITS)
        val mask = 0xFF shl (Byte.SIZE_BITS - bits) and 0xFF
        byte.toInt() and mask == mine[index].toInt() and mask
    }
}

/** The addresses this device has in mobile networks, where strangers can knock. A VPN over mobile data doesn't count. */
class MobileAddresses(private val manager: ConnectivityManager) : ConnectivityManager.NetworkCallback() {
    private val known = ConcurrentHashMap<Network, List<LinkAddress>>()

    /** Requests leave out VPNs unless they ask for them. */
    fun start() {
        // The callback only tells about the present ones a moment later, when the first visitor may have come already.
        @Suppress("DEPRECATION")
        manager.allNetworks.filter(::isMobile).forEach { network -> manager.getLinkProperties(network)?.let { onLinkPropertiesChanged(network, it) } }
        manager.registerNetworkCallback(NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_CELLULAR).build(), this)
    }

    private fun isMobile(network: Network) = manager.getNetworkCapabilities(network)
        ?.run { hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) && !hasTransport(NetworkCapabilities.TRANSPORT_VPN) } == true

    fun stop() = manager.unregisterNetworkCallback(this)

    operator fun contains(address: InetAddress) =
        known.values.any { all -> all.any { isInMobile(address, it.address, it.prefixLength) } } || interfaceOf(address)?.let(::isModem) == true

    private fun interfaceOf(address: InetAddress): String? = try {
        NetworkInterface.getByInetAddress(address)?.name
    } catch (e: SocketException) {
        Log.w("MobileAddresses", "The interface can't be read", e)
        null
    }

    override fun onLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) {
        known[network] = linkProperties.linkAddresses
    }

    override fun onLost(network: Network) {
        known.remove(network)
    }
}
