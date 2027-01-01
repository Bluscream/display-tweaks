package io.github.bluscream.displaytweaks.safety

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.core.content.edit
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

const val CONFIRM_SECONDS = 15

/** A setting that can make the screen unusable. Its state travels as text, so that it can outlive the app. */
interface Guarded {
    val id: String

    /** What is set now, or null when it can't be read. */
    fun read(): String?

    /** Puts [saved] back. Returns an error, or null. */
    fun restore(saved: String): String?

    /** The same for a shell, without single quotes, for when the app is gone. Null where its end undoes the change anyway. */
    fun command(saved: String): String? = null

    /** Called before the first change. Returns why it can't be made safe, or null. */
    fun prepare(): String? = null

    /** Right when the app starts, on the main thread: nothing may show the unconfirmed state even once. */
    fun restoreAtStart(saved: String) = Unit

    /** After a restart of the device, before it is unlocked and without a shell. Returns whether it worked. */
    fun restoreAtBoot(saved: String): Boolean = false
}

/** Undoes changes when the app can't any more. */
interface Backup {
    /** Runs [commands] unless [stop] is called in time. Replaces an earlier start. Returns an error, or null. */
    fun start(commands: List<String>): String?

    /** Returns false when it has run already. */
    fun stop(): Boolean
}

/**
 * Like changing the resolution in Windows: a risky change goes back by itself unless it is confirmed in time. What was
 * confirmed last is written down before the change, so that it also comes back after a crash or a restart. Blocks.
 */
class Safeguard(
    private val prefs: SharedPreferences,
    private val backup: Backup,
    private val kinds: List<Guarded>,
    private val secondMillis: Long = 1000,
) {
    // Undoing touches much of Android, and no surprise there may end the app.
    private val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.IO + CoroutineExceptionHandler { _, e -> Log.e("Safeguard", "Can't undo a change", e) },
    )
    private val mutableSeconds = MutableStateFlow<Int?>(null)
    private var countdown: Job? = null

    /** Counts the countdowns, because one that has just run out may still wait for the lock while the next begins. */
    private var round = 0

    /** Whether this run of the app has tried anything, so that a record isn't from an earlier one. */
    @Volatile
    private var hasTried = false

    /** Seconds left to keep what was changed, or null when nothing waits. */
    val secondsLeft = mutableSeconds.asStateFlow()

    val isPending get() = pending().isNotEmpty()

    /** Makes a [change] on trial. Another one starts the time again, but still goes back to what was confirmed last. */
    fun tryOut(id: String, change: () -> String?): String? = synchronized(this) {
        hasTried = true
        val kind = kind(id)
        val isNew = !prefs.contains(id)
        if (isNew) {
            kind.prepare()?.let { return it }
            val saved = kind.read() ?: return "The current setting can't be read."
            prefs.edit(commit = true) { putString(id, saved) }
        }
        stopCountdown()
        arm()?.let { error ->
            if (isNew) forget(id)
            resume()
            return error
        }
        val error = change()
        if (error != null) {
            putBack(kind)
        } else if (kind.read() == prefs.getString(id, null)) {
            // Moved back by hand.
            forget(id)
        }
        // Once more, because the change took a part of its time.
        val late = if (error == null) arm() else null
        if (late != null) putBack(kind)
        resume()
        error ?: late
    }

    /**
     * Makes a [change] that is safe by itself. While a trial of the same kind runs, it is only one more attempt, unless
     * it [isNeutral]: back to how every device starts.
     */
    fun direct(id: String, isNeutral: Boolean = false, change: () -> String?): String? = synchronized(this) {
        if (prefs.contains(id) && !isNeutral) return tryOut(id, change)
        val error = change()
        if (error == null && prefs.contains(id)) {
            forget(id)
            arm()
            if (!isPending) end()
        }
        error
    }

    /** Returns false when it was too late. */
    fun keep(): Boolean {
        // Before waiting for the lock, so that the time can't run out meanwhile.
        countdown?.cancel()
        synchronized(this) {
            if (!isPending) return false.also { end() }
            if (!backup.stop()) {
                revert()
                return false
            }
            prefs.edit(commit = true) { clear() }
            end()
            return true
        }
    }

    /** Puts everything back that isn't confirmed. What fails is tried again by [recover]. Returns the errors. */
    fun revert(): List<String> = synchronized(this) {
        if (!isPending) return emptyList()
        val errors = kinds.filter { prefs.contains(it.id) }.mapNotNull(::putBack)
        backup.stop()
        end()
        errors
    }

    /** Undoes what an earlier run of the app left behind, but leaves a running trial alone. */
    fun recover(): List<String> = synchronized(this) { if (countdown?.isActive == true) emptyList() else revert() }

    fun restoreAtStart() {
        if (!hasTried) pending().forEach { (kind, saved) -> kind.restoreAtStart(saved) }
    }

    fun restoreAtBoot() = synchronized(this) {
        pending().forEach { (kind, saved) -> if (kind.restoreAtBoot(saved)) forget(kind.id) }
    }

    /** For a panic, which goes back further than the last confirmed state. */
    fun forgetAll() = synchronized(this) {
        backup.stop()
        prefs.edit(commit = true) { clear() }
        end()
    }

    private fun kind(id: String) = kinds.first { it.id == id }

    private fun pending() = kinds.mapNotNull { kind -> prefs.getString(kind.id, null)?.let { kind to it } }

    private fun forget(id: String) = prefs.edit(commit = true) { remove(id) }

    private fun putBack(kind: Guarded): String? {
        val error = prefs.getString(kind.id, null)?.let(kind::restore)
        if (error == null) forget(kind.id)
        return error
    }

    private fun arm(): String? = if (isPending) backup.start(pending().mapNotNull { (kind, saved) -> kind.command(saved) }) else null.also { backup.stop() }

    private fun resume() {
        if (!isPending) {
            backup.stop()
            end()
            return
        }
        val current = ++round
        countdown = scope.launch {
            for (second in CONFIRM_SECONDS downTo 1) {
                mutableSeconds.value = second
                delay(secondMillis)
            }
            launch { timeUp(current) }
        }
    }

    private fun timeUp(ended: Int) = synchronized(this) { if (ended == round) revert().forEach { Log.w("Safeguard", it) } }

    private fun stopCountdown() {
        countdown?.cancel()
        countdown = null
    }

    private fun end() {
        stopCountdown()
        mutableSeconds.value = null
    }

    companion object {
        // Holds the application context only.
        @android.annotation.SuppressLint("StaticFieldLeak")
        @Volatile
        private var instance: Safeguard? = null

        fun of(context: Context): Safeguard = instance ?: synchronized(this) {
            instance ?: create(context.applicationContext).also { instance = it }
        }

        private fun create(context: Context): Safeguard {
            // Device-protected: after a restart it is read before the device is unlocked.
            val prefs = context.createDeviceProtectedStorageContext().getSharedPreferences("unconfirmed", Context.MODE_PRIVATE)
            return Safeguard(prefs, ShellTimer(context), guardedSettings(context))
        }

        /** Runs [action] in the background and logs what it returns. */
        fun inBackground(context: Context, action: Safeguard.() -> List<String>) {
            val safeguard = of(context)
            safeguard.scope.launch { safeguard.action().forEach { Log.w("Safeguard", it) } }
        }
    }
}
