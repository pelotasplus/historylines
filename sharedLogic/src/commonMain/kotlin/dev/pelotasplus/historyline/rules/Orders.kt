package dev.pelotasplus.historyline.rules

/** [text]: what the original says to it, a number of GAME.TXT; null where it says nothing. */
internal class Answer(val isDone: Boolean, val text: Int? = null)

/**
 * What the sides may do and what it does at once, on their own view only. [moveLimit] by side.
 * Whose phase it is and who has acted already is the business of the menu around the cursor.
 */
internal class Orders(internal val state: BattleState, private val moveLimit: List<Int?>) {
    private val hexes = state.hexes
    private val units = state.units
    private val movement = Movement(state)

    /** From its cell, or out of its building or transport. Either half of a long unit stands for the whole. */
    fun reachOf(unit: Int, side: Int): Reach =
        if (units[unit].isHeld) outside(unit, side) { it.reach } ?: throw IllegalArgumentException("Unit $unit is nowhere")
        else reachOnMap(state.front(unit), side)

    fun goalsOf(unit: Int, side: Int): List<Int> =
        if (units[unit].isHeld) outside(unit, side) { goals(unit, side, it.reach) }.orEmpty()
        else state.front(unit).let { goals(it, side, reachOnMap(it, side)) }

    /** Enemies, places for a depot, or cells to dig. Each half of a long unit has its own. */
    fun targetsOf(unit: Int, side: Int): Set<Int> = units[unit].let {
        when {
            it.flags2 has TypeFlag.BUILDS_DEPOT -> movement.depotPlaces(unit, side).toSet()
            it.flags2 has TypeFlag.DIGS -> movement.trenchPlaces(unit, side).toSet()
            else -> movement.targets(unit, it.cell(side), side)
        }
    }

    fun reachOnMap(unit: Int, side: Int) =
        units[unit].let { movement.reach(unit, it.cell(side), it.moves, side, it.avoids(side)) }

    fun goals(unit: Int, side: Int, reach: Reach): List<Int> =
        reach.cells.filter { mayStop(unit, it, side) }.take(Movement.MAX_NODES)

    fun mayStop(unit: Int, cell: Int, side: Int) = check(cell, unit, side).refusal == null

    fun isAtLimit(side: Int) = moveLimit[side].let { it != null && state.attackers[side].size >= it }

    // ---- moving

    private class Goal(val refusal: Int?, val order: Int = Order.MOVE, val slot: Int = 0, val holder: Holder? = null)

    private fun check(cell: Int, index: Int, side: Int): Goal {
        val unit = units[index]
        val type = state.type(unit)
        val cargo = if (unit.isCarrier) state.cargos[unit.cargo] else null
        fun Holder.slot(): Int? = inside[side].indexOfFirst { it > LAST_UNIT }.takeIf { free ->
            free >= 0 && (cargo == null || freeSlots(side) > cargo.units(side).size)
        }

        val there = state.maps[side].unit(cell)
        if (there <= LAST_UNIT) {
            val other = units[state.front(there)]
            if (!sameSide(other.flags, side)) return Goal(ENEMY_THERE)
            if (!other.isCarrier) return Goal(TAKEN)
            val transport = state.cargos[other.cargo]
            if (!(unit.flags2 has (transport.flags and TypeFlag.CARGO_CLASSES)) || other.flags has Flag.ACTED) return Goal(DOES_NOT_FIT)
            val weight = type.weight + transport.weight(side) + (cargo?.weight(side) ?: 0)
            val slot = transport.slot()
            if (slot == null || weight > state.type(other).room) return Goal(FULL)
            return Goal(null, Order.LOAD, slot, transport)
        }
        val ground = state.ground(side, cell)
        buildingAt(cell, ground.flags)?.let { building ->
            if (!sameSide(building.flags, side) || building.isNeutral) return Goal(null, Order.CAPTURE, 0, building)
            return Goal(null, Order.ENTER, building.slot() ?: return Goal(FULL), building)
        }
        if (!(type.classes has ground.classes) || unit.isFlying && ground.flags has GroundFlag.NOT_AIR) return Goal(WRONG_GROUND)
        return Goal(null)
    }

    private fun Holder.weight(side: Int) = units(side).sumOf { state.type(units[it]).weight }

    private fun buildingAt(cell: Int, ground: Int): Holder? {
        fun List<Holder>.here() = first { !it.isDead && 2 * cell in it.places }
        return when {
            ground has GroundFlag.FACTORY -> state.factories.here()
            ground has GroundFlag.DEPOT -> state.depots.here()
            ground has GroundFlag.HEADQUARTERS -> state.headquarters[ground and Flag.SIDE_1]
            else -> null
        }
    }

    /** For a unit on the map; the goal may be a building or a transport. */
    fun move(unit: Int, to: Int, side: Int): Answer {
        if (isAtLimit(side)) return Answer(false, NO_MOVES_LEFT)
        val front = state.front(unit)
        val reach = reachOnMap(front, side)
        if (reach.cells.size <= 1) return Answer(false, CANNOT_MOVE)
        return go(front, to, side, reach, NO_UNIT)
    }

    /** Out of its building or transport. */
    fun leave(unit: Int, to: Int, side: Int): Answer {
        if (isAtLimit(side)) return Answer(false, NO_MOVES_LEFT)
        return outside(unit, side, isOrder = true) { it.goTo(to) } ?: Answer(false)
    }

    /** As the computer does it: to the first cell where the unit may stop, and never out of a neutral building. */
    fun leave(unit: Int, side: Int): Answer {
        if (holderOf(unit, side)?.isNeutral != false) return Answer(false)
        val answer = outside(unit, side, isOrder = true) { way -> goals(unit, side, way.reach).firstOrNull()?.let { way.goTo(it) } }
        return answer ?: Answer(false)
    }

    fun holderOf(unit: Int, side: Int): Holder? =
        listOf(state.factories, state.depots, state.cargos, state.headquarters).flatten().firstOrNull { !it.isDead && unit in it.inside[side] }

    /** A unit on the cell of its building or transport, with its slot empty, before it has a goal. */
    class Leaving(val unit: Int, val holder: Holder, val reach: Reach)

    fun takeOut(unit: Int, side: Int): Leaving {
        val holder = requireNotNull(holderOf(unit, side)) { "Unit $unit is in no building" }
        holder.inside[side][holder.inside[side].indexOf(unit)] = NO_UNIT
        val reach = reachOut(unit, holder.cell, side)
        state.maps[side].setUnit(holder.cell, unit)
        return Leaving(unit, holder, reach)
    }

    fun putBack(leaving: Leaving, slot: Int, side: Int) {
        val holder = leaving.holder
        state.maps[side].setUnit(holder.cell, if (holder.isTransport) holder.unit else INSIDE)
        units[leaving.unit].pos[side] = holder.places[0]
        holder.inside[side][slot] = leaving.unit
    }

    private fun reachOut(index: Int, cell: Int, side: Int): Reach {
        val unit = units[index]
        unit.pos[side] = 2 * cell + 1
        val avoid = foreignBuildings(side) or if (unit.flags2 has TypeFlag.MAN_BUILT) NOT_FOR_MAN_BUILT else 0
        return movement.reach(index, cell, if (unit.flags2 has TypeFlag.BALLOON) POINTS_OUT_BALLOON else POINTS_OUT, side, avoid)
    }

    private class WayOut(val reach: Reach, val goTo: (Int) -> Answer)

    /** Stands the unit on the cell of its building or transport while [block] runs, and puts it back unless it has gone. */
    private fun <T> outside(index: Int, side: Int, isOrder: Boolean = false, block: (WayOut) -> T): T? {
        val holder = holderOf(index, side) ?: return null
        val unit = units[index]
        val map = state.maps[side]
        val inside = holder.inside[side]
        val slot = inside.indexOf(index)
        val kept = unit.pos[side]
        val cell = holder.cell
        val before = map.unit(cell)
        inside[slot] = NO_UNIT
        var hasGone = false
        val reach = reachOut(index, cell, side)
        map.setUnit(cell, index)
        val result = block(WayOut(reach) { to ->
            map.setUnit(cell, before)
            go(index, to, side, reach, before).also { hasGone = it.isDone }
        })
        if (!hasGone) {
            map.setUnit(cell, if (isOrder && !holder.isTransport) INSIDE else before)
            inside[slot] = index
            unit.pos[side] = kept
        }
        return result
    }

    private fun go(unit: Int, to: Int, side: Int, reach: Reach, covered: Int): Answer {
        val way = way(unit, to, side, reach)
        if (way.cells.isEmpty()) return Answer(false, way.refusal)
        val walk = Walk(unit, way, side, covered)
        while (true) walk.step()?.let { return it }
    }

    /** From the goal back to the start; without cells if there is none. */
    class Way(val cells: List<Int>, val refusal: Int? = null)

    /** For a front half or a whole that stands on the map. */
    fun way(index: Int, to: Int, side: Int, reach: Reach): Way {
        val unit = units[index]
        val from = unit.cell(side)
        if (to !in 0 until hexes.size || to !in reach || to == from) return Way(emptyList())
        if (unit.isFlying && state.ground(side, to).flags has GroundFlag.NOT_AIR) return Way(emptyList())
        check(to, index, side).refusal?.let { return Way(emptyList(), it) }
        return movement.way(index, from, to, side) { it in reach }?.let { Way(it) } ?: Way(emptyList(), TOO_FAR)
    }

    /** [covered] is what the unit leaves behind on its first cell. */
    inner class Walk(val index: Int, way: Way, val side: Int, covered: Int) {
        private val cells = way.cells
        private var left = cells.size - 1
        private val unit = units[index]
        private val rear = if (unit.isLong) units[index + 1] else null
        private val map = state.maps[side]
        private var underFront = covered
        private var underRear = NO_UNIT

        init {
            state.attackers[side] += index
            unit.target = unit.pos[side]
        }

        /** One hex further; [show] gets each cell that has changed. Null until the goal is reached. */
        fun step(show: (Int) -> Unit = {}): Answer? {
            val from = unit.cell(side)
            val to = cells[--left]
            val goal = if (left == 0) check(to, index, side) else null
            val behind = if (rear == null) from else rear.cell(side)
            map.setUnit(behind, if (rear == null) underFront else underRear)
            show(behind)
            underRear = underFront
            underFront = map.unit(to)
            map.setUnit(to, index)
            unit.dir[side] = hexes.direction(from, to)
            unit.pos[side] = 2 * to + 1
            show(to)
            if (rear != null) {
                map.setUnit(from, index + 1)
                rear.dir[side] = unit.dir[side]
                rear.pos[side] = 2 * from + 1
                show(from)
            }
            if (unit.isCarrier) state.moveCargo(unit, side)
            if (goal == null) return null
            unit.order = goal.order
            unit.done = unit.done or Done.MOVED
            unit.flags = unit.flags and (Flag.HELD or Flag.CHOSEN).inv() or Flag.ACTED
            arrive(index, goal, to, underFront, side)
            if (rear != null) rear.flags = rear.flags and Flag.CHOSEN.inv() or Flag.ACTED
            return Answer(true, HAS_MOVED)
        }
    }

    private fun arrive(index: Int, goal: Goal, to: Int, there: Int, side: Int) {
        val unit = units[index]
        val map = state.maps[side]
        val holder = goal.holder
        if (holder == null) {
            unit.other = 0
            unit.holder = 0
            unit.slot = 0
            unit.keptFlags = 0
            return
        }
        unit.holder = numberOf(holder)
        if (goal.order == Order.CAPTURE) {
            unit.other = 0
            unit.keptFlags = holder.flags
            return
        }
        unit.flags = unit.flags or Flag.HELD
        unit.slot = goal.slot
        holder.inside[side][goal.slot] = index
        if (unit.isCarrier) unload(state.cargos[unit.cargo], holder, side)
        if (goal.order == Order.LOAD) {
            unit.other = there
            map.setUnit(to, there)
        } else {
            unit.keptFlags = holder.flags
            map.setUnit(to, INSIDE)
            unit.pos[side] = holder.places[0]
        }
    }

    private fun numberOf(holder: Holder) =
        listOf(state.factories, state.depots, state.headquarters, state.cargos).firstNotNullOf { all -> all.indexOf(holder).takeIf { it >= 0 } }

    private fun unload(from: Holder, into: Holder, side: Int) {
        for (slot in from.inside[side].indices) {
            val unit = from.inside[side][slot]
            val free = into.inside[side].indexOfFirst { it > LAST_UNIT }
            if (unit > LAST_UNIT || free < 0) continue
            into.inside[side][free] = unit
            units[unit].pos[side] = into.places[0]
            from.inside[side][slot] = NO_UNIT
        }
    }

    // ---- attacking and digging

    fun reasonForNoTargets(unit: Int): Int = units[unit].let {
        when {
            it.flags2 has TypeFlag.BUILDS_DEPOT -> if (it.cargo == 0) NO_CHARGE else NO_PLACE_FOR_DEPOT
            it.flags2 has TypeFlag.DIGS -> NOTHING_TO_DIG
            else -> NO_TARGET
        }
    }

    /** [target] is a cell. Depot builders and diggers never attack: they lay and finish depots and dig trenches. */
    fun attack(unit: Int, target: Int, side: Int): Answer {
        val me = units[unit]
        val builds = me.flags2 has TypeFlag.BUILDS_DEPOT
        val digs = me.flags2 has TypeFlag.DIGS
        if (isAtLimit(side)) return Answer(false, NO_MOVES_LEFT)
        val targets = targetsOf(unit, side)
        if (builds && me.cargo == 0 || targets.isEmpty()) return Answer(false, reasonForNoTargets(unit))
        if (target !in targets) return Answer(false, NOT_A_TARGET)
        val (order, text) = when {
            builds && state.maps[side].ground(target) == Tile.foundation[0] -> {
                if (state.usedDepots >= BattleState.STORES) return Answer(false, TOO_MANY_DEPOTS)
                Order.DEPOT to DEPOT_BEGUN
            }
            builds -> Order.FOUNDATION to DEPOT_BEGUN
            digs -> Order.TRENCH to TRENCH_BEGUN
            else -> Order.ATTACK to WILL_ATTACK
        }
        me.target = 2 * target
        me.order = order
        me.flags = me.flags or Flag.ACTED
        if (me.isLong) units[if (me.isRear) unit - 1 else unit + 1].run { flags = flags or Flag.ACTED }
        if (order == Order.ATTACK) {
            me.done = Done.ATTACKED
            state.attackers[side] += unit
        }
        return Answer(true, text)
    }

    // ---- in buildings

    fun repair(unit: Int, side: Int): Answer {
        val me = units[unit]
        val group = state.type(me).group
        val builds = me.flags2 has TypeFlag.BUILDS_DEPOT
        val price = if (builds) REPAIR_OF_BUILDER else REPAIR
        if (price > state.raw[side]) return Answer(false, TOO_POOR)
        if (me.men == group && (!builds || me.cargo == BattleState.CHARGES)) return Answer(false, NOT_NEEDED)
        state.raw[side] -= price
        me.flags = me.flags or Flag.ACTED or Flag.REPAIRED
        me.men = group
        if (builds) me.cargo = BattleState.CHARGES
        return Answer(true, REPAIRED)
    }

    /** The types that can be built for [money]. */
    fun buildList(side: Int, money: Int = state.raw[side]): List<Int> {
        if (units.none { it.isDead }) return emptyList()
        val hasCargo = state.cargos.any { it.isDead }
        return state.types.filter {
            it.price <= money && state.isBuildable[it.number] && (hasCargo || !(it.flags has Flag.CARRIER)) &&
                it.number in if (side == 1) FIRST_FRENCH..state.types.lastIndex else 0..LAST_GERMAN
        }.map { it.number }
    }

    private fun lastFreeSlot(factory: Int, side: Int) = state.factories[factory].inside[side].indexOfLast { it > LAST_UNIT }

    /** The new unit, or null if it cannot be built or paid. The computer takes the last free slot. */
    fun build(type: Int, factory: Int, side: Int, slot: Int = lastFreeSlot(factory, side)): Int? {
        val holder = state.factories[factory]
        if (slot < 0 || holder.inside[side][slot] <= LAST_UNIT || type !in buildList(side)) return null
        val kind = state.types[type]
        val index = units.indexOfFirst { it.isDead }
        val pos = holder.places[0]
        units[index] = BattleUnit(
            kind.moves, 0, kind.group, kind.groupAir, kind.flags or side or Flag.HELD or Flag.BUILT or Flag.ACTED, kind.flags2, type,
            number = state.nextNumber(type, side),
            cargo = when {
                kind.flags has Flag.CARRIER -> state.newCargo(index, kind, pos, side)
                kind.flags2 has TypeFlag.BUILDS_DEPOT -> BattleState.CHARGES
                else -> NO_UNIT
            },
            pos = IntArray(2) { pos }, dir = IntArray(2) { firstDirection(side) },
        )
        holder.inside[side][slot] = index
        state.used++
        state.forces[side].units++
        state.raw[side] -= kind.price
        return index
    }

    /** Raw material a turn: the headquarters whoever holds it, factories and depots by owner. */
    fun income(side: Int): Int = state.headquarters[side].yields[side] +
        (state.depots + state.factories).filter { it.flags and (Flag.SIDE_1 or Flag.NEUTRAL) == side }.sumOf { it.yields[side] }

    companion object {
        const val ENEMY_THERE = 0x37
        const val HAS_MOVED = 0x38
        const val TAKEN = 0x39
        const val DOES_NOT_FIT = 0x3A
        const val FULL = 0x3B
        const val WRONG_GROUND = 0x40
        const val NOT_A_TARGET = 0x45
        const val DEPOT_BEGUN = 0x46
        const val TOO_MANY_DEPOTS = 0x47
        const val TOO_FAR = 0x48
        const val WILL_ATTACK = 0x49
        const val TOO_POOR = 0x4A
        const val NO_PLACE_FOR_DEPOT = 0x4B
        const val NO_CHARGE = 0x4C
        const val NO_TARGET = 0x4D
        const val NOT_NEEDED = 0x50
        const val REPAIRED = 0x51
        const val NO_MOVES_LEFT = 0x53
        const val CANNOT_MOVE = 0x54
        const val TRENCH_BEGUN = 0x6E
        const val NOTHING_TO_DIG = 0x6F

        private const val NOT_FOR_MAN_BUILT = 0x18
        private const val POINTS_OUT = 8
        private const val POINTS_OUT_BALLOON = 4
        private const val REPAIR = 15
        private const val REPAIR_OF_BUILDER = 50
        private const val LAST_GERMAN = 0x23
        private const val FIRST_FRENCH = 0x0A
    }
}
