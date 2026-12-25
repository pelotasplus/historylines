package dev.pelotasplus.historyline.rules

import dev.pelotasplus.historyline.data.Ground
import dev.pelotasplus.historyline.data.RuleTables
import dev.pelotasplus.historyline.data.UnitType

/**
 * A place, in [pos], [target] and [Holder.places], is the original's number: cell * 2 + 1 on the map or in a
 * transport, cell * 2 in a building. The computer takes every place for one of the first kind.
 */
internal class BattleUnit(
    var moves: Int = 0,
    var xp: Int = 0,
    var men: Int = 0,
    var menAir: Int = 0,
    var flags: Int = Flag.DEAD,
    var flags2: Int = 0,
    val type: Int = 0,
    var number: Int = 0,
    var cargo: Int = 0,
    val pos: IntArray = IntArray(2),
    val dir: IntArray = IntArray(2),
    var target: Int = 0,
    var order: Int = 0,
    var done: Int = 0,
    var holder: Int = 0,
    var other: Int = 0,
    var keptFlags: Int = 0,
    var slot: Int = 0,
) {
    val isDead get() = flags has Flag.DEAD
    val isNeutral get() = flags has Flag.NEUTRAL
    val isHeld get() = flags has Flag.HELD
    val isCarrier get() = flags has Flag.CARRIER
    val hasActed get() = flags has Flag.ACTED
    val isLong get() = flags has Flag.LONG
    val isRear get() = isLong && !(flags has Flag.FRONT)
    val isFlying get() = flags has Flag.AIR
    val side get() = flags and Flag.SIDE_1

    /** For a unit in a building this is the cell to the left. */
    fun cell(side: Int): Int = (pos[side] - 1).floorDiv(2)
}

/** A headquarters, factory or depot, or the inside of a transport. Lists of two are by side. */
internal class Holder(
    val inside: List<IntArray> = List(2) { IntArray(SLOTS) },
    val places: IntArray = IntArray(4),
    val yields: IntArray = IntArray(2),
    var worth: Int = 0,
    var flags: Int = Flag.DEAD,
    val unit: Int = 0,
) {
    val isDead get() = flags has Flag.DEAD
    val isNeutral get() = flags has Flag.NEUTRAL
    val isTransport get() = flags has HolderFlag.TRANSPORT
    val cell get() = places[0] shr 1

    fun units(side: Int): List<Int> = inside[side].filter { it <= LAST_UNIT }
    fun freeSlots(side: Int): Int = inside[side].count { it > LAST_UNIT }

    companion object {
        const val SLOTS = 7
        fun empty() = List(2) { IntArray(SLOTS) { NO_UNIT } }
    }
}

/** What one side sees. */
internal class SideMap(private val grounds: ByteArray, private val units: ByteArray) {
    fun ground(cell: Int): Int = grounds[cell].toInt() and 0xFF
    fun unit(cell: Int): Int = units[cell].toInt() and 0xFF
    fun setGround(cell: Int, ground: Int) { grounds[cell] = ground.toByte() }
    fun setUnit(cell: Int, unit: Int) { units[cell] = unit.toByte() }
    fun clearUnits() = units.fill(NO_UNIT.toByte())
    fun copyFrom(other: SideMap) {
        other.grounds.copyInto(grounds)
        other.units.copyInto(units)
    }

    fun copy() = SideMap(grounds.copyOf(), units.copyOf())

    /** The bytes as the original has them: ground, unit, ground, unit. */
    fun byte(offset: Int): Int = if (offset and 1 == 0) ground(offset shr 1) else unit(offset shr 1)
}

/** What a side owns. The original counts in bytes. */
internal class Forces(units: Int = 0, factories: Int = 0, depots: Int = 0) {
    var units = units
        set(value) { field = value and 0xFF }
    var factories = factories
        set(value) { field = value and 0xFF }
    var depots = depots
        set(value) { field = value and 0xFF }
}

/** Everything that changes in a battle. Lists of two are by side. */
internal class BattleState(
    val hexes: Hexes,
    val types: List<UnitType>,
    val isBuildable: List<Boolean>,
    val grounds: List<Ground>,
    val tables: RuleTables,
    val maps: List<SideMap>,
) {
    /** The next number of a unit by type and side; the sides count in twos. */
    val counts: List<IntArray> = List(types.size) { intArrayOf(1, 1) }
    val units: MutableList<BattleUnit> = MutableList(UNITS) { BattleUnit() }
    val cargos: MutableList<Holder> = MutableList(CARGOS) { Holder() }
    val headquarters: MutableList<Holder> = MutableList(2) { Holder(flags = 0) }
    val depots: MutableList<Holder> = MutableList(STORES) { Holder() }
    val factories: MutableList<Holder> = MutableList(STORES) { Holder() }
    var used = 0
    var usedCargos = 0
    var usedDepots = 0
    var usedFactories = 0
    val forces: List<Forces> = List(2) { Forces() }

    /** How deep the removing of units is in itself. A signed byte, which the original does not always count down again. */
    var removeDepth = 0
        set(value) { field = value.toByte().toInt() }
    val raw = IntArray(2)

    /** Who has moved or attacked in this phase, in this order. */
    val attackers: List<MutableList<Int>> = List(2) { mutableListOf() }

    fun type(unit: BattleUnit): UnitType = types[unit.type]
    fun ground(side: Int, cell: Int): Ground = grounds[maps[side].ground(cell)]

    /** The front half of a long unit, or the unit itself. */
    fun front(unit: Int): Int = if (units[unit].isRear) unit - 1 else unit

    /** The building at [cell], or the inside of the transport there. */
    fun holderAt(cell: Int, side: Int): Holder {
        val ground = ground(side, cell).flags
        fun List<Holder>.here() = first { !it.isDead && 2 * cell in it.places }
        return when {
            ground has GroundFlag.ANY_FACTORY -> factories.here()
            ground has GroundFlag.ANY_DEPOT -> depots.here()
            ground has GroundFlag.HEADQUARTERS -> headquarters[if (sameSide(side, ground)) side else 1 - side]
            else -> maps[side].unit(cell).let { cargos[units[if (units[it].flags has Flag.REAR_OF_CARRIER) it - 1 else it].cargo] }
        }
    }

    fun nextNumber(type: Int, side: Int): Int =
        counts[type][side].also { counts[type][side] = it + 2 and 0xFF }

    fun newCargo(unit: Int, type: UnitType, pos: Int, side: Int): Int {
        val number = cargos.indexOfFirst { it.isDead }
        cargos[number] = Holder(
            Holder.empty(), IntArray(4) { pos }, IntArray(2) { type.room },
            flags = side or HolderFlag.TRANSPORT or type.loads, unit = unit,
        )
        usedCargos++
        return number
    }

    companion object {
        const val UNITS = 241
        const val CARGOS = 70
        const val STORES = 10

        /** What a depot builder has with it at first. */
        const val CHARGES = 2
    }
}
