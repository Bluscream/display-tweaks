package io.github.bluscream.devicetweaks.network

private val AUTHORITY = Regex("""(\[[0-9A-Fa-f:.]+\]|[A-Za-z0-9.\-]+)(?::\d{1,5})?""")
private val IPV4 = Regex("""\d{1,3}(\.\d{1,3}){3}""")
private val ORIGIN = Regex("https?://(.+)", RegexOption.IGNORE_CASE)

/** Endings that nobody can register for a website: for home networks, and Tailscale's own. */
private val PRIVATE_ENDINGS = listOf(".local", ".lan", ".internal", ".home.arpa", ".ts.net")

/**
 * Whether the Host header names this device the way its owner would: by address, or by a name that only exists in private
 * networks. A website that points its own name to this device ("DNS rebinding") is recognised by that name.
 */
fun isPrivateHost(host: String?): Boolean {
    val name = AUTHORITY.matchEntire(host.orEmpty())?.groupValues?.get(1)?.lowercase() ?: return false
    return name.startsWith('[') || IPV4.matches(name) || '.' !in name || PRIVATE_ENDINGS.any(name::endsWith)
}

/** Browsers add the Origin header by themselves. Only the dashboard may come along, and other programs send none. */
fun isSameOrigin(origin: String?, host: String?): Boolean =
    origin == null || ORIGIN.matchEntire(origin)?.groupValues?.get(1).equals(host, ignoreCase = true)
