package dev.pelotasplus.historyline.flow

import dev.pelotasplus.historyline.data.GameFiles
import dev.pelotasplus.historyline.render.MenuPainter

private const val PLAYER_1 = 0x07
private const val PLAYER_2 = 0x08
private const val MOVE_LIMIT = 0x0A

/** The whole program. [saved] gives a file that the game has written, such as "00.hi" or "07.dat". */
fun game(files: GameFiles, saved: (String) -> ByteArray? = { null }): Machine {
    val painter = MenuPainter(files)
    val menu = Menu(painter, saved)
    return Machine(files) {
        titles(files)
        while (true) {
            when (with(menu) { choose() }) {
                is Chosen.Battle -> notYet(painter, listOf(PLAYER_1, PLAYER_2, MOVE_LIMIT).map(menu::chosenText))
                is Chosen.Saved -> notYet(painter, listOf("[SPIELSTAND]".encodeToByteArray()))
                Chosen.ToDos -> break
            }
        }
    }
}

/** In place of the battle, until there is one. */
private suspend fun Scene.notYet(painter: MenuPainter, texts: List<ByteArray>) {
    painter.ground(page, MenuPainter.Ground.MENU)
    painter.writeInTheMiddle(page, 6, "[PULSE]".encodeToByteArray())
    for ((text, y) in texts.zip(listOf(0x37, 0x50, 0x69))) painter.writeInTheMiddle(page, y, text)
    painter.writeInTheMiddle(page, 0x82, "[NOCH NICHT SPIELBAR]".encodeToByteArray())
    isPointerShown = true
    flip()
    fadeIn()
    waitForInput(isNew = true)
    fadeOut()
    isPointerShown = false
}
