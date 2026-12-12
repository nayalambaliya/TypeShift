package com.nayal.aikeyboard.engine

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import android.view.accessibility.AccessibilityNodeInfo
import com.nayal.aikeyboard.data.DiagnosticsLog
import kotlinx.coroutines.delay

/** Where a result should go: [start, end) of the field's text as it was when the trigger fired. */
data class ReplaceTarget(
    val node: AccessibilityNodeInfo,
    val start: Int,
    val end: Int,
    /** Text expected in [start, end) — re-checked before writing. */
    val expected: String,
)

sealed interface ReplaceOutcome {
    data class Replaced(val method: String, val newText: String, val resultStart: Int) : ReplaceOutcome
    /** The field changed while we waited; the result went to the clipboard instead. */
    data object Stale : ReplaceOutcome
    data object Failed : ReplaceOutcome
}

/**
 * Writes results into other apps' text fields.
 * 1. ACTION_SET_TEXT with the whole new value, then the cursor is put after the result (verified).
 * 2. Select the range + ACTION_PASTE, restoring the user's clipboard afterwards (verified).
 * Before writing, the field is re-read: if the user kept typing *after* the region we read we
 * still replace exactly that region; if the region itself changed we don't touch the field.
 */
class TextReplacer(private val context: Context, private val log: DiagnosticsLog) {

    suspend fun replace(target: ReplaceTarget, replacement: String): ReplaceOutcome {
        val node = target.node
        if (!node.refresh()) {
            log.warning("Field went away before replacing")
            return ReplaceOutcome.Stale
        }
        val current = node.text?.toString() ?: return ReplaceOutcome.Stale
        val start = locate(current, target) ?: run {
            log.info("Field changed while waiting — result copied instead")
            return ReplaceOutcome.Stale
        }
        val end = start + target.expected.length
        val newText = current.substring(0, start) + replacement + current.substring(end)
        val caret = start + replacement.length

        if (setText(node, newText)) {
            delay(60)
            node.refresh()
            if (node.text?.toString() == newText) {
                setSelection(node, caret, caret)
                return ReplaceOutcome.Replaced("set-text", newText, start)
            }
            log.warning("SET_TEXT reported success but the field didn't change")
        }

        // Fallback: select the region and paste.
        if (pasteOver(node, start, end, replacement)) {
            delay(140)
            node.refresh()
            val after = node.text?.toString()
            if (after != null && after.regionMatches(start, replacement, 0, replacement.length)) {
                return ReplaceOutcome.Replaced("paste", after, start)
            }
        }
        log.error("Couldn't write to this field (SET_TEXT and paste both failed)")
        return ReplaceOutcome.Failed
    }

    /** Where `expected` is now: same place, or (if text was inserted before it) its last occurrence. */
    private fun locate(current: String, target: ReplaceTarget): Int? {
        if (current.regionMatches(target.start, target.expected, 0, target.expected.length)) return target.start
        val idx = current.lastIndexOf(target.expected)
        return idx.takeIf { it >= 0 && target.expected.isNotEmpty() }
    }

    private fun setText(node: AccessibilityNodeInfo, text: String): Boolean {
        val args = Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text) }
        return node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    private fun setSelection(node: AccessibilityNodeInfo, start: Int, end: Int): Boolean {
        val args = Bundle().apply {
            putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, start)
            putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, end)
        }
        return node.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, args)
    }

    private suspend fun pasteOver(node: AccessibilityNodeInfo, start: Int, end: Int, text: String): Boolean {
        val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return false
        val saved = runCatching { clipboard.primaryClip }.getOrNull()
        clipboard.setPrimaryClip(ClipData.newPlainText("TypeShift", text))
        val ok = setSelection(node, start, end) && node.performAction(AccessibilityNodeInfo.ACTION_PASTE)
        delay(500)
        runCatching { if (saved != null) clipboard.setPrimaryClip(saved) else clipboard.clearPrimaryClip() }
        return ok
    }

    fun copyToClipboard(text: String) {
        context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("TypeShift result", text))
    }
}
