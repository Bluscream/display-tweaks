package io.github.bluscream.displaytweaks.adb

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.util.Log
import io.github.bluscream.displaytweaks.privilege.Privileges
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/** One access point. [secure] means that it has a password or login, so a copy of it can't just let the device in. */
data class AccessPoint(val ssid: String, val bssid: String, val secure: Boolean)

private const val MAC = "[0-9a-fA-F]{2}(?::[0-9a-fA-F]{2}){5}"

/** Android's stand-in for a BSSID that the caller may not see. */
private const val HIDDEN_BSSID = "02:00:00:00:00:00"

// The network's name is chosen by whoever runs it, so it is matched greedily: only the last, real BSSID counts.
private val CONNECTED = Regex("""^WifiInfo: SSID: (.*), BSSID: ($MAC), MAC: .*?, Security type: (-?\d+),.*""")

// The three columns between BSSID and name are skipped by position: their numbers follow the language of the device.
private val SCANNED = Regex("""^\s*($MAC)\s+\S+\s+\S+\s+\S+\s+(.*?)\s*((?:\[[^\]]*])+)\s*$""")
private val SECURE_FLAGS = Regex("PSK|SAE|EAP")
private val SAVED = Regex("""^\d+\s+(.+?)\s+(\S+?)\^?\s*$""")
private val SECURE_NAMES = Regex("psk|sae|eap|enterprise")

/** Without open networks, WEP, OWE (encrypted, but open to all) and Passpoint, which is for public hotspots. */
private val SECURE_TYPES = setOf(
    WifiInfo.SECURITY_TYPE_PSK, WifiInfo.SECURITY_TYPE_EAP, WifiInfo.SECURITY_TYPE_SAE,
    WifiInfo.SECURITY_TYPE_EAP_WPA3_ENTERPRISE, WifiInfo.SECURITY_TYPE_EAP_WPA3_ENTERPRISE_192_BIT,
    WifiInfo.SECURITY_TYPE_WAPI_PSK, WifiInfo.SECURITY_TYPE_WAPI_CERT,
)

private fun accessPoint(ssid: String, bssid: String?, type: Int): AccessPoint? =
    if (bssid == null || bssid == HIDDEN_BSSID) null
    else AccessPoint(ssid.removeSurrounding("\""), bssid.lowercase(), type in SECURE_TYPES)

/** Reads the connected network from `cmd wifi status`. */
fun parseStatus(output: String): AccessPoint? = output.lineSequence().firstNotNullOfOrNull { CONNECTED.matchEntire(it.trim()) }
    ?.destructured?.let { (ssid, bssid, type) -> accessPoint(ssid, bssid, type.toInt()) }

/** Reads `cmd wifi list-scan-results`, without hidden networks. */
fun parseScan(output: String): List<AccessPoint> = output.lineSequence().mapNotNull { line ->
    SCANNED.matchEntire(line)?.destructured?.let { (bssid, ssid, flags) ->
        AccessPoint(ssid, bssid.lowercase(), SECURE_FLAGS in flags).takeIf { ssid.isNotBlank() }
    }
}.toList()

/** Reads the names of the protected networks from `cmd wifi list-networks`. It has a line for each kind of security. */
fun parseSaved(output: String): Set<String> = output.lineSequence().mapNotNull { line ->
    SAVED.matchEntire(line.trimEnd())?.destructured?.let { (ssid, security) -> ssid.takeIf { SECURE_NAMES in security } }
}.toSet()

/** The Wi-Fi around the device. Reads with Shizuku or root if possible, else with the location permission. */
class Wifi(private val context: Context) {
    fun connected(): AccessPoint? = parseStatus(Privileges.exec("cmd", "wifi", "status").output) ?: ownConnected()

    /** The names of saved networks with a password. Android only tells Shizuku and root. */
    fun saved(): Set<String> = parseSaved(Privileges.exec("cmd", "wifi", "list-networks").output)

    /** Blocks for a few seconds while Android looks for networks. */
    fun nearby(): List<AccessPoint> {
        val scan = if (Privileges.active() != null) {
            Privileges.exec("cmd", "wifi", "start-scan")
            generateSequence {
                Thread.sleep(SCAN_MILLIS)
                parseScan(Privileges.exec("cmd", "wifi", "list-scan-results").output)
            }.take(SCAN_LOOKS).firstOrNull { it.isNotEmpty() }.orEmpty()
        } else {
            ownScan()
        }
        return scan
    }

    fun mayLook(): Boolean =
        context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    private fun ownScan(): List<AccessPoint> = try {
        context.getSystemService(WifiManager::class.java).scanResults.mapNotNull {
            // The replacement needs Android 13.
            @Suppress("DEPRECATION") val ssid = it.SSID.orEmpty()
            AccessPoint(ssid, it.BSSID.orEmpty().lowercase(), SECURE_FLAGS in it.capabilities.orEmpty())
                .takeIf { ssid.isNotBlank() }
        }
    } catch (e: SecurityException) {
        Log.w(TAG, "Scan results need the location permission", e)
        emptyList()
    }

    /** Android only gives the BSSID to a callback, and only with the location permission and location switched on. */
    private fun ownConnected(): AccessPoint? {
        if (!mayLook()) return null
        val answer = CompletableFuture<AccessPoint?>()
        val callback = object : ConnectivityManager.NetworkCallback(FLAG_INCLUDE_LOCATION_INFO) {
            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                val info = capabilities.transportInfo as? WifiInfo ?: return
                answer.complete(accessPoint(info.ssid.orEmpty(), info.bssid, info.currentSecurityType))
            }
        }
        val connections = context.getSystemService(ConnectivityManager::class.java)
        val request = NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build()
        connections.registerNetworkCallback(request, callback)
        return try {
            answer.get(ANSWER_MILLIS, TimeUnit.MILLISECONDS)
        } catch (_: TimeoutException) {
            null // No Wi-Fi.
        } finally {
            connections.unregisterNetworkCallback(callback)
        }
    }

    private companion object {
        const val TAG = "Wifi"
        const val SCAN_MILLIS = 4000L
        const val SCAN_LOOKS = 3
        const val ANSWER_MILLIS = 1000L
    }
}
