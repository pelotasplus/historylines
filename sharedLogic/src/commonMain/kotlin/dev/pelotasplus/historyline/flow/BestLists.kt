package dev.pelotasplus.historyline.flow

import dev.pelotasplus.historyline.data.Best
import dev.pelotasplus.historyline.data.Point
import dev.pelotasplus.historyline.data.bestList
import dev.pelotasplus.historyline.data.lowest
import dev.pelotasplus.historyline.data.toBytes
import dev.pelotasplus.historyline.data.with
import dev.pelotasplus.historyline.render.MenuPainter
import dev.pelotasplus.historyline.render.MenuPainter.Ground

internal const val MUSIC_OF_THE_BEST = "mnuhi.adl"
private val NAME_AT = Point(0x64, 0xAE)

/** If the score is good enough: asks for a name, writes the list and shows it. */
internal suspend fun Scene.enterTheBest(painter: MenuPainter, storage: Storage, record: Record) {
    val old = bestList(storage.read(listName(record.level)))
    val place = old.lowest()
    if (record.score <= old[place].score) return
    painter.askName(page, record.level)
    flip()
    fadeIn()
    play(Sound.Music(MUSIC_OF_THE_BEST, fade = 4))
    val name = enterText(painter, Ground.BEST, NAME_AT, painter.data.texts[4].copyOf(32), 1)
    val best = old.with(place, Best(record.score, name + old[place].letters.last()))
    write(storage, listName(record.level), best.toBytes())
    painter.best(page, record.level, best)
    flip()
    waitForInput(isNew = true)
    fadeOut()
    painter.ground(page, Ground.MENU)
    flip()
    waitForInput(isNew = false)
    stopMusic()
}
