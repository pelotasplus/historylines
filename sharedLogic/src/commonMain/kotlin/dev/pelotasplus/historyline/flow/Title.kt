package dev.pelotasplus.historyline.flow

import dev.pelotasplus.historyline.data.DosProgram
import dev.pelotasplus.historyline.data.GameFiles
import dev.pelotasplus.historyline.data.Library
import dev.pelotasplus.historyline.data.Screen
import dev.pelotasplus.historyline.data.screen
import dev.pelotasplus.historyline.render.Palette

private const val FILM_STEPS = 67
private const val FILM_STEP = 6
private const val LONGEST = 500

/** The film of the company's logo, then the title: show_logo and play_logo. */
internal suspend fun Scene.titles(files: GameFiles) {
    val logo = screen(files.read("bb.iff"))
    val letters = Library(files.read("bb.dat"))
    val film = DosProgram(files.read("hl.exe"), DosProgram.HL).at(0x2A01, 0x01A1)
    present(logo)
    flip()
    brightness(Palette.AT_ONCE)
    for (n in 0 until FILM_STEPS) {
        val step = film.at(FILM_STEP * n)
        page.show(logo)
        page.draw(letters.picture(step.u16(4)), step.s16(0) + 3, step.s16(2) - 1)
        flip()
    }
    page.show(logo)
    flip()
    waitAWhile()
    fadeOut()
    flip()
    present(screen(files.read("hllogo.iff")))
    flip()
    fadeIn()
    waitAWhile()
    fadeOut()
    stopMusic()
}

private fun Scene.present(screen: Screen) {
    page.show(screen)
    palette = Palette(screen.colours)
}

private suspend fun Scene.waitAWhile() {
    controls.clear()
    ticks = 0
    while (ticks <= LONGEST && !controls.isAny) retraces(1)
}
