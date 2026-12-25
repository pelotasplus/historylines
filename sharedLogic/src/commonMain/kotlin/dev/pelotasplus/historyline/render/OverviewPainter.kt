package dev.pelotasplus.historyline.render

import dev.pelotasplus.historyline.data.Picture
import dev.pelotasplus.historyline.flow.View
import dev.pelotasplus.historyline.rules.BattleState
import dev.pelotasplus.historyline.rules.TypeFlag
import dev.pelotasplus.historyline.rules.has
import dev.pelotasplus.historyline.rules.sameSide

/** The whole map but its last column and row, with 4 or 2 pixels a hex. */
internal class OverviewPainter(private val battle: BattlePainter, private val state: BattleState) {
    private val art = battle.art
    private val pen = battle.pen
    private val page = pen.page
    private val hexes = state.hexes

    /** A hex has 1 shl [scale] pixels. */
    val scale = if (hexes.width > WIDE || hexes.height > HIGH) 1 else 2
    private val pieces = art.overviewPieces(scale)

    fun x(side: Int) = 160 * side + 0x50 - ((hexes.width shl scale - 1) + 2)
    val y = 0x64 - ((hexes.height shl scale - 1) + 2)

    fun screen(view: View) {
        val side = view.side
        battle.panel(side, BattlePainter.Panel.INFORMATION)
        pen.fill(0xF6, view.left + 0x0A, 0x0F, view.left + 0x8C, 0xA5)
        val left = x(side) - 1
        val top = y - 1
        val right = left + (hexes.width - 1 shl scale)
        val bottom = top + (hexes.height - 1 shl scale) - 1
        fun frame(out: Int, light: Int, dark: Int) = pen.box(left - out, top - out, right + out, bottom + out, light, dark, art.overviewGround)
        frame(3, 0xF4, 0xF8)
        frame(2, 0xF7, 0xF7)
        frame(1, 0xF7, 0xF7)
        frame(0, 0xF8, 0xF4)
        Ground(side, left, top - 1).draw()
        pen.fill(0xF8, left, top, left, bottom)
        for (unit in state.units) {
            if (unit.isDead || unit.isHeld || unit.isNeutral || unit.flags2 has TypeFlag.HIDDEN) continue
            val cell = unit.cell(side)
            val dotY = y + (hexes.row(cell) shl scale) - 2 + 2 * (cell and 1)
            val isActive = sameSide(unit.side, side) && unit.hasActed
            if (dotY < bottom - 1) dot(x(side) + (hexes.column(cell) shl scale), dotY, (if (isActive) art.activeDots else art.dots)[unit.side])
        }
    }

    private fun dot(x: Int, y: Int, colour: Int) {
        for ((dx, dy, more) in DOT) page.pixels[(y + dy) * Framebuffer.WIDTH + x + dx] = (colour + more).toByte()
    }

    private inner class Ground(private val side: Int, private val left: Int, private val top: Int) {
        private val right = left + (hexes.width - 1 shl scale)
        private val bottom = top + (hexes.height - 1 shl scale)

        fun draw() {
            for (isSign in listOf(false, true)) for (row in 0 until hexes.height - 1) for (column in 0 until hexes.width - 1) {
                val at = 4 * state.maps[side].ground(row * hexes.width + column)
                fun table(n: Int) = art.overviewTable[at + n].toInt() and 0xFF
                val x = left + (column shl scale)
                val y = top + (row shl scale) + if (column and 1 == 1) 1 shl scale - 1 else 0
                if (isSign) sign(table(1), x, y) else ground(table(0), table(2), table(3), x, y)
            }
            pen.fill(0, left, top + 2, left, bottom)
        }

        private fun ground(ground: Int, river: Int, ways: Int, x: Int, y: Int) {
            piece(ground, x, y)
            if (river != 0) for (way in 0..5) if (ways shr way and 1 == 1) piece(WAYS + way, x, y, art.overviewRivers[river])
        }

        private fun sign(sign: Int, x: Int, y: Int) {
            if (sign == 0) return
            val (dx, dy) = when (sign) { in 8..10 -> -8 to -2; 11 -> 0 to 0; else -> -4 to 0 }
            piece(art.overviewSigns[sign], x + (dx shr 2 - scale), y + (dy shr 2 - scale))
        }

        /** The original leaves out whole fours of columns on the left and so draws up to three pixels too far right. */
        private fun piece(number: Int, x: Int, y: Int, colour: Int = 0) {
            val picture: Picture = pieces[number]
            val cut = maxOf(0, left - x)
            for (row in maxOf(0, top + 2 - y) until minOf(picture.height, bottom - y)) {
                for (column in 0 until minOf(picture.width - cut, right - x - cut)) {
                    val value = picture.pixels[row * picture.width + (cut and 3.inv()) + column]
                    if (value != picture.key.toByte()) page.pixels[(y + row) * Framebuffer.WIDTH + x + cut + column] = (value + colour).toByte()
                }
            }
        }
    }

    private companion object {
        const val WIDE = 0x20
        const val HIGH = 0x28
        const val WAYS = 14
        val DOT = listOf(Triple(0, 0, 0), Triple(1, 0, 1), Triple(1, 1, 2), Triple(0, 1, 1))
    }
}
