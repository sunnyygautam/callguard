package com.callguard.app

import com.callguard.app.ui.KeypadTextEditor
import org.junit.Assert.assertEquals
import org.junit.Test

class KeypadTextEditorTest {

    @Test
    fun insertAtSelection_insertsDigitInMiddleAndAdvancesCursor() {
        val result = KeypadTextEditor.insertAtSelection(
            currentText = "9876543210",
            selectionStart = 4,
            selectionEnd = 4,
            insertion = "0"
        )
        assertEquals("98760543210", result.text)
        assertEquals(5, result.cursorIndex)
    }

    @Test
    fun insertAtSelection_insertsPlusAtStartOfNumber() {
        val result = KeypadTextEditor.insertAtSelection(
            currentText = "919876543210",
            selectionStart = 0,
            selectionEnd = 0,
            insertion = "+"
        )
        assertEquals("+919876543210", result.text)
        assertEquals(1, result.cursorIndex)
    }

    @Test
    fun insertAtSelection_replacesHighlightedRangeWithTypedDigit() {
        val result = KeypadTextEditor.insertAtSelection(
            currentText = "+919876543210",
            selectionStart = 3,
            selectionEnd = 6,
            insertion = "7"
        )
        assertEquals("+9176543210", result.text)
        assertEquals(4, result.cursorIndex)
    }

    @Test
    fun insertAtSelection_respectsMaxDialerLength() {
        val full = "12345678901234567890"
        val result = KeypadTextEditor.insertAtSelection(
            currentText = full,
            selectionStart = 5,
            selectionEnd = 5,
            insertion = "9"
        )
        assertEquals(full, result.text)
        assertEquals(5, result.cursorIndex)
    }

    @Test
    fun deleteAtSelection_deletesDigitBeforeCursorInMiddle() {
        val result = KeypadTextEditor.deleteAtSelection(
            currentText = "+919876543210",
            selectionStart = 6,
            selectionEnd = 6
        )
        assertEquals("+91986543210", result.text)
        assertEquals(5, result.cursorIndex)
    }

    @Test
    fun deleteAtSelection_deletesHighlightedRange() {
        val result = KeypadTextEditor.deleteAtSelection(
            currentText = "+919876543210",
            selectionStart = 3,
            selectionEnd = 7
        )
        assertEquals("+91543210", result.text)
        assertEquals(3, result.cursorIndex)
    }

    @Test
    fun deleteAtSelection_atIndexZeroLeavesTextUnchanged() {
        val result = KeypadTextEditor.deleteAtSelection(
            currentText = "98765",
            selectionStart = 0,
            selectionEnd = 0
        )
        assertEquals("98765", result.text)
        assertEquals(0, result.cursorIndex)
    }

    @Test
    fun sanitizeEditedNumber_stripsInvalidLettersAndCapsLength() {
        val sanitized = KeypadTextEditor.sanitizeEditedNumber("Call: +91 (987) 654-3210 ext 999")
        assertEquals("+91 (987) 654-3210 9", sanitized)
        assertEquals(KeypadTextEditor.MAX_DIALER_LENGTH, sanitized.length)
    }
}
