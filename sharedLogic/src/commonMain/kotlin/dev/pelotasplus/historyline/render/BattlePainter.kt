package dev.pelotasplus.historyline.render

import dev.pelotasplus.historyline.data.Point
import dev.pelotasplus.historyline.flow.View
import dev.pelotasplus.historyline.flow.View.Sign
import dev.pelotasplus.historyline.rules.BattleState
import dev.pelotasplus.historyline.rules.BattleUnit
import dev.pelotasplus.historyline.rules.Flag
import dev.pelotasplus.historyline.rules.TypeFlag
import dev.pelotasplus.historyline.rules.has
import dev.pelotasplus.historyline.rules.sameSide

/** Draws the halves of the two sides on the page of [pen]: the map, the line below it, a unit and the information. */
internal class BattlePainter(val art: BattleArt, val pen: Pen, val state: BattleState, private val marks: Marks) {
    /** What the information shows and [state] does not know; [attacks] are those already given. */
    class Facts(
        val round: Int, val code: String, val best: Int, val score: Int, val isAttacking: Boolean,
        val hidesDepots: Boolean, val income: List<Int>, val attacks: Int, val limit: Int?,
    )

    private val page = pen.page
    private val hexes = state.hexes

    // ---- the map

    /** Column by column, each from the top: units lie over the hexes to their left. */
    private inline fun forEachHex(view: View, draw: (cell: Int, x: Int, y: Int) -> Unit) {
        for (column in 0 until View.COLUMNS) for (row in 0 until View.ROWS) {
            draw(view.corner + row * hexes.width + column, view.left + View.COLUMN * column, hexY(column, row))
        }
    }

    private fun hexY(column: Int, row: Int) = View.ROW * row + View.ROW / 2 * (column and 1)

    /** The upper left of its picture. */
    fun hexPlace(view: View, column: Int, row: Int) = Point(view.left + View.COLUMN * column, hexY(column, row))

    /** The column and row in the window; null beside its hexes. */
    fun hexAt(view: View, at: Point): Pair<Int, Int>? {
        for (column in 0 until View.COLUMNS) for (row in 0 until View.ROWS) {
            val place = hexPlace(view, column, row)
            if (art.hexes.holds(at.x - place.x, at.y - place.y)) return column to row
        }
        return null
    }

    /** [map]: whose. A hidden unit of the other side is not seen there either. */
    fun window(view: View, map: Int = view.side) = forEachHex(view) { cell, x, y -> hex(cell, view.side, x, y, map) }

    fun marks(view: View) = forEachHex(view) { cell, x, y -> mark(view, cell, x, y) }

    /** One hex, if it is in the window. The original takes the sign of [first], side 0, for either side. */
    fun hex(view: View, cell: Int, first: View, map: Int = view.side) {
        val column = hexes.column(cell) - hexes.column(view.corner)
        val row = hexes.row(cell) - hexes.row(view.corner)
        if (column !in 0 until View.COLUMNS || row !in 0 until View.ROWS) return
        val x = view.left + View.COLUMN * column
        hex(cell, view.side, x, hexY(column, row), map)
        if (marks.of(cell, view.side) != 0) mark(view, cell, x, hexY(column, row), first)
    }

    fun hexUnderCursor(view: View) {
        hex(view.cell, view.side, view.x, view.y)
        mark(view, view.cell, view.x, view.y)
    }

    /** Hexes with this mark as they are without any. */
    fun withoutMarks(view: View, kind: Marks.Kind) = forEachHex(view) { cell, x, y ->
        if (marks.has(cell, kind, view.side)) hex(cell, view.side, x, y)
    }

    private fun hex(cell: Int, side: Int, x: Int, y: Int, mapOf: Int = side) {
        val map = state.maps[mapOf]
        art.hexes.ground(page, map.ground(cell), x, y)
        val unit = state.units.getOrNull(map.unit(cell)) ?: return
        if (isSeen(unit, side)) art.hexes.unit(page, unit.type, unit.dir[mapOf], x, y, BattleArt.sideColour(unit.side))
    }

    fun isSeen(unit: BattleUnit, side: Int) = !(unit.flags2 has TypeFlag.HIDDEN) || sameSide(unit.flags, side)

    private fun mark(view: View, cell: Int, x: Int, y: Int, signOf: View = view) {
        val bits = marks.of(cell, view.side)
        val kinds = (bits or (bits shr 2) and 1) or (bits shr 3 and 2) or (bits shr 4 and 4)
        val tint = art.tints[if (isChoosing(signOf)) kinds or CHOOSING else kinds]
        if (tint.more != NO_TINT) art.hexes.tint(page, x, y, tint.colours, tint.more)
    }

    private fun isChoosing(view: View) = view.sign == Sign.MOVE || view.sign == Sign.ATTACK

    /** Where the enemy is moving in: everything is covered but the hex of the building. */
    fun cover(view: View) = forEachHex(view) { _, x, y -> page.draw(art.cursors[COVER], x, y, 0xDD, BOTTOM) }

    fun dim(view: View) = forEachHex(view) { _, x, y -> art.hexes.tint(page, x, y, 0..0x5F, 0x90) }

    fun cursor(view: View) {
        if (view.mode != View.Mode.DETAILS) page.draw(art.cursors[view.sign.ordinal], view.x, view.y, 0xD0, BOTTOM)
    }

    fun sign(sign: Sign, at: Point) = page.draw(art.cursors[sign.ordinal], at.x, at.y, 0xD0, BOTTOM)

    /** [number] of [BattleArt.explosion]. */
    fun explosion(view: View, cell: Int, ground: Int, number: Int) {
        val column = hexes.column(cell) - hexes.column(view.corner)
        val row = hexes.row(cell) - hexes.row(view.corner)
        if (column !in 0 until View.COLUMNS || row !in 0 until View.ROWS) return
        val x = view.left + View.COLUMN * column
        art.hexes.ground(page, ground, x, hexY(column, row))
        page.draw(art.explosion[number], x, hexY(column, row), 0x40, BOTTOM)
    }

    // ---- the line below

    fun emptyLine(side: Int) = pen.fill(0xD7, 160 * side + 5, LINE, 160 * side + 0x94, 0xC4)

    fun line(side: Int, text: Int) = line(side, art.texts[text])

    fun line(side: Int, words: ByteArray) {
        emptyLine(side)
        pen.write(160 * side + 0x3E - Pen.half(words), LINE + 1, words, lineColour(side))
    }

    private fun lineColour(side: Int) = if (side == 1) 0x75 else 0x73

    fun unitLine(side: Int, unit: BattleUnit) {
        val type = state.type(unit)
        val x = 160 * side + 5
        emptyLine(side)
        flag(pen, unit.side, x + 0x7A, LINE)
        pen.number(if (type.flags1 has TypeFlag.COUNTS_AIR) unit.menAir else unit.men, x + 6, LINE + 1)
        if (unit.xp > 0) page.draw(art.experience[minOf(unit.xp, 6) - 1], x + 0x0E, LINE)
        if (!unit.isNeutral) pen.write(x + 0x28, LINE + 1, art.nameOf(type), lineColour(side))
    }

    fun progress(side: Int, percent: Int) {
        val left = 160 * side + 0x17
        pen.fill(art.first, left, 0xC3, left + 100, 0xC4)
        if (percent > 0) pen.fill(art.plain, left, 0xC3, left + percent, 0xC4)
    }

    // ---- a unit

    fun text(x: Int, y: Int, number: Int, colour: Int) = pen.write(x, y, art.texts[number], colour)

    /** Nothing about those of the enemy. */
    fun values(side: Int, x: Int, y: Int, unit: BattleUnit) {
        if (unit.flags2 has TypeFlag.MAN_BUILT) return text(x, y, 0x11, art.first)
        if (unit.side != side) return text(x + 0x26, y + 0x12, 1, art.first)
        val type = state.type(unit)
        text(x, y + 5, 0x24, art.first)
        text(x + 0x3C, y + 1, 0x22, art.first)
        text(x, y + 0x16, 0x23, art.first)
        text(x + 0x67, y + 1, 0, art.first)
        val range = type.rangeGround - 1
        pen.colour = art.first
        listOf(type.hitAir, type.hitGround, type.hitWater).forEachIndexed { n, hit -> pen.number(hit, x + 0x5C, y + 1 + 6 * n) }
        pen.number(type.rangeAir - 1, x + 0x6E, y + 1)
        pen.number(if (type.targets has Flag.GROUND) range else 0, x + 0x6E, y + 7)
        pen.number(if (type.targets has Flag.WATER) range else 0, x + 0x6E, y + 13)
        pen.number(type.armour, x + 0x50, y + 0x16)
        pen.number(type.speed, x + 0x50, y + 0x1C)
        if (type.weight > 0) pen.number(type.weight, x + 0x50, y + 0x22) else pen.write(x + 0x50, y + 0x22, "-".encodeToByteArray(), art.first)
        pen.number(type.group, x + 0x50, y + 0x28)
        unitLine(side, unit)
    }

    /** [unit] is a front half or a whole. */
    fun unitScreen(view: View, index: Int) {
        val unit = state.units[index]
        val left = view.left
        panel(view.side, Panel.INFORMATION)
        values(view.side, left + 0x12, 0x76, unit)
        pen.fill(0x42, left + 0x0E, 0x13, left + 0x6D, 0x62)
        art.bigUnit(pen, BattleArt.BigUnitAt.UNIT_SCREEN, left, state.type(unit))
        val colour = BattleArt.sideColour(if (unit.isNeutral) view.side else unit.side)
        val ground = state.maps[view.side].ground(view.cell)
        val halves = if (unit.isLong) listOf(unit.type to 0x35, unit.type + 1 to 0x4D) else listOf(unit.type to 0x4D)
        if (unit.isLong) copyFrame()
        for ((_, y) in halves) art.hexes.ground(page, ground, left + 0x74, y)
        for ((type, y) in halves) art.hexes.unit(page, type, if (unit.isLong) 0 else unit.dir[view.side], left + 0x74, y, colour)
    }

    /** A second frame above that of the hex. The original has it on the left even for the right side. */
    private fun copyFrame() {
        for (row in 0 until 25) {
            val from = (74 + row) * Framebuffer.WIDTH + 112
            page.pixels.copyInto(page.pixels, from - 24 * Framebuffer.WIDTH, from, from + 32)
        }
    }

    enum class Panel { BOARD, INFORMATION, HOLDER }

    fun panel(side: Int, panel: Panel) = page.draw(art.panels[panel.ordinal], 160 * side, 0, 0xF0)

    // ---- the information

    fun information(view: View, facts: Facts) {
        hexUnderCursor(view)
        dim(view)
        val left = view.left
        val values = left + 0x53
        text(left + 0x1D, 0x18, 0x0A, art.plain)
        pen.number(facts.round, values, 0x18)
        pen.write(values, 0x1E, facts.code.encodeToByteArray(), pen.colour)
        pen.number(facts.best, values, 0x2A)
        pen.number(facts.score, values, 0x30)
        text(values, 0x24, if (facts.isAttacking) 0x0F else 0x10, art.plain)
        val x = left + 12
        text(x + 0x4C, 0x4E, 0x0B, art.plain)
        for ((y, text) in listOf(0x5A to 0x26, 0x66 to 0x29, 0x6C to 0x2A, 0x78 to 0x27, 0x7E to 0x28)) text(x, y, text, art.plain)
        for (side in 0..1) {
            val column = x + 0x52 + 0x12 * side
            pen.colour = if (side == 0) art.first else art.second
            pen.number(state.forces[side].units, column, 0x5A)
            pen.number(state.forces[side].depots, column, 0x66)
            pen.number(state.forces[side].factories, column, 0x6C)
            if (facts.hidesDepots && side != view.side) continue
            pen.number(state.raw[side], column, 0x78)
            pen.number(facts.income[side], column, 0x7E)
        }
        pen.colour = art.plain
        pen.number(state.used, x + 0x76, 0x5A)
        pen.number(state.usedDepots, x + 0x76, 0x66)
        pen.number(state.usedFactories, x + 0x76, 0x6C)
        text(x, 0x90, 0x12, art.plain)
        pen.number(facts.attacks, x + 0x30, 0x90)
        if (facts.limit != null) pen.number(facts.limit, x + 0x30, 0x9C) else text(x + 0x30, 0x9C, 0x13, art.plain)
    }

    companion object {
        /** The original leaves out what its driver would draw below. */
        const val BOTTOM = 0xB4
        private const val LINE = 0xBC
        private const val CHOOSING = 8
        private const val NO_TINT = 0xFF
        private const val COVER = 12

        /** The colours of the two empires. */
        fun flag(pen: Pen, side: Int, x: Int, y: Int) = STRIPES[side].forEachIndexed { n, colour ->
            if (side == 1) pen.fill(colour, x + 4 * n, y, x + 4 * n + 3, y + 5) else pen.fill(colour, x, y + 2 * n, x + 11, y + 2 * n + 1)
        }

        private val STRIPES = listOf(listOf(0, 1, 0x11), listOf(0x3E, 1, 0x11))
    }
}
