package dev.pelotasplus.historyline.render

import dev.pelotasplus.historyline.data.GameFiles
import dev.pelotasplus.historyline.data.Library
import dev.pelotasplus.historyline.data.SequenceParts
import dev.pelotasplus.historyline.data.SmallFont
import dev.pelotasplus.historyline.data.picture
import dev.pelotasplus.historyline.data.screen

/**
 * Two units in a battle, the left one first; it is the attacker, of side [attacker]. [types] count from 0,
 * [covers] are those of their grounds, [before] and [after] their men.
 */
internal class Fighters(
    val types: Pair<Int, Int>, val covers: Pair<Int, Int>, val before: Pair<Int, Int>, val after: Pair<Int, Int>,
    val attacker: Int, val isNear: Boolean, val isWinter: Boolean,
)

/** What is behind the men, and the two panels above. */
internal class FightStage(private val files: GameFiles, private val parts: SequenceParts) {
    private val grounds = Library(files.read("lib/ground.dat"))
    private val units = Library(files.read("lib/uni48.dat"))
    private val font = SmallFont(files.read("lib/newchar6.lib"), files.read("lib/newchar6.dat"))

    fun draw(page: Framebuffer, fighters: Fighters): Palette {
        val isAtSea = fighters.covers == WATER to WATER
        val screen = screen(files.read(SCREENS[if (isAtSea) 1 else 0][if (fighters.isWinter) 1 else 0]))
        page.show(screen)
        if (!isAtSea) {
            val left = parts.grounds[fighters.covers.first].left
            val right = parts.grounds[fighters.covers.second].right
            ground(page, right, right.y, fighters.isWinter)
            ground(page, left, left.y + 1, fighters.isWinter)
        }
        for (x in MIDDLES) page.drawScaled(parts.figure("INFTAFEL"), x, 0x14, 0x100)
        val pen = Pen(page, font)
        for (side in 0..1) flag(pen, side, if (side == fighters.attacker) 0x2B else 0x130)
        for ((x, type) in MIDDLES zip fighters.types.toList()) page.drawScaled(named(units, parts.looks[type + 1].picture), x, 0x10, 0x100)
        for ((group, men) in fighters.before.toList().withIndex()) {
            for (n in 0 until men) man(page, group, n, ALIVE)
            number(page, group, men)
        }
        return Palette(screen.colours)
    }

    private fun ground(page: Framebuffer, place: SequenceParts.Place, y: Int, isWinter: Boolean) {
        page.draw(named(grounds, if (isWinter) place.name.take(7) + "2" else place.name), place.x, y)
    }

    private fun named(library: Library, name: String) = picture(library.item(library.names.indexOf(name)), name)

    private fun flag(pen: Pen, side: Int, x: Int) = STRIPES[side].forEachIndexed { n, colour ->
        if (side == 1) pen.fill(colour, x + 4 * n, 5, x + 4 * n + 3, 10) else pen.fill(colour, x, 5 + 2 * n, x + 11, 6 + 2 * n)
    }

    private fun man(page: Framebuffer, group: Int, place: Int, colour: Int) {
        val x = place * 7 + group * APART + 5
        Pen(page, font).run {
            fill(colour, x, 0x22, x + 6, 0x25)
            fill(colour, x, 0x21, x, 0x21)
        }
    }

    private fun number(page: Framebuffer, group: Int, men: Int) =
        Pen(page, font).write(0x33 + group * APART, 0x21, men.toString().encodeToByteArray(), 1)

    /** The panels after a hit: first the fallen, then the number. */
    fun losses(page: Framebuffer, fallen: List<Int>, men: List<Int>) {
        for (group in 0..1) {
            for (n in 0 until fallen[group]) man(page, group, n, FALLEN)
            val x = 0x2F + group * APART
            Pen(page, font).fill(PANEL, x, 0x21, x + 7, 0x25)
            number(page, group, men[group])
        }
    }

    private companion object {
        const val WATER = 7
        const val APART = 0x105
        const val ALIVE = 0x1F
        const val FALLEN = 0x1E
        const val PANEL = 3
        val MIDDLES = listOf(0x1D, 0x122)
        val SCREENS = listOf(listOf("ahhimmel.lbm", "whhimmel.lbm"), listOf("ahmeerhi.lbm", "whmeerhi.lbm"))
        val STRIPES = listOf(listOf(0, 3, 0x11), listOf(5, 3, 0x11))
    }
}
