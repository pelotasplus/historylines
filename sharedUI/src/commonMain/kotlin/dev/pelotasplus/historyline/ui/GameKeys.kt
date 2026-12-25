package dev.pelotasplus.historyline.ui

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key

private val WITH_CTRL_OR_ALT = setOf(Key.C, Key.D, Key.F, Key.V, Key.X)
private val NOT_OF_THE_GAME = setOf(
    Key.CtrlLeft, Key.CtrlRight, Key.AltLeft, Key.AltRight, Key.MetaLeft, Key.MetaRight, Key.ShiftLeft, Key.ShiftRight,
    Key.CapsLock, Key.Tab, Key.F10, Key.F11, Key.F12,
)

/** All others are left to the browser: reload, address, zoom and so on. */
internal fun KeyEvent.isForGame(): Boolean = when {
    isMetaPressed || key in NOT_OF_THE_GAME -> false
    isCtrlPressed || isAltPressed -> key in WITH_CTRL_OR_ALT
    else -> true
}
