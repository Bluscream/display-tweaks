package io.github.bluscream.displaytweaks.apps

import android.net.Uri

/**
 * Something inside of an app that a shortcut or the accessibility button can open. Travels as text, in the ids of
 * shortcuts and in the settings.
 */
sealed interface AppTarget {
    val text: String

    /** What the app opens by itself. */
    data object Main : AppTarget {
        override val text = ""
    }

    /** One of the shortcuts that the app offers to home screens. */
    data class Shortcut(val id: String) : AppTarget {
        override val text get() = "s:$id"
    }

    /** A page that the app lets others open. */
    data class Page(val name: String) : AppTarget {
        override val text get() = "a:$name"
    }

    /** What the app's own wizard for shortcuts put together, with [uri] as Android writes down intents. */
    data class Made(val label: String, val uri: String) : AppTarget {
        override val text get() = "i:${Uri.encode(label)}|$uri"
    }

    companion object {
        fun of(text: String): AppTarget = when {
            text.startsWith("s:") -> Shortcut(text.drop(2))
            text.startsWith("a:") -> Page(text.drop(2))
            text.startsWith("i:") && '|' in text -> Made(Uri.decode(text.drop(2).substringBefore('|')), text.substringAfter('|'))
            else -> Main
        }
    }
}

/** An [app] together with what to open in it, as "package/target". Package names never contain a slash. */
data class AppLink(val app: String, val target: AppTarget = AppTarget.Main) {
    override fun toString() = if (target == AppTarget.Main) app else "$app/${target.text}"

    companion object {
        fun of(text: String) = AppLink(text.substringBefore('/'), AppTarget.of(text.substringAfter('/', "")))
    }
}
