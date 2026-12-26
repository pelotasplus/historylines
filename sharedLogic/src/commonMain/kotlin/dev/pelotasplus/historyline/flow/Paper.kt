package dev.pelotasplus.historyline.flow

import dev.pelotasplus.historyline.data.ColumnLayout
import dev.pelotasplus.historyline.data.GameFiles
import dev.pelotasplus.historyline.data.Newspaper
import dev.pelotasplus.historyline.render.Palette

/** They live as long as the program: a paper begins with the blank rows that the one before still had to show. */
internal class Papers(private val files: GameFiles, private val films: Films) {
    private var rest = ColumnLayout.Rest()

    /** Newspaper [first] and the one after it. */
    suspend fun Scene.show(first: Int) {
        flip()
        waitForInput(isNew = false)
        for (number in first..first + 1) paper(number)
        flip()
    }

    /** Its text scrolls up. Space holds it, Esc ends it. */
    private suspend fun Scene.paper(number: Int) {
        val paper = Newspaper(files, number, rest)
        if (paper.film != 0) with(films) { show(Film.entries.first { it.number == paper.film }) }
        page.show(paper.page)
        flip()
        flip()
        palette = Palette(files.read("txt/zwtxt.pal"))
        fadeIn()
        play(Sound.Music(paper.music, fade = 20))
        rest = paper.column.rest(scroll(paper))
        retraces(51)
        fadeOut()
        stopMusic(20)
    }

    /** The number of rows until the end. */
    private suspend fun Scene.scroll(paper: Newspaper): Int {
        for (rows in 1..paper.column.rows) {
            ticks = 0
            controls.key = null
            page.show(paper.page)
            paper.column.draw(page.pixels, rows - WINDOW, LEFT, TOP, WINDOW)
            flip()
            untilTicks(TICKS_A_ROW)
            when (controls.key?.scan) {
                ESCAPE -> return rows
                SPACE -> waitForInput(isNew = true)
            }
        }
        return paper.column.rows + 1
    }
}

private const val WINDOW = 0xB4
private const val LEFT = 0x18
private const val TOP = 0x0A
private const val TICKS_A_ROW = 8
private const val SPACE = 0x39
