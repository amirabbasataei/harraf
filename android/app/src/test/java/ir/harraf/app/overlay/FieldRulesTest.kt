package ir.harraf.app.overlay

import android.text.InputType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FieldRulesTest {
    @Test
    fun `every kind of password is recognised`() {
        val text = InputType.TYPE_CLASS_TEXT
        assertTrue(isPasswordInputType(text or InputType.TYPE_TEXT_VARIATION_PASSWORD))
        assertTrue(isPasswordInputType(text or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD))
        assertTrue(isPasswordInputType(text or InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD))
        assertTrue(isPasswordInputType(InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD))
    }

    @Test
    fun `ordinary fields are not passwords`() {
        val text = InputType.TYPE_CLASS_TEXT
        assertFalse(isPasswordInputType(0))
        assertFalse(isPasswordInputType(text))
        assertFalse(isPasswordInputType(text or InputType.TYPE_TEXT_FLAG_MULTI_LINE))
        assertFalse(isPasswordInputType(text or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS))
        assertFalse(isPasswordInputType(InputType.TYPE_CLASS_NUMBER))
        assertFalse(isPasswordInputType(InputType.TYPE_CLASS_PHONE))
    }

    @Test
    fun `button sits above the keyboard`() = assertEquals(1250, buttonTop(1500, 2400, 150, 100))

    @Test
    fun `full-screen keyboard window falls back to a typical height`() =
        assertEquals(1070, buttonTop(0, 2400, 150, 100))

    @Test
    fun `button stays on a short screen`() = assertEquals(0, buttonTop(200, 700, 150, 100))
}
