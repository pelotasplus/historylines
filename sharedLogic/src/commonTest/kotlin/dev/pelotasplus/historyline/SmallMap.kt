package dev.pelotasplus.historyline

import dev.pelotasplus.historyline.data.Cover
import dev.pelotasplus.historyline.data.Ground
import dev.pelotasplus.historyline.data.RuleTables
import dev.pelotasplus.historyline.data.Step
import dev.pelotasplus.historyline.data.UnitType
import dev.pelotasplus.historyline.rules.BattleState
import dev.pelotasplus.historyline.rules.BattleUnit
import dev.pelotasplus.historyline.rules.Flag
import dev.pelotasplus.historyline.rules.GroundFlag
import dev.pelotasplus.historyline.rules.Hexes
import dev.pelotasplus.historyline.rules.Holder
import dev.pelotasplus.historyline.rules.NO_UNIT
import dev.pelotasplus.historyline.rules.Orders
import dev.pelotasplus.historyline.rules.SideMap
import dev.pelotasplus.historyline.rules.TypeFlag
import dev.pelotasplus.historyline.rules.resolve

internal fun unitType(
    number: Int = 0, moves: Int = 6, armour: Int = 40, classes: Int = 1, targets: Int = 4, rangeGround: Int = 2, hit: Int = 50,
    flags: Int = Flag.GROUND, flags1: Int = 0, flags2: Int = 0, loads: Int = 0, price: Int = 10, room: Int = 0, weight: Int = 1,
) = UnitType(
    number, "", "", moves, 1, armour, 6, 0, classes, targets, 1, rangeGround, hit, hit, hit, flags, flags1, flags2, loads, 5, 7, 1, 0, 0,
    price, room, weight,
)

internal const val SOLDIERS = 0
internal const val BUILDER = 1
internal const val DIGGER = 2
internal const val WAGON = 3
internal const val AEROPLANE = 4
internal const val SHIP = 5

internal const val PLAIN = 0x40
internal const val SNOW = 0xA6
internal const val RIVER = 0x41
internal const val CLIFF = 0x42

/** Free ground, eight by eight hexes if not told otherwise, with types, grounds and tables that are not the game's. */
internal class SmallMap(moveLimit: Int? = null, plain: Int = PLAIN, private val hexes: Hexes = Hexes(8, 8)) {
    private val types = List(51) { n ->
        when (n) {
            BUILDER -> unitType(n, targets = 0, rangeGround = 1, flags2 = TypeFlag.BUILDS_DEPOT)
            DIGGER -> unitType(n, flags2 = TypeFlag.DIGS)
            WAGON -> unitType(n, targets = 0, rangeGround = 1, flags = Flag.GROUND or Flag.CARRIER, loads = CARGO, room = 9)
            AEROPLANE -> unitType(n, flags = Flag.AIR)
            SHIP -> unitType(n, flags = Flag.GROUND or Flag.LONG or Flag.FRONT)
            else -> unitType(n, flags2 = CARGO or TypeFlag.INFANTRY)
        }
    }
    private val grounds = List(175) { n ->
        val flags = when (n) {
            PLAIN, SNOW, 0x51 -> GroundFlag.FREE
            CLIFF -> GroundFlag.NOT_AIR
            13 -> GroundFlag.FACTORY or 4 or 8
            14 -> GroundFlag.FACTORY or 1 or 8
            16 -> GroundFlag.DEPOT or 4 or 8
            17 -> GroundFlag.DEPOT or 1 or 8
            1 -> GroundFlag.HEADQUARTERS or 4 or 8
            2 -> GroundFlag.HEADQUARTERS or 1 or 8
            else -> 0
        }
        Ground(flags, if (n == RIVER) 2 else 1, 1, 1, 0)
    }
    val state = BattleState(hexes, types, types.map { true }, grounds, TABLES, List(2) { map(plain) })
        .also { state -> state.headquarters.indices.forEach { state.headquarters[it] = Holder(Holder.empty(), flags = it) } }
    val orders = Orders(state, listOf(moveLimit, moveLimit))

    fun cell(x: Int, y: Int) = hexes.width * y + x

    fun unit(type: Int, x: Int, y: Int, side: Int = 0): Int {
        val number = state.used++
        val kind = types[type]
        val pos = 2 * cell(x, y) + 1
        state.units[number] = BattleUnit(
            kind.moves, 0, 6, 0, kind.flags or side, kind.flags2, type,
            cargo = if (type == WAGON) state.newCargo(number, kind, pos, side) else BattleState.CHARGES,
            pos = IntArray(2) { pos },
        )
        state.maps.forEach { it.setUnit(cell(x, y), number) }
        state.forces[side].units++
        return number
    }

    /** The front half; the rear one, a cell below, is the next unit. */
    fun ship(x: Int, y: Int, side: Int = 0): Int {
        val front = unit(SHIP, x, y, side)
        val rear = unit(SHIP, x, y + 1, side)
        state.units[rear].flags = state.units[rear].flags and Flag.FRONT.inv()
        return front
    }

    /** A unit inside of [holder]. */
    fun inside(holder: Holder, type: Int, side: Int = 0): Int {
        val number = unit(type, 0, 0, side)
        state.maps.forEach { it.setUnit(0, NO_UNIT) }
        state.units[number].pos.fill(holder.places[0])
        state.units[number].flags = state.units[number].flags or Flag.HELD
        val slot = holder.inside[side].indexOfFirst { it == NO_UNIT }
        holder.inside.forEach { it[slot] = number }
        return number
    }

    /** With its door at the cell. */
    fun factory(x: Int, y: Int, side: Int = 0): Holder {
        val place = 2 * cell(x, y)
        val holder = Holder(Holder.empty(), IntArray(4) { place }, IntArray(2) { 30 }, 15, side or 8, NO_UNIT)
        state.factories[state.usedFactories++] = holder
        state.maps.forEach { it.setGround(cell(x, y), 13 + side) }
        return holder
    }

    /** Ends turns until side 0 attacks again or for the first time. */
    fun untilSide0Attacks() {
        if (attacker == 0) endTurn()
        endTurn()
    }

    private var attacker = 0

    private fun map(plain: Int) = SideMap(ByteArray(hexes.size) { plain.toByte() }, ByteArray(hexes.size) { NO_UNIT.toByte() })

    fun endTurn() = state.resolve(attacker).also {
        state.attackers.forEach { it.clear() }
        attacker = 1 - attacker
    }

    private companion object {
        const val CARGO = 0x40

        val TABLES = RuleTables(
            surround = listOf(0, 10, 20, 40, 20, 10),
            depotSteps = List(2) { listOf(Step(2, 0), Step(-2, 0), Step(0, 2), Step(1, -2)) },
            depotShape = listOf(0, 1).map { low -> listOf(Step(0, 0), Step(1, low), Step(0, 1), Step(-1, low)) },
            trenchSteps = List(54) { Step(it % 3 - 1, 1) },
            trenchPieces = List(54) { 0x60 + it % 3 },
            cover = List(9) { Cover(0, 0) },
            guards = listOf(0, 1, 5, 0, 1, 5),
            beside = listOf(0, 1, 5, 3, 4, 2),
        )
    }
}
