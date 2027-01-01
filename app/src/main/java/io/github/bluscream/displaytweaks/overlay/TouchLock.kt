package io.github.bluscream.displaytweaks.overlay

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import io.github.bluscream.displaytweaks.R

private const val HOLD_MILLIS = 800L
private const val BUTTON_FADE_MILLIS = 3000L
private const val FADED_ALPHA = 0.25f
private const val DEFAULT_TIMEOUT_MILLIS = 30_000

/** A window over everything, system bars and cutout included. */
fun overlayParams(flags: Int) = WindowManager.LayoutParams(
    WindowManager.LayoutParams.MATCH_PARENT,
    WindowManager.LayoutParams.MATCH_PARENT,
    WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
    flags or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
    PixelFormat.TRANSLUCENT,
).apply { layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS }

/** Keeps the screen on and swallows touches until the unlock key or the floating button is held. */
class TouchLock(
    private val service: AccessibilityService,
    private val onKeyWorked: (Int) -> Unit,
    private val onEnd: () -> Unit,
) {
    private val windows = service.getSystemService(WindowManager::class.java)
    // Not "handler": inside a View that name means the view's own, which is null until it is attached.
    private val timers = Handler(Looper.getMainLooper())
    private val unlock = Runnable(::end)
    private val unlockByKey = Runnable {
        onKeyWorked(effects.unlockKey)
        end()
    }
    private val dim = Runnable { setBrightness(WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_OFF) }
    private var cover: Cover? = null
    private var effects = Effects()

    fun start(effects: Effects) {
        if (cover != null) return
        this.effects = effects
        // Focusable on purpose: otherwise swipes still open the notification shade and Back reaches the app.
        val params = overlayParams(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        cover = Cover(effects.showsButton).also { windows.addView(it, params) }
        restartTimeout()
    }

    fun end() {
        timers.removeCallbacksAndMessages(null)
        val view = cover ?: return
        cover = null
        windows.removeView(view)
        onEnd()
    }

    /** Returns true when the key is used up here. */
    fun onKey(event: KeyEvent): Boolean {
        if (cover == null) return false
        restartTimeout()
        if (effects.unlockKey == 0 || event.keyCode != effects.unlockKey) return false
        when (event.action) {
            KeyEvent.ACTION_DOWN -> if (event.repeatCount == 0) timers.postDelayed(unlockByKey, HOLD_MILLIS)
            KeyEvent.ACTION_UP -> timers.removeCallbacks(unlockByKey)
        }
        return true
    }

    private fun restartTimeout() {
        setBrightness(WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE)
        timers.removeCallbacks(dim)
        if (effects.atTimeout == AtTimeout.KEEP) return
        val timeout =
            Settings.System.getInt(service.contentResolver, Settings.System.SCREEN_OFF_TIMEOUT, DEFAULT_TIMEOUT_MILLIS)
        timers.postDelayed(dim, timeout.toLong())
    }

    private fun setBrightness(value: Float) {
        val view = cover ?: return
        val params = view.layoutParams as WindowManager.LayoutParams
        if (params.screenBrightness == value) return
        params.screenBrightness = value
        windows.updateViewLayout(view, params)
    }

    @SuppressLint("ViewConstructor")
    private inner class Cover(withButton: Boolean) : FrameLayout(service) {
        private val button = if (withButton) lockButton() else null
        private val fade = Runnable { button?.animate()?.alpha(FADED_ALPHA) }

        init {
            isFocusableInTouchMode = true
            if (button != null) showButton()
        }

        /** Any touch brings the button and the brightness back; nothing passes to the app below. */
        override fun dispatchTouchEvent(event: MotionEvent): Boolean {
            if (event.actionMasked == MotionEvent.ACTION_DOWN) {
                restartTimeout()
                showButton()
            }
            super.dispatchTouchEvent(event)
            return true
        }

        override fun dispatchKeyEvent(event: KeyEvent) = event.keyCode == KeyEvent.KEYCODE_BACK

        private fun showButton() {
            val view = button ?: return
            view.animate().cancel()
            view.alpha = 1f
            timers.removeCallbacks(fade)
            timers.postDelayed(fade, BUTTON_FADE_MILLIS)
        }

        // Holding is the gesture itself; there is no click to report.
        @SuppressLint("ClickableViewAccessibility")
        private fun lockButton() = ImageView(context).apply {
            val density = resources.displayMetrics.density
            val padding = (16 * density).toInt()
            setImageResource(R.drawable.ic_lock)
            contentDescription = context.getString(R.string.hold_to_unlock)
            setPadding(padding, padding, padding, padding)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(context.getColor(R.color.lock_button))
            }
            val size = (64 * density).toInt()
            this@Cover.addView(this, LayoutParams(size, size, Gravity.CENTER_VERTICAL or Gravity.END).apply {
                marginEnd = padding
            })
            setOnTouchListener(HoldOrDrag())
        }
    }

    /** Holding unlocks; moving the finger drags the button instead. */
    private inner class HoldOrDrag : android.view.View.OnTouchListener {
        private var startX = 0f
        private var startY = 0f
        private var dragging = false

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouch(view: android.view.View, event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startX = event.rawX - view.translationX
                    startY = event.rawY - view.translationY
                    dragging = false
                    timers.postDelayed(unlock, HOLD_MILLIS)
                }
                MotionEvent.ACTION_MOVE -> {
                    val x = event.rawX - startX
                    val y = event.rawY - startY
                    val slop = android.view.ViewConfiguration.get(view.context).scaledTouchSlop
                    val moved = maxOf(kotlin.math.abs(x - view.translationX), kotlin.math.abs(y - view.translationY))
                    if (!dragging && moved > slop) {
                        dragging = true
                        timers.removeCallbacks(unlock)
                    }
                    if (dragging) {
                        view.translationX = x
                        view.translationY = y
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> timers.removeCallbacks(unlock)
            }
            return true
        }
    }
}
