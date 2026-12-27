package io.github.bluscream.displaytweaks.adb

import java.security.MessageDigest
import java.util.Base64

/** A question from Android about adb. */
sealed interface AdbPrompt {
    /** A computer wants to debug, over a cable or the network. */
    data class Computer(val fingerprint: String) : AdbPrompt

    /** Wireless debugging is being switched on in the network with this [bssid]. */
    data class Network(val bssid: String) : AdbPrompt
}

/** The titles of Android's two prompts, in the language of the device. */
data class PromptTitles(val computer: String, val network: String)

private val FINGERPRINT = Regex("(?:[0-9A-F]{2}:){15}[0-9A-F]{2}")
private val BSSID = Regex("(?:[0-9a-fA-F]{2}:){5}[0-9a-fA-F]{2}")

/**
 * Recognises a prompt by its exact title, since other prompts of Android have the same buttons: the one for USB
 * accessories shows a text that the accessory chooses.
 */
fun parsePrompt(title: String, message: String, titles: PromptTitles): AdbPrompt? = when (title) {
    titles.computer -> FINGERPRINT.find(message)?.let { AdbPrompt.Computer(it.value) }
    // The network's name comes first and could look like a BSSID.
    titles.network -> BSSID.findAll(message).lastOrNull()?.let { AdbPrompt.Network(it.value.lowercase()) }
    else -> null
}

/** The fingerprint that Android shows for [key], or null if it isn't a key. */
fun fingerprint(key: String): String? = try {
    val bytes = Base64.getDecoder().decode(key.trim().substringBefore(' '))
    MessageDigest.getInstance("MD5").digest(bytes).joinToString(":") { "%02X".format(it) }
} catch (_: IllegalArgumentException) {
    null
}

private const val KEY_LINE = "Received public key: "

/** Finds the key with [fingerprint] in Android's log. The prompt itself only shows the fingerprint. */
fun findKey(log: String, fingerprint: String): String? = log.lineSequence()
    .filter { it.startsWith(KEY_LINE) }
    .map { it.removePrefix(KEY_LINE).trim() }
    .lastOrNull { fingerprint(it) == fingerprint }
