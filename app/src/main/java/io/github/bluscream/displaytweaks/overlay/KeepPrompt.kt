package io.github.bluscream.displaytweaks.overlay

import android.content.Context
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import io.github.bluscream.displaytweaks.R
import kotlin.math.roundToInt

private const val WIDTH_DP = 360
private const val PADDING_DP = 20

/** Of the visible width, on screens that are too narrow for [WIDTH_DP]. */
private const val WIDEST_SHARE = 0.9f

/** How far the middle of the visible part lies from the middle of a screen [length] long. */
fun visibleCentreOffset(length: Int, hiddenBefore: Float, hiddenAfter: Float): Int = (length * (hiddenBefore - hiddenAfter) / 2).roundToInt()

/**
 * Asks whether to keep a change, above everything else: the app's own overlays and the touch lock don't cover it, and it
 * stays on the part of the screen that a zoom shows. The rest of the screen stays usable, so the value can be changed again.
 */
class KeepPrompt(private val service: Context, private val onKeep: () -> Unit, private val onUndo: () -> Unit) {
    private val windows = service.getSystemService(WindowManager::class.java)
    private var view: View? = null
    private var text: TextView? = null
    private var seconds: Int? = null
    private var hidden = HiddenEdges()

    /** Null takes it away. */
    fun show(seconds: Int?) {
        this.seconds = seconds
        if (seconds == null) return hide()
        if (view == null) {
            view = build().also { windows.addView(it, params()) }
        }
        text?.text = service.getString(R.string.keep_text, seconds)
    }

    fun setHidden(edges: HiddenEdges) {
        if (edges == hidden) return
        hidden = edges
        view?.let { windows.updateViewLayout(it, params()) }
    }

    /** Above windows that were added meanwhile, and in the new size after the screen has changed. */
    fun rebuild() {
        if (view == null) return
        hide()
        show(seconds)
    }

    fun hide() {
        view?.let(windows::removeView)
        view = null
        text = null
    }

    private fun params(): WindowManager.LayoutParams {
        val screen = windows.maximumWindowMetrics.bounds
        val visible = screen.width() * (1 - hidden.left - hidden.right) * WIDEST_SHARE
        return WindowManager.LayoutParams(
            minOf(dp(WIDTH_DP), visible.roundToInt()), WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            // Not focusable, so that neither Back nor a key can answer.
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.CENTER
            x = visibleCentreOffset(screen.width(), hidden.left, hidden.right)
            y = visibleCentreOffset(screen.height(), hidden.top, hidden.bottom)
            title = service.getString(R.string.keep_title)
        }
    }

    private fun build(): View {
        val context = ContextThemeWrapper(service, android.R.style.Theme_DeviceDefault_DayNight)
        val colors = TypedValue()
        context.theme.resolveAttribute(android.R.attr.colorBackground, colors, true)
        val padding = dp(PADDING_DP)
        val message = TextView(context).also { text = it }
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(padding, padding, padding, padding)
            background = GradientDrawable().apply {
                cornerRadius = padding.toFloat()
                setColor(colors.data)
            }
            addView(TextView(context).apply {
                setText(R.string.keep_title)
                setTextAppearance(android.R.style.TextAppearance_DeviceDefault_Large)
            })
            addView(message)
            addView(LinearLayout(context).apply {
                gravity = Gravity.END
                addView(button(context, R.string.undo, onUndo))
                addView(button(context, R.string.keep, onKeep))
            })
        }
    }

    private fun button(context: Context, label: Int, onClick: () -> Unit) = Button(context).apply {
        setText(label)
        setOnClickListener { onClick() }
    }

    private fun dp(value: Int) = (value * service.resources.displayMetrics.density).roundToInt()
}
