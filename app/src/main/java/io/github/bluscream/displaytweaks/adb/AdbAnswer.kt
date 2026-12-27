package io.github.bluscream.displaytweaks.adb

import android.annotation.SuppressLint
import android.content.Context
import android.os.IBinder
import io.github.bluscream.displaytweaks.privilege.Backend
import kotlin.system.exitProcess

/**
 * Answers an adb prompt through Android's adb service, as the prompt itself does. Runs as root or the shell user in a
 * process of its own, started by [send], because only those may.
 */
// These calls have no public equivalent. Android's hidden API checks don't apply to a plain shell process.
@SuppressLint("PrivateApi", "BlockedPrivateApi", "SoonBlockedPrivateApi", "DiscouragedPrivateApi")
object AdbAnswer {
    private const val OK = "ok"
    private const val ALLOW_COMPUTER = "allowDebugging"
    private const val DENY_COMPUTER = "denyDebugging"
    private const val ALLOW_NETWORK = "allowWirelessDebugging"
    private const val DENY_NETWORK = "denyWirelessDebugging"

    @JvmStatic
    fun main(args: Array<String>) {
        try {
            call(args[0], args.getOrNull(1).toBoolean(), args.drop(2))
            println(OK)
        } catch (e: ReflectiveOperationException) {
            println("${e.cause ?: e}")
        } catch (e: RuntimeException) {
            println("$e")
        }
        exitProcess(0)
    }

    private fun call(name: String, always: Boolean, details: List<String>) {
        val binder = Class.forName("android.os.ServiceManager").getMethod("getService", String::class.java).invoke(null, "adb")
        val service = Class.forName("android.debug.IAdbManager\$Stub").getMethod("asInterface", IBinder::class.java).invoke(null, binder)
        val method = Class.forName("android.debug.IAdbManager").methods.first { it.name == name }
        // From Android 17 on, a network is allowed by its BSSID and its name; before, only by its BSSID.
        val all = if (method.parameterCount == 0) emptyList() else listOf<Any>(always) + details
        method.invoke(service, *all.take(method.parameterCount).toTypedArray())
    }

    /** Returns an error, or null on success. */
    fun send(context: Context, backend: Backend, prompt: AdbPrompt, network: AccessPoint?, always: Boolean): String? {
        val answer = when (prompt) {
            is AdbPrompt.Computer -> if (network == null) listOf(DENY_COMPUTER) else {
                val log = backend.exec(listOf("logcat", "-d", "-v", "raw", "-s", "AdbDebuggingManager:D")).output
                val key = findKey(log, prompt.fingerprint) ?: return "The key isn't in Android's log."
                listOf(ALLOW_COMPUTER, "$always", key)
            }
            is AdbPrompt.Network ->
                if (network == null) listOf(DENY_NETWORK) else listOf(ALLOW_NETWORK, "$always", network.bssid, network.ssid)
        }
        val command = listOf(
            "env", "CLASSPATH=${context.packageCodePath}", "app_process", "/", AdbAnswer::class.java.name,
        )
        // The runtime may print warnings of its own first.
        val said = backend.exec(command + answer).output.lines().last()
        return said.takeIf { it != OK }
    }
}
