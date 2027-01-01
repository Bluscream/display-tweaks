package io.github.bluscream.displaytweaks.display

import android.content.Context
import android.hardware.display.DisplayManager
import android.view.Display
import io.github.bluscream.displaytweaks.privilege.Privileges

/** Black borders in pixels, seen with the device held in its natural orientation. */
data class Borders(val left: Int = 0, val top: Int = 0, val right: Int = 0, val bottom: Int = 0) {
    val isNone get() = this == Borders()
}

/** Small enough that an unconfirmed change always leaves a usable screen, even after a restart. */
const val MAX_BORDER_PERCENT = 15

/**
 * The borders as an Android cutout specification: one full-length strip for each side. It contains no spaces
 * or quotes, so it can be used in a shell command as it is.
 */
fun cutoutSpec(borders: Borders, panel: ScreenSize): String = listOfNotNull(
    "@leftM0,0H${panel.width}V${borders.top}H0Z".takeIf { borders.top > 0 },
    // The top strip has no marker of its own, so the next strip has to end it.
    "@bottom@leftM0,0H${panel.width}V-${borders.bottom}H0Z".takeIf { borders.bottom > 0 },
    "@cutout@left@bind_left_cutoutM0,0H${borders.left}V${panel.height}H0Z".takeIf { borders.left > 0 },
    "@cutout@right@bind_right_cutoutM0,0H-${borders.right}V${panel.height}H0Z".takeIf { borders.right > 0 },
).joinToString("")

/** The borders in a specification written by [cutoutSpec]; anything else has none. */
fun parseBorders(spec: String): Borders {
    fun find(pattern: String) = Regex(pattern).find(spec)?.groupValues?.get(1)?.toInt() ?: 0
    return Borders(
        left = find("""@bind_left_cutoutM0,0H(\d+)V"""),
        top = find("""^@leftM0,0H\d+V(\d+)H0Z"""),
        right = find("""@bind_right_cutoutM0,0H-(\d+)V"""),
        bottom = find("""@bottom@leftM0,0H\d+V-(\d+)H0Z"""),
    )
}

private const val OVERLAY = "com.android.shell:displaytweaks"

fun bordersCommand(borders: Borders, panel: ScreenSize): String = if (borders.isNone) {
    "cmd overlay disable $OVERLAY.mask; cmd overlay disable $OVERLAY.edges"
} else {
    "cmd overlay fabricate --target android --name displaytweaks.edges " +
        "android:string/config_mainBuiltInDisplayCutout string ${cutoutSpec(borders, panel)}; " +
        // 0x12 is Android's type number for a boolean.
        "cmd overlay fabricate --target android --name displaytweaks.mask " +
        "android:bool/config_maskMainBuiltInDisplayCutout 0x12 0xffffffff; " +
        "cmd overlay enable $OVERLAY.edges; cmd overlay enable $OVERLAY.mask"
}

/**
 * Underscan: shrinks the picture and leaves black borders. Android removed `wm overscan` in version 11, but it
 * can still mask the edges of a panel to hide a notch, and touches keep matching the picture. Needs root.
 */
class UnderscanController {
    fun read(): Borders {
        val masked = lookup("bool/config_maskMainBuiltInDisplayCutout") == "true"
        return if (masked) parseBorders(lookup("string/config_mainBuiltInDisplayCutout")) else Borders()
    }

    /** Returns an error, or null on success. */
    fun set(wanted: Borders, panel: ScreenSize): String? {
        val result = shell(bordersCommand(wanted, panel))
        return if (read() == wanted) null else "Android didn't accept the borders. ${result.output.lineSequence().firstOrNull().orEmpty()}"
    }

    fun reset() {
        if (!read().isNone) shell(bordersCommand(Borders(), ScreenSize(0, 0)))
    }

    private fun lookup(resource: String) = shell("cmd overlay lookup android android:$resource").output

    private fun shell(script: String) = Privileges.execAsRoot(listOf("sh", "-c", script))
}

/** The panel's own size, whatever size is set. */
fun panelSize(context: Context): ScreenSize =
    context.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY).mode.run { ScreenSize(physicalWidth, physicalHeight) }
