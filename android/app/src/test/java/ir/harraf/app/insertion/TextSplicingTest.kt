package ir.harraf.app.insertion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TextSplicingTest {
    @Test
    fun `empty field gets the text as is`() =
        assertEquals(Spliced("سلام", 4), splice("", 0, 0, "سلام"))

    @Test
    fun `cursor in the middle keeps text on both sides`() =
        assertEquals(Spliced("one two three", 7), splice("one three", 3, 3, "two"))

    @Test
    fun `no double space after whitespace`() =
        assertEquals(Spliced("one two", 7), splice("one ", 4, 4, "two"))

    @Test
    fun `selection is replaced, even when reversed`() {
        assertEquals(Spliced("one X three", 5), splice("one two three", 4, 7, "X"))
        assertEquals(Spliced("one X three", 5), splice("one two three", 7, 4, "X"))
    }

    @Test
    fun `unknown or stale cursor appends at the end`() {
        assertEquals(Spliced("one two", 7), splice("one", -1, -1, "two"))
        assertEquals(Spliced("one two", 7), splice("one", 9, 9, "two"))
    }

    @Test
    fun `change is seen through either source`() {
        val before = FieldSnapshot("a", "a")
        assertEquals(true, FieldSnapshot("a b", "a").changedSince(before))
        assertEquals(true, FieldSnapshot(null, "a b").changedSince(before))
        assertEquals(false, FieldSnapshot("a", "a").changedSince(before))
    }

    @Test
    fun `unreadable field is unknown, not unchanged`() {
        assertNull(FieldSnapshot(null, null).changedSince(FieldSnapshot(null, null)))
        assertNull(FieldSnapshot("a", null).changedSince(FieldSnapshot(null, "a")))
    }
}
