package io.github.bluscream.displaytweaks.panic

import android.view.KeyEvent

/**
 * Recognises when every hardware key is held at once. The volume keys always count. Others, such as a camera key,
 * count once they have been pressed, because Android also lists keys that a device doesn't have. The power key
 * never reaches apps.
 */
class KeyChord(seen: Set<Int>) {
    private val held = mutableSetOf<Int>()
    var keys: Set<Int> = seen + ALWAYS
        private set

    /** Returns true while all keys are held. */
    fun onKey(keyCode: Int, down: Boolean): Boolean {
        if (keyCode in IGNORED) return false
        keys = keys + keyCode
        if (down) held += keyCode else held -= keyCode
        return held.containsAll(keys)
    }

    private companion object {
        val ALWAYS = setOf(KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN)

        /** Buttons of the navigation bar, which some devices report as keys, and headset buttons. */
        val IGNORED = setOf(
            KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_HOME, KeyEvent.KEYCODE_APP_SWITCH, KeyEvent.KEYCODE_UNKNOWN,
            KeyEvent.KEYCODE_HEADSETHOOK, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
        )
    }
}
