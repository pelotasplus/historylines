package dev.pelotasplus.historyline.computer

import dev.pelotasplus.historyline.computer.Knowledge.Companion.FAR
import dev.pelotasplus.historyline.rules.BattleUnit
import dev.pelotasplus.historyline.rules.Hexes
import dev.pelotasplus.historyline.rules.Holder
import dev.pelotasplus.historyline.rules.LAST_UNIT
import dev.pelotasplus.historyline.rules.NO_UNIT
import dev.pelotasplus.historyline.rules.TypeFlag
import dev.pelotasplus.historyline.rules.has
import dev.pelotasplus.historyline.rules.sameSide

/** [place]: a cell, or a unit to escort or to fetch; null for a cell beyond the map. */
internal class Goal(var value: Int, val place: Int?, val kind: Kind) {
    enum class Kind { TAKE, ESCORT, GUARD, FETCH }
}

/** Values the enemies and looks for goals. The threats stay in the jobs of the enemy's units. */
internal class Assessment(private val known: Knowledge) {
    private val state = known.state
    private val side = known.side
    private val units = known.units
    private val moves = known.moves
    private var pressure = 1

    fun goals(): List<Goal> {
        comparePowers()
        valueThreats()
        return placesToTake() + cellsToGuard() + unitsToFetch()
    }

    private fun comparePowers() {
        var mine = 0
        var theirs = 0
        units.forEachIndexed { n, unit ->
            if (unit.isDead || unit.isNeutral) return@forEachIndexed
            if (known.isMine(unit)) {
                mine += power(unit)
                clearJob(n, unit)
            } else {
                theirs += power(unit)
                moves[n].threat = -1
                moves[n].reach = -1
            }
        }
        pressure = if (mine * 2 <= theirs) 3 else if (mine < theirs) 2 else 1
    }

    private fun power(unit: BattleUnit): Int {
        val type = known.type(unit)
        val factor = (unit.men / 2 + 1) * (unit.xp + 1) * (type.armour / 8)
        return listOf(type.hitGround, type.hitWater, type.hitAir).sumOf { (factor * it shr 5).toShort().toInt() }
    }

    private fun clearJob(n: Int, unit: BattleUnit) {
        val job = moves[n]
        if (job.kind == Job.HOME) return
        if (job.kind == Job.REPAIR_FAR && known.repairPlaces().any { known.lengthTo(it, n) != null }) return
        if (unit.isCarrier && state.cargos[unit.cargo].units(side).any { units[it].flags2 has TypeFlag.MAN_BUILT }) {
            retreat(n, unit)
            return
        }
        job.set(Job.NONE, 0, -1)
        known.attacks[n].set(Job.NONE, 0, -1)
    }

    private fun retreat(n: Int, unit: BattleUnit) {
        val hexes = known.hexes
        var nearest = FAR
        var place = state.headquarters[side].cell
        for (factory in state.factories) {
            if (factory.isDead || !sameSide(factory.flags, side) || known.lengthTo(factory.cell, n, overEnemies = false) == null) continue
            // the original forgets to halve the offsets
            val (from, to) = unit.pos[side] - 1 to factory.places[0]
            val distance = Hexes.distance(hexes.column(to), hexes.row(to), hexes.column(from), hexes.row(from))
            if (distance < nearest) {
                nearest = distance
                place = factory.cell
            }
        }
        known.give(n, Job.RETREAT, 2 * place, 400)
    }

    private fun valueThreats() {
        val home = state.headquarters[side].cell
        units.forEachIndexed { n, unit ->
            if (unit.isRear || !known.isTheirs(unit) || unit.isDead) return@forEachIndexed
            val type = known.type(unit)
            val role = known.role(unit)
            var value = role.value + 10 * (6 - unit.xp)
            if (type.targets has Knowledge.WEAPONLESS) value += 50
            if (!(type.flags2 has TypeFlag.WORTHLESS)) value += 25 * listOf(type.hitAir, type.hitWater, type.hitGround).count { it == 0 }
            if (unit.isCarrier) value += state.cargos[unit.cargo].units(side).sumOf { known.role(units[it]).value }
            if (role.flags has Role.CAPTURES) {
                val speed = if (unit.isHeld) known.type(units[carrierOf(unit)]).moves else type.moves
                if (known.hexes.distance(home, known.cell(unit)) < speed) {
                    value += CLOSE_TO_HOME
                    pressure += 2
                    alarm(unit)
                }
            }
            moves[n].threat += value
        }
    }

    /** The original looks there also for units in buildings, where it finds one that has nothing to do with it. */
    private fun carrierOf(unit: BattleUnit): Int =
        if (unit.cargo < 0x80) state.cargos[unit.cargo].unit else units.last().slot

    /**
     * Meant for the enemies beside the unit. The original halves its offset once too often: it looks at cells
     * far away and, if the result is odd, takes the ground of the next cell for a unit.
     */
    private fun alarm(unit: BattleUnit) {
        val wrong = unit.pos[side] - 1 shr 1
        for (near in known.hexes.neighbours(wrong shr 1)) {
            if (near == null) continue
            val there = if (wrong and 1 == 0) known.unitAt(near) else if (near + 1 < known.hexes.size) state.maps[side].ground(near + 1) else NO_UNIT
            if (there <= LAST_UNIT && known.isTheirs(units[there])) moves[there].threat += CLOSE_TO_HOME
        }
    }

    private fun hasRole(side: Int, flags: Int) =
        units.any { sameSide(it.flags, side) && !it.isDead && known.role(it).flags has flags }

    private fun placesToTake(): List<Goal> {
        if (!hasRole(side, Role.CAPTURES)) return emptyList()
        val home = state.headquarters[1 - side]
        fun List<Holder>.toTake() = filter { !it.isDead && !sameSide(it.flags, side) }
        fun Holder.value() = worth * 110 + 20 * units(side).size
        fun goal(value: Int, holder: Holder) = Goal(value.toShort().toInt(), holder.cell, Goal.Kind.TAKE)
        return listOf(Goal(home.worth * 10, home.cell, Goal.Kind.TAKE)) +
            state.factories.toTake().map { goal(it.value() + it.yields[side] / 10 * 20, it) } +
            state.depots.toTake().map { goal(it.value(), it) }
    }

    private fun cellsToGuard(): List<Goal> {
        if (!hasRole(1 - side, Role.CAPTURES)) return emptyList()
        val count = minOf(pressure, if (state.forces[side].units < 10) 1 else 6)
        val around = known.hexes.neighbours(state.headquarters[side].cell)
        return List(count) { i -> Goal((count - i) * 30 + 120, around[state.tables.guards[i]], Goal.Kind.GUARD) }
    }

    private fun unitsToFetch(): List<Goal> {
        if (!hasRole(side, Role.CARRIES_BUILT)) return emptyList()
        return units.indices.filter { n -> units[n].let { !it.isDead && it.flags2 has TypeFlag.MAN_BUILT && it.isNeutral } }
            .map { Goal(200, it, Goal.Kind.FETCH) }
    }

    private companion object {
        const val CLOSE_TO_HOME = 300
    }
}
