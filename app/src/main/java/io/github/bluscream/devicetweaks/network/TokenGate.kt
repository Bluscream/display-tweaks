package io.github.bluscream.devicetweaks.network

import io.github.bluscream.devicetweaks.automation.sameToken

private const val FREE_TRIES = 5
private const val LONGEST_WAIT_SECONDS = 60L
private const val FORGET_MILLIS = 15 * 60_000L
private const val MAX_ADDRESSES = 200
private const val SCHEME = "Bearer "

/** Lets in whoever has the [token]. An address that keeps sending wrong ones has to wait longer and longer. */
class TokenGate(private val token: () -> String, private val now: () -> Long) {
    private class Tries(val wrong: Int, val last: Long, val waitUntil: Long)

    private val tries = LinkedHashMap<String, Tries>()

    /** What to answer instead of carrying out the request, or null when it may go on. */
    fun refusal(address: String, authorization: String?): HttpResponse? = synchronized(this) {
        tries.values.removeAll { now() - it.last > FORGET_MILLIS }
        val before = tries[address]
        val wait = before?.let { it.waitUntil - now() } ?: 0
        if (wait > 0) {
            val seconds = (wait + 999) / 1000
            return error(TOO_MANY_REQUESTS, "Too many wrong tokens. Try again in $seconds s.", mapOf("Retry-After" to "$seconds"))
        }
        val given = authorization?.takeIf { it.startsWith(SCHEME, ignoreCase = true) }?.drop(SCHEME.length)?.trim()
        // Nobody guesses without one, so that only gets told what is missing.
        if (given.isNullOrEmpty()) return denied("Send the automation token from the settings of Device Tweaks as Authorization: Bearer TOKEN.")
        val expected = token()
        if (expected.isNotEmpty() && sameToken(expected, given)) {
            tries.remove(address)
            return null
        }
        val wrong = (before?.wrong ?: 0) + 1
        val pause = if (wrong < FREE_TRIES) 0 else (1L shl (wrong - FREE_TRIES).coerceAtMost(6)).coerceAtMost(LONGEST_WAIT_SECONDS)
        if (tries.size >= MAX_ADDRESSES && before == null) tries.remove(tries.keys.first())
        tries[address] = Tries(wrong, now(), now() + pause * 1000)
        return denied("The token is wrong.")
    }

    private fun denied(message: String) = error(UNAUTHORIZED, message, mapOf("WWW-Authenticate" to "Bearer"))
}
