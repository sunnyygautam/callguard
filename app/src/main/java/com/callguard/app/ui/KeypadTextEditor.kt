package com.callguard.app.ui

/**
 * Result of a cursor-aware edit on the Keypad phone number input box.
 */
data class KeypadEditResult(
    val text: String,
    val cursorIndex: Int
)

/**
 * Pure JVM-testable helper for editing a dialer phone number from any cursor position or
 * highlighted selection range without exceeding [MAX_DIALER_LENGTH].
 */
object KeypadTextEditor {

    const val MAX_DIALER_LENGTH = 20

    private val ALLOWED_CHARS = setOf(
        '0', '1', '2', '3', '4', '5', '6', '7', '8', '9',
        '+', '*', '#', '-', ' ', '(', ')'
    )

    /**
     * Filters arbitrary pasted/edited text down to valid dialable phone characters capped at [maxLength].
     */
    fun sanitizeEditedNumber(
        rawText: String,
        maxLength: Int = MAX_DIALER_LENGTH
    ): String {
        if (rawText.isEmpty()) return ""
        val sb = StringBuilder(minOf(rawText.length, maxLength))
        for (ch in rawText) {
            if (ch in ALLOWED_CHARS) {
                if (ch == ' ' && (sb.isEmpty() || sb.last() == ' ')) continue
                sb.append(ch)
                if (sb.length >= maxLength) break
            }
        }
        return sb.toString()
    }

    /**
     * Inserts [insertion] at the current cursor/selection `[selectionStart, selectionEnd]`
     * (replacing any selected range) and returns the updated string plus new caret index.
     */
    fun insertAtSelection(
        currentText: String,
        selectionStart: Int,
        selectionEnd: Int,
        insertion: String,
        maxLength: Int = MAX_DIALER_LENGTH
    ): KeypadEditResult {
        val safeStart = minOf(selectionStart, selectionEnd).coerceIn(0, currentText.length)
        val safeEnd = maxOf(selectionStart, selectionEnd).coerceIn(0, currentText.length)
        val cleanInsert = sanitizeEditedNumber(insertion, maxLength = maxLength)
        if (cleanInsert.isEmpty()) {
            return KeypadEditResult(currentText, safeEnd)
        }

        val remainingCapacity = (maxLength - (currentText.length - (safeEnd - safeStart))).coerceAtLeast(0)
        if (remainingCapacity == 0) {
            return KeypadEditResult(currentText, safeEnd)
        }

        val clippedInsert = cleanInsert.take(remainingCapacity)
        val updated = buildString(currentText.length - (safeEnd - safeStart) + clippedInsert.length) {
            append(currentText, 0, safeStart)
            append(clippedInsert)
            append(currentText, safeEnd, currentText.length)
        }
        return KeypadEditResult(
            text = updated,
            cursorIndex = (safeStart + clippedInsert.length).coerceIn(0, updated.length)
        )
    }

    /**
     * Deletes the selected range when non-empty, or deletes the single character immediately
     * preceding the cursor when collapsed. Leaves text unchanged if the cursor is at index 0.
     */
    fun deleteAtSelection(
        currentText: String,
        selectionStart: Int,
        selectionEnd: Int
    ): KeypadEditResult {
        if (currentText.isEmpty()) return KeypadEditResult("", 0)

        val safeStart = minOf(selectionStart, selectionEnd).coerceIn(0, currentText.length)
        val safeEnd = maxOf(selectionStart, selectionEnd).coerceIn(0, currentText.length)

        if (safeStart < safeEnd) {
            val updated = currentText.removeRange(safeStart, safeEnd)
            return KeypadEditResult(text = updated, cursorIndex = safeStart)
        }

        if (safeStart == 0) {
            return KeypadEditResult(text = currentText, cursorIndex = 0)
        }

        val deleteIdx = safeStart - 1
        val updated = currentText.removeRange(deleteIdx, safeStart)
        return KeypadEditResult(text = updated, cursorIndex = deleteIdx)
    }
}
