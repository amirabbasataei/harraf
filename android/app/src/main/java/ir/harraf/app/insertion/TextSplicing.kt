package ir.harraf.app.insertion

data class Spliced(val text: String, val cursor: Int)

/** Adds a leading space when the text would otherwise stick to the previous word. */
fun withLeadingSpace(previous: Char?, insert: String): String =
    if (previous == null || previous.isWhitespace()) insert else " $insert"

/**
 * Puts [insert] into [existing], replacing the selection.
 * A field that does not report its cursor gives -1; the text then goes at the end.
 */
fun splice(existing: String, selectionStart: Int, selectionEnd: Int, insert: String): Spliced {
    val known = selectionStart in 0..existing.length && selectionEnd in 0..existing.length
    val start = if (known) minOf(selectionStart, selectionEnd) else existing.length
    val end = if (known) maxOf(selectionStart, selectionEnd) else existing.length
    val spaced = withLeadingSpace(existing.getOrNull(start - 1), insert)
    return Spliced(existing.substring(0, start) + spaced + existing.substring(end), start + spaced.length)
}

/** The field as seen through the two sources we can read. Null means that source is unavailable. */
data class FieldSnapshot(val beforeCursor: String?, val nodeText: String?) {
    /**
     * True or false when at least one source can be compared, null when neither can.
     * Null must not be treated as failure: trying another method could insert the text twice.
     */
    fun changedSince(earlier: FieldSnapshot): Boolean? {
        val comparisons = listOfNotNull(
            compare(earlier.beforeCursor, beforeCursor),
            compare(earlier.nodeText, nodeText),
        )
        return if (comparisons.isEmpty()) null else comparisons.any { it }
    }

    private fun compare(old: String?, new: String?): Boolean? =
        if (old == null || new == null) null else old != new
}
