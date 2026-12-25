package dev.pelotasplus.historyline.flow

/** What the player does. Keys have the scan codes of a PC keyboard. */
sealed interface Input {
    /** [letter]: what is typed with it, by the player's layout. */
    data class KeyDown(val scan: Int, val letter: Char? = null) : Input
    data class KeyUp(val scan: Int) : Input

    /** In the 320 by 200 pixels of the picture. */
    data class Pointer(val x: Int, val y: Int) : Input
    data class Button(val isRight: Boolean, val isDown: Boolean) : Input

    /** Of all keys and buttons. */
    data object LetGo : Input
}
