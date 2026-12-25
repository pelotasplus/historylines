package dev.pelotasplus.historyline.rules

import dev.pelotasplus.historyline.data.Ground
import dev.pelotasplus.historyline.data.UnitType

/** The cells a unit can get to, with the points it has left there. */
internal class Reach(private val hexes: Hexes, private val left: IntArray) {
    operator fun contains(cell: Int) = left[cell] >= 0
    fun pointsLeft(cell: Int) = left[cell]

    /** Column by column, as the original lists them. */
    val cells: List<Int> by lazy {
        (0 until hexes.width).flatMap { x -> (x until hexes.size step hexes.width).filter { it in this } }
    }
}

/** Where units can go and whom they can hit, as their own side sees the map. */
internal class Movement(private val state: BattleState) {
    private val hexes = state.hexes

    /** [avoid]: flags of grounds that may not be entered. */
    fun reach(unit: Int, from: Int, points: Int, side: Int, avoid: Int): Reach {
        val costs = costs(unit, side, avoid)
        val left = IntArray(hexes.size) { -1 }
        left[from] = points
        val firstColumn = maxOf(hexes.column(from) - points / 2, 0)
        val firstRow = maxOf(hexes.row(from) - points / 2, 0)
        val columns = firstColumn until minOf(firstColumn + points, hexes.width)
        val rows = firstRow until minOf(firstRow + points, hexes.height)
        for (now in points downTo 1) for (row in rows) for (column in columns) {
            val cell = row * hexes.width + column
            if (left[cell] != now) continue
            for (next in hexes.neighbours(cell)) {
                if (next == null || left[next] >= 0) continue
                val cost = costs[next]
                if (cost == STOP) left[next] = 0 else if (cost != NEVER && now >= cost) left[next] = now - cost
            }
        }
        return Reach(hexes, left)
    }

    private fun costs(unit: Int, side: Int, avoid: Int): IntArray {
        val mover = state.units[unit]
        val type = state.type(mover)
        val map = state.maps[side]
        val costs = IntArray(hexes.size) { cell ->
            val ground = state.ground(side, cell)
            when {
                !(ground.classes has type.classes) || ground.flags has avoid -> NEVER
                mover.flags2 has TypeFlag.BALLOON -> CHEAP
                else -> ground.costFor(mover)
            }
        }
        for (cell in costs.indices) {
            val there = map.unit(cell)
            if (there > LAST_UNIT) continue
            val other = state.units[there]
            when {
                other.isNeutral -> costs[cell] = NEVER
                other.side != side -> {
                    costs[cell] = NEVER
                    for (near in hexes.neighbours(cell)) if (near != null && costs[near] != NEVER) costs[near] = STOP
                }
                other.flags has Flag.IS_LOADED_INTO -> costs[cell] = CHEAP
            }
            if (type.flags has Flag.LONG && there != unit) costs[cell] = NEVER
        }
        return costs
    }

    /** From the goal back to the start, over cells where [over] is true. Not always the shortest way. */
    fun way(unit: Int, from: Int, to: Int, side: Int, over: (Int) -> Boolean): List<Int>? {
        val mover = state.units[unit]
        val type = state.type(mover)
        val open = ArrayList<Node>()
        open += Node(from, null, 0)
        val seen = BooleanArray(hexes.size)
        var nodes = 1
        while (open.isNotEmpty()) {
            val now = open.removeAt(0)
            if (now.cell == to) {
                return generateSequence(now) { it.before }.map { it.cell }.toList().takeIf { it.size <= MAX_NODES }
            }
            for (near in hexes.neighbours(now.cell)) {
                if (near == null || seen[near] || !over(near)) continue
                val node = Node(near, now, value(type, state.ground(side, near), mover, hexes.distance(near, to)))
                val place = open.indexOfFirst { it.value > node.value }
                open.add(if (place < 0) open.size else place, node)
                seen[near] = true
                if (++nodes >= MAX_NODES - 1) return null
            }
        }
        return null
    }

    private fun value(type: UnitType, ground: Ground, mover: BattleUnit, distance: Int): Int =
        if (distance == 0) 0
        else distance * type.nearWeight + ground.costFor(mover).toByte() * type.groundWeight

    private class Node(val cell: Int, val before: Node?, val value: Int)

    /** Whom the unit can hit, against ground and water, then against air. */
    fun targets(unit: Int, from: Int, side: Int): Set<Int> {
        val type = state.type(state.units[unit])
        return targets(unit, from, side, type.rangeGround, type.targets and Flag.AIR.inv()) +
            targets(unit, from, side, type.rangeAir, type.targets and NOT_AIR.inv())
    }

    /** [range] has 1 added, as in the types. */
    fun targets(unit: Int, from: Int, side: Int, range: Int, mask: Int): Set<Int> {
        if (range <= 1) return emptySet()
        val near = mutableSetOf(from)
        var edge = listOf(from)
        repeat(range - 1) { edge = edge.flatMap { cell -> hexes.neighbours(cell).filter { it != null && near.add(it) } }.filterNotNull() }
        if (mask has TypeFlag.NOT_BESIDE) near -= hexes.neighbours(state.units[unit].cell(side)).filterNotNull().toSet()
        return near.filterTo(mutableSetOf()) { cell ->
            val there = state.maps[side].unit(cell)
            there <= LAST_UNIT && state.units[there].let { other ->
                !other.isNeutral && other.side != side &&
                    (other.flags has (mask and Flag.TARGETS) || other.flags2 has (mask and TypeFlag.HIDDEN))
            }
        }
    }

    /** Where a depot builder can lay a depot, or finish one: a foundation counts whosever it is. */
    fun depotPlaces(unit: Int, side: Int): List<Int> {
        val from = state.units[unit].cell(side)
        return state.tables.depotSteps[hexes.column(from) and 1].mapNotNull { step ->
            val x = hexes.column(from) + step.x
            val y = hexes.row(from) + step.y
            val cell = y * hexes.width + x
            val isFoundation = cell in 0 until hexes.size && state.maps[side].ground(cell) == Tile.foundation[0]
            val isFree = state.tables.depotShape[x and 1].all { isFree(x + it.x, y + it.y, side) }
            cell.takeIf { isFoundation || isFree }
        }
    }

    private fun isFree(x: Int, y: Int, side: Int): Boolean {
        if (x !in 0 until hexes.width || y !in 0 until hexes.height) return false
        val cell = y * hexes.width + x
        return state.ground(side, cell).flags has GroundFlag.FREE && state.maps[side].unit(cell) > LAST_UNIT
    }

    fun trenchPlaces(unit: Int, side: Int): List<Int> =
        hexes.neighbours(state.units[unit].cell(side)).filterNotNull().filter { state.ground(side, it).flags has GroundFlag.FREE }

    companion object {
        const val MAX_NODES = 790
        private const val NEVER = -1
        private const val STOP = -2
        private const val CHEAP = 2
        private const val NOT_AIR = 0x2C
    }
}

internal fun Ground.costFor(unit: BattleUnit) = if (unit.isFlying) costAir else cost

/** The grounds of buildings a unit may not enter, as they are not its side's; foot soldiers capture them. */
internal fun BattleUnit.avoids(side: Int): Int = if (flags2 has TypeFlag.INFANTRY) 0 else foreignBuildings(side)

internal fun foreignBuildings(side: Int): Int = if (side == 1) 6 else 3
