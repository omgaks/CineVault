package com.sole.cinevault.glasses.keyboard

import android.text.InputType
import android.view.inputmethod.InputConnection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** B13-08, against a small text field that behaves like Compose's own connection. */
class TabletKeyboardTest {
    private class Field(var text: String, var start: Int = text.length, var end: Int = start) {
        var keyEvents = 0
        val connection = java.lang.reflect.Proxy.newProxyInstance(javaClass.classLoader, arrayOf(InputConnection::class.java)) { _, method, args ->
            when (method.name) {
                "getTextBeforeCursor" -> text.substring(0, start)
                "getTextAfterCursor" -> text.substring(end)
                "getSelectedText" -> if (start == end) null else text.substring(start, end)
                "setSelection" -> { start = args[0] as Int; end = args[1] as Int; true }
                "deleteSurroundingText", "deleteSurroundingTextInCodePoints" -> {
                    val from = (start - (args[0] as Int)).coerceAtLeast(0); val to = (end + (args[1] as Int)).coerceAtMost(text.length)
                    text = text.substring(0, from) + text.substring(start, end) + text.substring(to)
                    end = from + (end - start); start = from; true
                }
                "commitText" -> {
                    text = text.substring(0, start) + args[0] + text.substring(end)
                    start += (args[0] as CharSequence).length; end = start; true
                }
                "sendKeyEvent" -> { keyEvents++; true }
                "toString" -> "field"
                else -> true
            }
        } as InputConnection
    }

    @Test fun deleteRemovesOneCharacterOrTheSelection() {
        val field = Field("heat")
        assertTrue(field.connection.deleteBackwards()); assertEquals("hea", field.text)
        field.start = 0; field.end = 2
        assertTrue(field.connection.deleteBackwards()); assertEquals("a", field.text)
        assertEquals("no key events: the glasses window would drop them", 0, field.keyEvents)
    }

    @Test fun theWholeTextIsMirroredWhereverTheCursorIs() {
        val field = Field("blade runner", 3, 6)
        assertEquals("blade runner", field.connection.wholeText())
        field.connection.replaceText("dune"); assertEquals("dune", field.text)
        field.connection.replaceText(""); assertEquals("", field.text)
    }

    @Test fun privateFieldsStayPrivate() {
        assertTrue(isPasswordField(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD))
        assertTrue(isPasswordField(InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD))
        assertFalse(isPasswordField(InputType.TYPE_CLASS_TEXT))
    }
}
