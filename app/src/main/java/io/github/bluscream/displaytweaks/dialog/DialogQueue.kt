package io.github.bluscream.displaytweaks.dialog

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** So many that nobody would read them all. More are refused, or a broken automation could block the device for hours. */
const val MAX_WAITING = 10

/** The windows still to be answered, oldest first. Only the first that may show does. They are gone when the app ends. */
class DialogQueue(private val now: () -> Long) {
    data class Entry(val request: DialogRequest, val endsAt: Long?, val waitsForUnlock: Boolean = false)

    private val mutable = MutableStateFlow<List<Entry>>(emptyList())
    val entries = mutable.asStateFlow()

    /** Takes the place of one with the same id. Returns why it isn't taken, or null. */
    fun add(request: DialogRequest): String? = synchronized(this) {
        val entry = Entry(request, request.timeoutSeconds?.let { now() + it * 1000L })
        val old = mutable.value.indexOfFirst { it.request.id == request.id }
        when {
            old >= 0 -> mutable.value = mutable.value.toMutableList().also { it[old] = entry }
            mutable.value.size >= MAX_WAITING -> return "$MAX_WAITING windows are waiting already."
            else -> mutable.value += entry
        }
        null
    }

    /** Takes exactly this [entry] out, and not one that replaced it. Returns whether it was still there. */
    fun remove(entry: Entry): Boolean = synchronized(this) {
        // By identity: the same request can come twice.
        val rest = mutable.value.filter { it !== entry }
        (rest.size < mutable.value.size).also { mutable.value = rest }
    }

    /** Makes room for the lock screen. The window comes back once the device is unlocked. */
    fun waitForUnlock(entry: Entry) = synchronized(this) {
        mutable.value = mutable.value.map { if (it === entry) it.copy(waitsForUnlock = true) else it }
    }

    /** Takes out what [isAllowed] no longer accepts. */
    fun retain(isAllowed: (DialogRequest) -> Boolean) = synchronized(this) { mutable.value = mutable.value.filter { isAllowed(it.request) } }

    fun remove(id: String): Boolean = synchronized(this) {
        val rest = mutable.value.filter { it.request.id != id }
        (rest.size < mutable.value.size).also { mutable.value = rest }
    }

    fun clear() = synchronized(this) { mutable.value = emptyList() }

    /** Takes out and returns what has run out of time. */
    fun takeExpired(): List<Entry> = synchronized(this) {
        val (over, rest) = mutable.value.partition { it.endsAt != null && it.endsAt <= now() }
        if (over.isNotEmpty()) mutable.value = rest
        over
    }

    /** Milliseconds until the next one runs out, or null. */
    fun untilNextEnd(): Long? = mutable.value.mapNotNull { it.endsAt }.minOrNull()?.let { (it - now()).coerceAtLeast(0) }

    companion object {
        /** One for the app: the receiver fills it and the service shows it. */
        val shared = DialogQueue(android.os.SystemClock::elapsedRealtime)
    }
}

/** What a window has to wait for. */
data class Surroundings(
    val screenOn: Boolean = true,
    val unlocked: Boolean = true,
    /** Locked with a PIN or the like, and not only behind a swipe. */
    val secured: Boolean = false,
    val inCall: Boolean = false,
    val touchesLocked: Boolean = false,
    /** The app's own question, whether the screen is still usable. */
    val safeguardAsks: Boolean = false,
) {
    /** Whoever finds the device may see what should light the screen, but not press anything for its owner. */
    fun mayAnswer(request: DialogRequest) = !secured || request.buttons.isEmpty()

    fun allows(request: DialogRequest): Boolean = !inCall && !touchesLocked && !safeguardAsks && (request.wake || screenOn && unlocked)
}

/** The oldest one that may show now. One that waits for the unlock doesn't hold up one that needn't. */
fun List<DialogQueue.Entry>.next(around: Surroundings): DialogQueue.Entry? =
    firstOrNull { around.allows(it.request) && (around.unlocked || !it.waitsForUnlock) }
