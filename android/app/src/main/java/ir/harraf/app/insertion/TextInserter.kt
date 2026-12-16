package ir.harraf.app.insertion

import android.accessibilityservice.AccessibilityService
import android.content.ClipData
import android.content.ClipboardManager
import android.os.Build
import android.os.Bundle
import android.view.accessibility.AccessibilityNodeInfo
import ir.harraf.app.DiagLog

enum class InsertMethod { INPUT_METHOD, SET_TEXT, PASTE, COPY }

enum class InsertOutcome {
    /** The field's content was seen to change. */
    VERIFIED,

    /** The call was accepted but the field cannot be read back. */
    UNVERIFIED,
    COPIED,
    FAILED,
}

/** Writes text into the focused field of any app. Blocks, so call it off the main thread. */
class TextInserter(private val service: AccessibilityService) {

    /** Tries each method in order, or only [forced] when given. The caller must rule out password fields. */
    fun insert(text: String, forced: InsertMethod?): InsertOutcome {
        val methods = if (forced != null) listOf(forced) else InsertMethod.entries
        for (method in methods) {
            val outcome = attempt(method, text)
            DiagLog.add("insert $method -> $outcome")
            if (outcome != InsertOutcome.FAILED) return outcome
        }
        return InsertOutcome.FAILED
    }

    private fun attempt(method: InsertMethod, text: String): InsertOutcome {
        if (method == InsertMethod.COPY) {
            copy(text)
            return InsertOutcome.COPIED
        }
        val node = service.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
        val before = snapshot(node)
        val accepted = when (method) {
            InsertMethod.INPUT_METHOD -> commitText(text)
            InsertMethod.SET_TEXT -> setText(node, text)
            else -> paste(node, text)
        }
        if (!accepted) return InsertOutcome.FAILED

        var changed: Boolean? = null
        repeat(VERIFY_ATTEMPTS) {
            Thread.sleep(VERIFY_INTERVAL_MS)
            changed = snapshot(node).changedSince(before)
            if (changed == true) return InsertOutcome.VERIFIED
        }
        return if (changed == null) InsertOutcome.UNVERIFIED else InsertOutcome.FAILED
    }

    private fun commitText(text: String): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return false
        val connection = service.inputMethod?.currentInputConnection ?: return false
        connection.commitText(withLeadingSpace(textBeforeCursor()?.lastOrNull(), text), 1, null)
        return true
    }

    private fun setText(node: AccessibilityNodeInfo?, text: String): Boolean {
        if (node == null || !node.isEditable) return false
        val result = splice(node.realText(), node.textSelectionStart, node.textSelectionEnd, text)
        val arguments = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, result.text)
        }
        if (!node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, arguments)) return false
        val cursor = Bundle().apply {
            putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, result.cursor)
            putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, result.cursor)
        }
        node.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, cursor)
        return true
    }

    private fun paste(node: AccessibilityNodeInfo?, text: String): Boolean {
        if (node == null) return false
        val existing = node.realText()
        copy(withLeadingSpace(existing.getOrNull(node.textSelectionStart - 1), text))
        return node.performAction(AccessibilityNodeInfo.ACTION_PASTE)
    }

    private fun copy(text: String) {
        service.getSystemService(ClipboardManager::class.java)
            .setPrimaryClip(ClipData.newPlainText(null, text))
    }

    private fun snapshot(node: AccessibilityNodeInfo?) = FieldSnapshot(
        beforeCursor = textBeforeCursor(),
        nodeText = node?.takeIf { it.refresh() }?.realText(),
    )

    private fun textBeforeCursor(): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
        return service.inputMethod?.currentInputConnection
            ?.getSurroundingText(CONTEXT_CHARS, 0, 0)?.text?.toString()
    }

    /** Empty fields often report their hint as text. */
    private fun AccessibilityNodeInfo.realText(): String {
        val content = text?.toString().orEmpty()
        return if (isShowingHintText || content == hintText?.toString()) "" else content
    }

    private companion object {
        const val VERIFY_ATTEMPTS = 10
        const val VERIFY_INTERVAL_MS = 100L
        const val CONTEXT_CHARS = 500
    }
}
