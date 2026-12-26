package dev.pelotasplus.historyline.flow

import dev.pelotasplus.historyline.data.GameFiles
import dev.pelotasplus.historyline.data.NewUnitPage
import dev.pelotasplus.historyline.data.newUnitPages
import dev.pelotasplus.historyline.render.MenuPainter
import dev.pelotasplus.historyline.render.NewUnitPainter
import dev.pelotasplus.historyline.render.Palette

/** The new weapons of both sides before a battle; each page waits for a key. */
internal suspend fun Scene.newUnits(files: GameFiles, menu: MenuPainter, level: Int) {
    val pages = newUnitPages(files, level)
    if (pages.isEmpty()) return
    val painter = NewUnitPainter(files, menu)
    for (each in pages) {
        painter.draw(page, each)
        if (each is NewUnitPage.Side) {
            palette = menu.palette
            stopMusic(5)
            play(Sound.Music(if (each.isFrench) "zwi/ofra.adl" else "zwi/oger.adl", fade = 5))
        } else palette = Palette(files.read("00.pal"))
        flip()
        fade((0..0xF8 step 8) + Palette.AT_ONCE)
        waitForInput(isNew = true)
        fade(0xF8 downTo 0 step 8)
    }
    stopMusic(5)
}
