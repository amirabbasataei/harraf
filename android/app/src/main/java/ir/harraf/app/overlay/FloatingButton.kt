package ir.harraf.app.overlay

import android.accessibilityservice.AccessibilityService
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.WindowManager
import android.widget.ImageView
import ir.harraf.app.R

/** The microphone button drawn over other apps. Use from the main thread. */
class FloatingButton(private val service: AccessibilityService, onTap: () -> Unit) {
    enum class Look(val color: Int, val icon: Int, val description: Int) {
        IDLE(0xFF0F766E.toInt(), R.drawable.ic_mic, R.string.button_idle),
        RECORDING(0xFFDC2626.toInt(), R.drawable.ic_stop, R.string.button_recording),
        PROCESSING(0xFF6B7280.toInt(), R.drawable.ic_mic, R.string.button_processing),
    }

    private val windows = service.getSystemService(WindowManager::class.java)
    private val density = service.resources.displayMetrics.density
    private val size = (52 * density).toInt()
    private val margin = (8 * density).toInt()
    private val gapAboveKeyboard = (72 * density).toInt()

    private val circle = GradientDrawable().apply { shape = GradientDrawable.OVAL }
    private val view = ImageView(service).apply {
        background = circle
        scaleType = ImageView.ScaleType.CENTER
        elevation = 4 * density
        setOnClickListener { onTap() }
    }
    private val params = WindowManager.LayoutParams(
        size,
        size,
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
        PixelFormat.TRANSLUCENT,
    ).apply {
        gravity = Gravity.TOP or Gravity.RIGHT
        x = margin
    }

    var shown = false
        private set

    init {
        setLook(Look.IDLE)
    }

    fun setLook(look: Look) {
        circle.setColor(look.color)
        view.setImageResource(look.icon)
        view.contentDescription = service.getString(look.description)
    }

    fun showAbove(keyboardTop: Int, screenHeight: Int) {
        val y = buttonTop(keyboardTop, screenHeight, size, gapAboveKeyboard)
        if (shown && params.y == y) return
        params.y = y
        if (shown) windows.updateViewLayout(view, params) else windows.addView(view, params)
        shown = true
    }

    fun hide() {
        if (!shown) return
        windows.removeView(view)
        shown = false
    }
}
