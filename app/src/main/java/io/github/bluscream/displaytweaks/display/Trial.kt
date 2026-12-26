package io.github.bluscream.displaytweaks.display

/** A change that undoes itself unless it is confirmed in time. */
interface Trial {
    /** Keeps the change. Returns false when the timer has already undone it. */
    fun confirm(): Boolean

    fun revert()
}
