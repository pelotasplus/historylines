package dev.pelotasplus.historyline.render

import dev.pelotasplus.historyline.render.BattleArt.BigUnitAt
import dev.pelotasplus.historyline.render.BattlePainter.Panel
import dev.pelotasplus.historyline.rules.BattleUnit

/** The board on which two units and their losses are shown, in the half of the attacker. */
internal class BoardPainter(private val painter: BattlePainter) {
    private val art = painter.art
    private val pen = painter.pen

    private inner class Rank(val unit: BattleUnit, val left: Int, val top: Int) {
        private val men = unit.men

        fun long(more: Int) {
            for ((type, x, y) in listOf(Triple(unit.type + 1, 0x60, 0x0F), Triple(unit.type, 0x70, 0x1B))) draw(type, LONG, x, y, more)
        }

        fun man(n: Int): Boolean = (n < men && !unit.isLong).also { if (it) place(n, 0) }

        /** Those who fell turn dark, the last first. */
        fun loss(n: Int): Boolean {
            if (unit.isLong && n == 0 && unit.men == 0) long(FALLEN)
            return (!unit.isLong && n in unit.men until men).also { if (it) place(n, FALLEN) }
        }

        private fun place(n: Int, more: Int) = PLACES_OF_MEN[n].let { (x, y) -> draw(unit.type, n, x, y, more) }

        private fun draw(type: Int, direction: Int, x: Int, y: Int, more: Int) =
            art.hexes.unit(pen.page, type, direction, left + x, top + y, BattleArt.sideColour(unit.side) + more)
    }

    private lateinit var ranks: List<Rank>

    fun begin(attacker: Int, defender: Int, side: Int) {
        val left = 160 * side
        painter.panel(side, Panel.BOARD)
        for (flag in 0..1) BattlePainter.flag(pen, flag, left + 0x41, if (flag == side) 0x4E else 0x9C)
        ranks = listOf(attacker to 0, defender to LOWER).map { (n, top) -> Rank(painter.state.units[n], left, top) }
        for (rank in ranks) pen.fill(BOX, left + 0x15, 0x1B + rank.top, left + 0x15 + 0x30, 0x1B + 0x28 + rank.top)
        for ((rank, at) in ranks.zip(listOf(BigUnitAt.ATTACKER, BigUnitAt.DEFENDER))) art.bigUnit(pen, at, left, painter.state.type(rank.unit))
        for (rank in ranks) art.hexes.ground(pen.page, painter.state.maps[side].ground(rank.unit.cell(side)), left + 0x60, 0x27 + rank.top)
    }

    fun long() {
        for (rank in ranks) if (rank.unit.isLong) rank.long(0)
    }

    /** How many came. */
    fun man(n: Int): Int = ranks.count { it.man(n) }

    /** How many fell. */
    fun loss(n: Int): Int = ranks.count { it.loss(n) }

    companion object {
        const val PLACES = 6
        private const val LOWER = 0x4D
        private const val BOX = 0xFF
        private const val FALLEN = 0x90
        private const val LONG = 2
        private val PLACES_OF_MEN = listOf(0x60 to 0x0F, 0x70 to 0x1B, 0x70 to 0x33, 0x60 to 0x3F, 0x50 to 0x33, 0x50 to 0x1B)
    }
}
