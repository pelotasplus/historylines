package dev.pelotasplus.historyline.ui

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.utf16CodePoint
import dev.pelotasplus.historyline.flow.Input

private val WITH_CTRL_OR_ALT = setOf(Key.C, Key.D, Key.F, Key.V, Key.X)
private val NOT_OF_THE_GAME = setOf(
    Key.CtrlLeft, Key.CtrlRight, Key.AltLeft, Key.AltRight, Key.MetaLeft, Key.MetaRight, Key.ShiftLeft, Key.ShiftRight,
    Key.CapsLock, Key.Tab, Key.F5, Key.F10, Key.F11, Key.F12,
)

/** All others are left to the browser, even if the game gets them too: reload, address, zoom and so on. */
fun KeyEvent.isKeptFromBrowser(): Boolean = when {
    isMetaPressed || key in NOT_OF_THE_GAME -> false
    isCtrlPressed || isAltPressed -> key in WITH_CTRL_OR_ALT
    else -> true
}

/** The scan codes of the first PC keyboards. */
private val SCANS: Map<Key, Int> = buildMap {
    fun row(first: Int, keys: List<Key>) = keys.forEachIndexed { n, key -> put(key, first + n) }
    put(Key.Escape, 0x01)
    row(0x02, listOf(Key.One, Key.Two, Key.Three, Key.Four, Key.Five, Key.Six, Key.Seven, Key.Eight, Key.Nine, Key.Zero))
    row(0x0E, listOf(Key.Backspace, Key.Tab, Key.Q, Key.W, Key.E, Key.R, Key.T, Key.Y, Key.U, Key.I, Key.O, Key.P))
    row(0x1E, listOf(Key.A, Key.S, Key.D, Key.F, Key.G, Key.H, Key.J, Key.K, Key.L))
    row(0x2C, listOf(Key.Z, Key.X, Key.C, Key.V, Key.B, Key.N, Key.M))
    row(F1, listOf(Key.F1, Key.F2, Key.F3, Key.F4, Key.F5, Key.F6, Key.F7, Key.F8, Key.F9, Key.F10))
    for (key in listOf(Key.Enter, Key.NumPadEnter)) put(key, ENTER)
    for (key in listOf(Key.CtrlLeft, Key.CtrlRight)) put(key, 0x1D)
    for (key in listOf(Key.AltLeft, Key.AltRight)) put(key, 0x38)
    put(Key.ShiftLeft, 0x2A)
    put(Key.ShiftRight, 0x36)
    put(Key.Spacebar, 0x39)
    row(0x47, listOf(Key.NumPad7, Key.NumPad8, Key.NumPad9))
    row(0x4B, listOf(Key.NumPad4, Key.NumPad5, Key.NumPad6))
    row(0x4F, listOf(Key.NumPad1, Key.NumPad2, Key.NumPad3, Key.NumPad0))
    row(0x47, listOf(Key.MoveHome, Key.DirectionUp, Key.PageUp))
    put(Key.DirectionLeft, 0x4B)
    put(Key.DirectionRight, 0x4D)
    row(0x4F, listOf(Key.MoveEnd, Key.DirectionDown, Key.PageDown))
}
private const val ENTER = 0x1C
private const val F1 = 0x3B
private const val F10 = 0x44

/** Null for what the keyboard of the game's time does not have. */
fun inputOf(event: KeyEvent): Input? {
    val scan = SCANS[event.key] ?: return null
    return when (event.type) {
        KeyEventType.KeyUp -> Input.KeyUp(scan)
        KeyEventType.KeyDown -> if (event.isMetaPressed) null else Input.KeyDown(scan, event.letter(scan))
        else -> null
    }
}

private fun KeyEvent.letter(scan: Int): Char? {
    if (scan == ENTER) return '\r'
    // Browsers give the number of these keys as their sign, and that is a letter's.
    if (scan in F1..F10) return null
    return utf16CodePoint.toChar().takeIf { it in 'A'..'Z' || it in 'a'..'z' || it in '0'..'9' }
}
