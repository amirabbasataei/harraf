package ir.harraf.gateway

import java.nio.ByteBuffer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** The smallest file that looks like the app's recordings: audio first, header last. */
fun fakeM4a(seconds: Double): ByteArray {
    val header = ByteBuffer.allocate(100).putInt(12, 1000).putInt(16, (seconds * 1000).toInt()).array()
    return box("ftyp", "M4A ".toByteArray()) + box("mdat", ByteArray(500)) + box("moov", box("mvhd", header))
}

private fun box(type: String, content: ByteArray): ByteArray =
    ByteBuffer.allocate(8 + content.size).putInt(8 + content.size).put(type.toByteArray()).put(content).array()

class M4aTest {
    @Test
    fun `reads the length`() = assertEquals(7.4, m4aSeconds(fakeM4a(7.4)))

    @Test
    fun `reads the 64-bit header`() {
        val header = ByteBuffer.allocate(112).put(0, 1).putInt(20, 48_000).putLong(24, 96_000).array()
        assertEquals(2.0, m4aSeconds(box("moov", box("mvhd", header))))
    }

    @Test
    fun `anything else has no length`() {
        assertNull(m4aSeconds(ByteArray(0)))
        assertNull(m4aSeconds("this is not audio at all".toByteArray()))
        assertNull(m4aSeconds(fakeM4a(0.0)))
        assertNull(m4aSeconds(box("moov", box("mvhd", ByteArray(4)))))
    }

    @Test
    fun `a file cut short at any point does not crash`() {
        val whole = fakeM4a(5.0)
        whole.indices.forEach { assertNull(m4aSeconds(whole.copyOf(it))) }
    }
}
