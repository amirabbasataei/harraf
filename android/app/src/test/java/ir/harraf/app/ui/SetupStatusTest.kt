package ir.harraf.app.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class SetupStatusTest {
    @Test
    fun `asks for the first missing step`() {
        assertEquals(SetupStep.MICROPHONE, SetupStatus(false, true, true).current)
        assertEquals(SetupStep.CODE, SetupStatus(true, false, true).current)
        assertEquals(SetupStep.SERVICE, SetupStatus(true, true, false).current)
        assertEquals(SetupStep.TRY, SetupStatus(true, true, true).current)
    }

    @Test
    fun `phones that need their own steps`() {
        assertEquals(Device(mayBeRestricted = true, xiaomi = true), Device.of(35, "Xiaomi"))
        assertEquals(Device(mayBeRestricted = true, xiaomi = true), Device.of(35, "XIAOMI"))
        assertEquals(Device(mayBeRestricted = false, xiaomi = false), Device.of(32, "motorola"))
    }
}
