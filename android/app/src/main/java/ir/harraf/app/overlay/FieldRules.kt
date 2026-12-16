package ir.harraf.app.overlay

import android.text.InputType

/** What we know about the field that currently has focus. */
data class FieldInfo(val editable: Boolean, val password: Boolean) {
    val dictatable get() = editable && !password
}

fun isPasswordInputType(inputType: Int): Boolean {
    val variation = inputType and InputType.TYPE_MASK_VARIATION
    return when (inputType and InputType.TYPE_MASK_CLASS) {
        InputType.TYPE_CLASS_TEXT ->
            variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD
        InputType.TYPE_CLASS_NUMBER -> variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD
        else -> false
    }
}

/**
 * Y position of the button: [gap] above the keyboard, so it clears the app's own send button.
 * Some keyboards report a window covering the whole screen; then a typical keyboard height is assumed.
 */
fun buttonTop(keyboardTop: Int, screenHeight: Int, buttonSize: Int, gap: Int): Int {
    val top = if (keyboardTop < screenHeight / 4) screenHeight * 55 / 100 else keyboardTop
    return (top - gap - buttonSize).coerceAtLeast(0)
}
