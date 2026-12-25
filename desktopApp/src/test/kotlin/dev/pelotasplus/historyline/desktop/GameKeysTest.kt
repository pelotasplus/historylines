package dev.pelotasplus.historyline.desktop

import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import dev.pelotasplus.historyline.flow.Input
import dev.pelotasplus.historyline.ui.inputOf
import dev.pelotasplus.historyline.ui.isKeptFromBrowser
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Here and not in :sharedUI, because only the desktop can make key events in a test. */
@OptIn(InternalComposeUiApi::class)
class GameKeysTest {
    private fun down(key: Key, sign: Char = '\u0000', ctrl: Boolean = false, meta: Boolean = false) =
        KeyEvent(key, KeyEventType.KeyDown, codePoint = sign.code, isCtrlPressed = ctrl, isMetaPressed = meta)

    @Test
    fun scanCodes() {
        assertEquals(Input.KeyDown(0x39), inputOf(down(Key.Spacebar, ' ')))
        assertEquals(Input.KeyDown(0x10, 'q'), inputOf(down(Key.Q, 'q')))
        assertEquals(Input.KeyDown(0x0A, '9'), inputOf(down(Key.Nine, '9')))
        assertEquals(Input.KeyDown(0x1C, '\r'), inputOf(down(Key.Enter, '\n')))
        assertEquals(Input.KeyDown(0x1C, '\r'), inputOf(down(Key.NumPadEnter)))
        assertEquals(Input.KeyDown(0x49, '9'), inputOf(down(Key.NumPad9, '9')))
        assertEquals(Input.KeyDown(0x44), inputOf(down(Key.F10)))
        assertEquals(Input.KeyUp(0x48), inputOf(KeyEvent(Key.DirectionUp, KeyEventType.KeyUp)))
    }

    @Test
    fun functionKeysTypeNothing() = assertEquals(Input.KeyDown(0x3B), inputOf(down(Key.F1, 'p')))

    /** On a French keyboard the place of Q has an A, and the letter counts. */
    @Test
    fun theLetterIsThatOfTheLayout() = assertEquals(Input.KeyDown(0x1E, 'a'), inputOf(down(Key.A, 'a')))

    @Test
    fun keysTheGameDoesNotKnow() {
        assertNull(inputOf(down(Key.F12)))
        assertNull(inputOf(down(Key.CapsLock)))
        assertNull(inputOf(down(Key.R, 'r', meta = true)))
        assertNull(inputOf(KeyEvent(Key.Q, KeyEventType.Unknown, codePoint = 'q'.code)))
        assertEquals(Input.KeyUp(0x13), inputOf(KeyEvent(Key.R, KeyEventType.KeyUp, isMetaPressed = true)))
    }

    @Test
    fun whatTheBrowserGets() {
        val reload = down(Key.R, ctrl = true)
        assertEquals(Input.KeyDown(0x13), inputOf(reload))
        assertFalse(reload.isKeptFromBrowser())
        assertFalse(down(Key.F12).isKeptFromBrowser())
        assertFalse(down(Key.L, 'l', meta = true).isKeptFromBrowser())
        assertFalse(down(Key.CtrlLeft, ctrl = true).isKeptFromBrowser())
        for (key in listOf(Key.F1, Key.F5, Key.F9)) assertTrue(down(key).isKeptFromBrowser())
        assertFalse(down(Key.F5, ctrl = true).isKeptFromBrowser())
        assertTrue(down(Key.D, ctrl = true).isKeptFromBrowser())
        assertTrue(down(Key.DirectionUp).isKeptFromBrowser())
    }
}
