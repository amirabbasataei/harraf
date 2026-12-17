package ir.dikte.app.overlay

import android.accessibilityservice.AccessibilityService
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import ir.dikte.app.R

/** The microphone button drawn over other apps, with a cancel button beside it. Use from the main thread. */
class FloatingButton(private val service: AccessibilityService, onTap: () -> Unit, onCancel: () -> Unit) {
    enum class Look(val color: Int, val icon: Int, val description: Int, val cancellable: Boolean) {
        IDLE(0xFFF95C03.toInt(), R.drawable.ic_mic, R.string.button_idle, false),
        RECORDING(0xFFB91C1C.toInt(), R.drawable.ic_stop, R.string.button_recording, true),
        PROCESSING(0xFF6B7280.toInt(), R.drawable.ic_mic, R.string.button_processing, true),
        // Dark grey: amber or red would look like the orange idle button or recording.
        ERROR(0xFF1F2937.toInt(), R.drawable.ic_error, R.string.button_error, false),
    }

    private val windows = service.getSystemService(WindowManager::class.java)
    private val density = service.resources.displayMetrics.density
    private val size = (52 * density).toInt()
    private val margin = (8 * density).toInt()
    private val gapAboveKeyboard = (72 * density).toInt()

    private val circle = oval()
    private val mainButton = roundButton(circle, onTap)
    private val cancelButton = roundButton(oval().apply { setColor(0xFF374151.toInt()) }, onCancel).apply {
        setImageResource(R.drawable.ic_close)
        contentDescription = service.getString(R.string.button_cancel)
    }
    private val view = LinearLayout(service).apply {
        // Keeps the main button in place at the right edge while the cancel button comes and goes.
        layoutDirection = View.LAYOUT_DIRECTION_LTR
        addView(cancelButton, LinearLayout.LayoutParams(size, size).apply { rightMargin = margin })
        addView(mainButton, LinearLayout.LayoutParams(size, size))
    }
    private val params = WindowManager.LayoutParams(
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.WRAP_CONTENT,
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
        mainButton.setImageResource(look.icon)
        mainButton.contentDescription = service.getString(look.description)
        cancelButton.visibility = if (look.cancellable) View.VISIBLE else View.GONE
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

    private fun oval() = GradientDrawable().apply { shape = GradientDrawable.OVAL }

    private fun roundButton(circle: GradientDrawable, onClick: () -> Unit) = ImageView(service).apply {
        background = circle
        scaleType = ImageView.ScaleType.CENTER
        elevation = 4 * density
        setOnClickListener { onClick() }
    }
}
