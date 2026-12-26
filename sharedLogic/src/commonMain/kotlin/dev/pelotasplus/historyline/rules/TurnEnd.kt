package dev.pelotasplus.historyline.rules

import dev.pelotasplus.historyline.data.UnitType

/** [target]: the cell that was attacked, which may hold the rear of a long unit. */
internal class Fight(
    val attacker: Int, val defender: Int, val menBefore: Pair<Int, Int>, val menAfter: Pair<Int, Int>, val target: Int, val isNear: Boolean,
) {
    fun hasFallen(unit: Int) = (if (unit == attacker) menAfter.first else menAfter.second) == 0
}

/** [code]: the original's number for it. */
internal enum class Result(val code: Int) {
    HEADQUARTERS_TAKEN(0x0F), HEADQUARTERS_LOST(0x10), WON(0x11), LOST(0x12), BOTH_GONE(0x15)
}

/** [results] by side; null while the battle goes on. */
internal class TurnResult(val fights: List<Fight>, val results: List<Result>?)

/** What there is to see while a turn ends; the units stand in the state as they are at that moment. */
internal sealed interface Event {
    class BeforeFight(val attacker: Int, val defender: Int) : Event
    class Fought(val fight: Fight) : Event
    class BeforeCapture(val cell: Int) : Event
    data object Captured : Event
    class Over(val result: TurnResult) : Event
}

/** Ends a turn in which side [waiting] attacked and the other one moved, as far as the events are asked for. */
internal fun BattleState.resolving(waiting: Int): Sequence<Event> = TurnEnd(this, waiting).resolve()

internal fun BattleState.resolve(waiting: Int): TurnResult = (resolving(waiting).last() as Event.Over).result

private class TurnEnd(private val state: BattleState, private val waiting: Int) {
    private val hexes = state.hexes
    private val units = state.units
    private val mover = 1 - waiting
    private val map = state.maps[waiting]
    private var isHeadquartersTaken = false

    fun resolve(): Sequence<Event> = sequence {
        val fights = mutableListOf<Fight>()
        for (attacker in state.attackers[waiting]) {
            val index = state.front(attacker)
            val target = units[attacker].target shr 1
            if (map.unit(target) > LAST_UNIT) continue
            val other = state.front(map.unit(target))
            yield(Event.BeforeFight(index, other))
            fights += attack(index, other, target).also { yield(Event.Fought(it)) }
        }
        units.indices.forEach(::bury)
        for ((n, unit) in units.withIndex()) if (!unit.isDead) {
            val isCapture = unit.order == Order.CAPTURE
            if (isCapture) yield(Event.BeforeCapture(buildingOf(unit).cell))
            carryOut(n)
            if (isCapture) yield(Event.Captured)
        }
        shareHolders()
        shareUnits()
        units.forEach(::beginTurn)
        yield(Event.Over(TurnResult(fights, results())))
    }

    private fun attack(index: Int, other: Int, target: Int): Fight {
        val me = units[index]
        val start = me.cell(waiting)
        val them = units[other]
        val (mine, theirs) = listOf(me to start, them to target).map { (unit, cell) ->
            Fighter(state.type(unit), unit, state.tables.cover[state.ground(waiting, cell).cover])
        }
        // the original gives rows for columns
        val distance = Hexes.distance(hexes.row(start), hexes.column(start), hexes.row(target), hexes.column(target))
        val isNear = target in hexes.neighbours(start)
        val before = mine.strength to theirs.strength
        val left = fight(mine, theirs, distance, isNear, state.support(index, other, waiting))
        me.setStrength(left.first)
        them.setStrength(left.second)
        if (left.first == 0) fall(index)
        if (left.second == 0) fall(other)
        val lostMe = before.first - left.first and 0xFF
        val lostThem = before.second - left.second and 0xFF
        if (me.isCarrier) damageCargo(me, lostMe)
        if (them.isCarrier) damageCargo(them, lostThem)
        me.learn(left.second == 0, lostThem, them)
        them.learn(left.first == 0, lostMe, me)
        return Fight(index, other, before, left, target, isNear)
    }

    private fun BattleUnit.setStrength(left: Int) {
        if (state.type(this).flags1 has TypeFlag.COUNTS_AIR) {
            menAir = left
            if (left == 0) men = 0
        } else {
            men = left
        }
    }

    private fun BattleUnit.learn(hasDestroyed: Boolean, losses: Int, enemy: BattleUnit) {
        val more = (if (hasDestroyed) 1 else 0) + if (losses > 0 && !(enemy.flags2 has TypeFlag.WORTHLESS)) 1 else 0
        xp = minOf(xp + more, MOST_XP)
    }

    /** Off the attacker's map; buried after all attacks. */
    private fun fall(index: Int) {
        val unit = units[index]
        val halves = if (!unit.isLong) listOf(index) else listOf(index, if (unit.isRear) index - 1 else index + 1)
        for (half in halves) {
            map.setUnit(units[half].cell(waiting), NO_UNIT)
            units[half].done = units[half].done or Done.DIES
        }
    }

    private fun damageCargo(transport: BattleUnit, loss: Int) {
        val inside = state.cargos[transport.cargo].inside[waiting]
        for (slot in inside.indices) {
            val unit = units.getOrNull(inside[slot]) ?: continue
            if (unit.men <= loss) {
                unit.done = unit.done or Done.DIES
                inside[slot] = NO_UNIT
            } else {
                unit.men -= loss
            }
        }
    }

    private fun bury(index: Int) {
        val unit = units[index]
        if (unit.isDead || !(unit.done has Done.DIES)) return
        if (unit.done has Done.MOVED) undoMove(index)
        val cargo = if (unit.isCarrier) state.cargos[unit.cargo].units(waiting) else emptyList()
        remove(index)
        for (n in cargo) {
            if (units[n].done has Done.MOVED) undoMove(n)
            remove(n)
        }
    }

    /** With what it carries. */
    private fun remove(unit: Int) {
        state.removeDepth++
        // the original forgets to count down here
        if (state.removeDepth > DEEPEST || units[unit].isDead) return
        val index = state.front(unit)
        val first = units[index]
        val size = if (first.isLong) 2 else 1
        if (first.isLong) units[index + 1].flags = Flag.DEAD
        if (first.isCarrier) {
            val cargo = state.cargos[first.cargo]
            val inside = cargo.inside[mover]
            for (slot in inside.indices) if (inside[slot] <= LAST_UNIT) {
                remove(inside[slot])
                inside[slot] = NO_UNIT
            }
            state.usedCargos--
            cargo.flags = Flag.DEAD
        }
        state.used -= size
        if (first.side == 1) state.forces[1].units -= size else if (!first.isNeutral) state.forces[0].units -= size
        first.flags = Flag.DEAD
        state.removeDepth--
    }

    private fun undoMove(index: Int) {
        val unit = units[index]
        when (unit.order) {
            Order.LOAD -> state.cargos[unit.holder].inside[mover][unit.slot] = NO_UNIT
            Order.MOVE, Order.CAPTURE -> {
                map.setUnit(unit.cell(mover), NO_UNIT)
                if (unit.isLong) {
                    val rest = units[if (unit.isRear) index - 1 else index + 1]
                    map.setUnit(rest.cell(mover), NO_UNIT)
                    rest.forgetMove()
                }
            }
            Order.CARRY -> {
                map.setUnit(unit.cell(mover), unit.other)
                val other = units[unit.other]
                other.pos[mover] = unit.pos[mover]
                other.flags = unit.keptFlags
                other.done = 0
                state.cargos[unit.cargo].inside[mover][unit.slot] = NO_UNIT
            }
            Order.ENTER -> buildingOf(unit).inside[mover][unit.slot] = NO_UNIT
        }
        if (unit.order in Order.CARRY..Order.ENTER) unit.forgetMove()
        unit.order = 0
    }

    private fun BattleUnit.forgetMove() {
        done = done and Done.MOVED.inv()
        flags = flags and (Flag.HELD or Flag.ACTED).inv()
    }

    private fun buildingOf(unit: BattleUnit): Holder = when {
        unit.keptFlags has HolderFlag.HEADQUARTERS -> state.headquarters
        unit.keptFlags has HolderFlag.FACTORY -> state.factories
        else -> state.depots
    }[unit.holder]

    private fun carryOut(index: Int) {
        val unit = units[index]
        when (unit.order) {
            Order.CARRY -> carry(unit)
            Order.ENTER -> if (unit.isCarrier) deliver(buildingOf(unit))
            Order.CAPTURE -> capture(index)
            Order.FOUNDATION -> layFoundation(unit)
            Order.DEPOT -> finishDepot(unit)
            Order.TRENCH -> dig(unit)
        }
    }

    private fun carry(unit: BattleUnit) {
        val other = units[unit.other]
        if (other.isDead) {
            state.cargos[unit.cargo].inside[mover][unit.slot] = NO_UNIT
            return
        }
        val changesSide = !sameSide(unit.flags, other.flags)
        if (changesSide && !other.isNeutral) state.forces[waiting].units--
        if (changesSide || other.isNeutral) state.forces[mover].units++
        other.join()
    }

    /** What men have built becomes raw material. */
    private fun deliver(building: Holder) {
        val inside = building.inside[mover]
        for (slot in inside.indices) {
            val unit = units.getOrNull(inside[slot])?.takeIf { it.flags2 has TypeFlag.MAN_BUILT } ?: continue
            val yields = building.yields[mover] + unit.men * 8
            building.yields[mover] = if (yields > 10000) 16 else yields and 0xFF
            remove(inside[slot])
            inside[slot] = NO_UNIT
        }
    }

    private fun BattleUnit.join() {
        flags = flags and (Flag.SIDE_1 or Flag.NEUTRAL).inv() or mover
        number = state.nextNumber(type, mover)
    }

    private fun capture(index: Int) {
        val unit = units[index]
        val building = buildingOf(unit)
        val inside = building.inside[mover]
        building.inside[waiting].copyInto(inside)
        val free = inside.indexOfFirst { it > LAST_UNIT }
        if (free < 0) remove(inside[0])
        unit.slot = maxOf(free, 0)
        for (other in units) if (!other.isDead && other.pos[mover] == building.places[0]) {
            if (!other.isNeutral) state.forces[waiting].units--
            other.join()
            state.forces[mover].units++
            if (other.isCarrier) state.cargos[other.cargo].run { flags = ownedByMover(flags) }
        }
        val tile = when {
            building.flags has HolderFlag.FACTORY -> {
                if (!building.isNeutral) state.forces[waiting].factories--
                state.forces[mover].factories++
                Tile.FACTORY
            }
            building.flags has HolderFlag.DEPOT -> {
                if (!building.isNeutral) state.forces[waiting].depots--
                state.forces[mover].depots++
                Tile.DEPOT
            }
            else -> {
                isHeadquartersTaken = true
                Tile.HEADQUARTERS
            }
        }
        map.setGround(building.cell, tile + mover)
        building.flags = ownedByMover(building.flags)
        building.worth = WORTH_OF_TAKEN
        inside[unit.slot] = index
        map.setUnit(unit.cell(mover), INSIDE)
        unit.pos[mover] = building.places[0]
        unit.flags = unit.flags and Flag.CHOSEN.inv() or Flag.HELD or Flag.ACTED
        if (unit.isCarrier) state.moveCargo(unit, mover)
    }

    private fun ownedByMover(flags: Int) = flags and (Flag.SIDE_1 or Flag.NEUTRAL).inv() or mover

    private fun depotCells(target: Int): List<Int> {
        val low = if (hexes.column(target) and 1 == 1) hexes.width else 0
        return listOf(target, target + 1 + low, target + hexes.width, target - 1 + low)
    }

    private fun isFree(cell: Int) = cell in 0 until hexes.size && state.ground(waiting, cell).flags has GroundFlag.FREE

    private fun layFoundation(unit: BattleUnit) {
        val cells = depotCells(unit.target shr 1)
        if (!cells.all { isFree(it) && state.maps[mover].unit(it) > LAST_UNIT }) return
        cells.zip(Tile.foundation) { cell, tile -> map.setGround(cell, tile) }
        unit.cargo = unit.cargo - 1 and 0xFF
    }

    private fun finishDepot(unit: BattleUnit) {
        if (state.usedDepots == BattleState.STORES) return
        val cells = depotCells(unit.target shr 1)
        state.depots[state.usedDepots++] = state.depot(cells[0], waiting).apply { yields.fill(0) }
        state.forces[waiting].depots++
        map.setGround(cells[0], Tile.DEPOT + waiting)
        cells.drop(1).zip(Tile.depotRest) { cell, tile -> if (cell in 0 until hexes.size) map.setGround(cell, tile) }
        unit.cargo = unit.cargo - 1 and 0xFF
    }

    /** The target and the hexes left and right of it, seen from the unit. */
    private fun dig(unit: BattleUnit) {
        val from = unit.pos[waiting] shr 1
        val target = unit.target shr 1
        val right = hexes.column(target) - hexes.column(from)
        val down = hexes.row(target) - hexes.row(from)
        if (right !in -1..1 || down !in -1..1) return
        val isSnow = map.ground(target) >= Tile.SNOW
        val first = 3 * (3 * (3 * (hexes.column(from) and 1) + right + 1) + down + 1)
        for (n in first until first + 3) {
            val step = state.tables.trenchSteps[n]
            val cell = from + step.y * hexes.width + step.x
            if (isFree(cell)) map.setGround(cell, if (isSnow) Tile.SNOW_TRENCH else state.tables.trenchPieces[n])
        }
    }

    private fun shareHolders() {
        for (holder in state.cargos + state.depots + state.factories + state.headquarters) {
            if (holder.isDead || holder.isNeutral) continue
            val (from, to) = if (sameSide(mover, holder.flags)) mover to waiting else waiting to mover
            for (slot in 0 until Holder.SLOTS) {
                if (from == mover && units.getOrNull(holder.inside[from][slot])?.isDead == true) holder.inside[from][slot] = NO_UNIT
                holder.inside[to][slot] = holder.inside[from][slot]
            }
        }
    }

    private fun shareUnits() {
        map.clearUnits()
        for (unit in units) if (!unit.isDead) {
            if (unit.flags and (Flag.SIDE_1 or Flag.NEUTRAL) == mover) {
                unit.pos[waiting] = unit.pos[mover]
                unit.dir[waiting] = unit.dir[mover]
            }
            if (unit.men == 0) unit.flags = unit.flags or Flag.DEAD
        }
        units.forEachIndexed { n, unit -> if (!unit.isDead && !unit.isHeld) map.setUnit(unit.cell(0), n) }
        state.maps[mover].copyFrom(map)
    }

    private fun beginTurn(unit: BattleUnit) {
        unit.flags = unit.flags and (Flag.CHOSEN or Flag.ACTED or Flag.BUILT or Flag.REPAIRED).inv()
        val type = state.type(unit)
        if (!unit.isDead && !unit.isHeld && unit.done has Done.MOVED && type.flags1 has TypeFlag.NOT_AFTER_MOVE) {
            unit.flags = unit.flags or Flag.ACTED
        }
        if (unit.flags2 has TypeFlag.REPAIRS_ITSELF) {
            val inside = if (unit.isCarrier) state.cargos[unit.cargo].units(0).map(units::get) else emptyList()
            for (other in inside + unit) other.getOneBack(state.type(other))
        }
        unit.done = 0
        unit.target = 0
        unit.other = 0
        unit.holder = 0
        unit.order = 0
    }

    private fun BattleUnit.getOneBack(type: UnitType) {
        if (type.flags1 has TypeFlag.COUNTS_AIR) {
            if (menAir < type.groupAir) menAir++
        } else if (men < type.group) {
            men++
        }
    }

    private fun results(): List<Result>? {
        if (isHeadquartersTaken) {
            return listOf(0, 1).map { if (it == mover) Result.HEADQUARTERS_TAKEN else Result.HEADQUARTERS_LOST }
        }
        val fighting = units.filter { !it.isDead && !it.isNeutral && !(it.flags2 has (TypeFlag.WORTHLESS or TypeFlag.MAN_BUILT)) }
        val isGone = listOf(0, 1).map { side -> fighting.none { it.side == side } }
        return when {
            isGone.all { it } -> List(2) { Result.BOTH_GONE }
            isGone.any { it } -> isGone.map { if (it) Result.LOST else Result.WON }
            else -> null
        }
    }

    private companion object {
        const val MOST_XP = 6
        const val DEEPEST = 5
        const val WORTH_OF_TAKEN = 5
    }
}

/** What a transport carries is where the transport is. */
internal fun BattleState.moveCargo(transport: BattleUnit, side: Int) {
    val cargo = cargos[transport.cargo]
    for (n in cargo.units(side)) units[n].pos[side] = transport.pos[side]
    cargo.places[0] = transport.pos[side]
}
