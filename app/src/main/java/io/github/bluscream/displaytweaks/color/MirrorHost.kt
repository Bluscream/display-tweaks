package io.github.bluscream.displaytweaks.color

import android.annotation.SuppressLint
import android.os.IBinder
import android.view.SurfaceControl
import kotlin.system.exitProcess

/**
 * Shows a copy of the screen with changed colours on top of the screen. Runs as the shell user in a process of its
 * own, started by [MirrorFilter]; the copy disappears with the process.
 *
 * Reads one colour matrix per line, nine numbers in column-major order, and answers each with [OK] or [ERROR] and a
 * reason. Ends when its input does, so it can't outlive the app.
 */
// These calls have no public equivalent. Android's hidden API checks don't apply to a plain shell process.
@SuppressLint("PrivateApi", "BlockedPrivateApi", "SoonBlockedPrivateApi", "DiscouragedPrivateApi")
object MirrorHost {
    const val OK = "ok"
    const val ERROR = "error"

    /** Larger than any screen, so that the rounded corners are never where they could be seen. */
    private const val CROP = 8192

    /**
     * Android draws layers with rounded corners on the GPU. Without this some display chips (Unisoc) get the layers,
     * ignore the matrix and show normal colours, while screenshots look right.
     */
    private const val CORNER_RADIUS = 0.5f

    private val transaction = SurfaceControl.Transaction::class.java
    private val surface = SurfaceControl::class.java
    private val int = Int::class.javaPrimitiveType
    private val float = Float::class.javaPrimitiveType

    // Kept here so that they are never collected, which would remove the layers.
    private var root: SurfaceControl? = null
    private var mirror: SurfaceControl? = null

    @JvmStatic
    fun main(args: Array<String>) {
        generateSequence(::readlnOrNull).forEach { line ->
            println(
                try {
                    show(line.trim().split(' ').map { it.toFloat() }.toFloatArray())
                    OK
                } catch (e: ReflectiveOperationException) {
                    "$ERROR ${e.cause ?: e}"
                } catch (e: RuntimeException) {
                    "$ERROR $e"
                },
            )
        }
        root?.let { SurfaceControl.Transaction().reparent(it, null).apply() }
        exitProcess(0)
    }

    private fun show(matrix: FloatArray) {
        require(matrix.size == MATRIX_SIZE) { "expected $MATRIX_SIZE numbers" }
        val change = SurfaceControl.Transaction()
        val layer = root ?: create(change)
        transaction.getMethod("setColorTransform", surface, FloatArray::class.java, FloatArray::class.java)
            .invoke(change, layer, matrix, FloatArray(3))
        change.apply()
        root = layer
    }

    private fun create(change: SurfaceControl.Transaction): SurfaceControl {
        val copy = surface.getDeclaredConstructor().apply { isAccessible = true }.newInstance()
        val binder = Class.forName("android.os.ServiceManager").getMethod("getService", String::class.java).invoke(null, "window")
        val windows = Class.forName("android.view.IWindowManager\$Stub").getMethod("asInterface", IBinder::class.java).invoke(null, binder)
        val copied = Class.forName("android.view.IWindowManager").getMethod("mirrorDisplay", int, surface).invoke(windows, 0, copy)
        check(copied == true) { "Android can't mirror the screen" }

        val builder = SurfaceControl.Builder().setName("Display Tweaks colours")
        SurfaceControl.Builder::class.java.getMethod("setContainerLayer").invoke(builder)
        val layer = builder.build()
        transaction.getMethod("setLayerStack", surface, int).invoke(change, layer, 0)
        transaction.getMethod("setWindowCrop", surface, int, int).invoke(change, layer, CROP, CROP)
        transaction.getMethod("setCornerRadius", surface, float).invoke(change, layer, CORNER_RADIUS)
        change.setLayer(layer, Int.MAX_VALUE).reparent(copy, layer).setVisibility(copy, true).setVisibility(layer, true)
        mirror = copy
        return layer
    }
}
