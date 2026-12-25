package dev.pelotasplus.historyline.computer

import dev.pelotasplus.historyline.computer.Knowledge.Companion.FAR
import dev.pelotasplus.historyline.rules.BattleUnit
import dev.pelotasplus.historyline.rules.Flag
import dev.pelotasplus.historyline.rules.GroundFlag
import dev.pelotasplus.historyline.rules.LAST_UNIT
import dev.pelotasplus.historyline.rules.Orders
import dev.pelotasplus.historyline.rules.TypeFlag
import dev.pelotasplus.historyline.rules.avoids
import dev.pelotasplus.historyline.rules.has
import dev.pelotasplus.historyline.rules.sameSide

/** Gives every unit a job. Where candidates are equal the first unit wins, so the order of the loops matters. */
internal class Planning(private val known: Knowledge, private val orders: Orders) {
    private val side = known.side
    private val units = known.units
    private val moves = known.moves
    private val attacks = known.attacks
    private val hexes = known.hexes

    /** Hands back every now and then, for it takes long. */
    fun plan(goals: List<Goal>): Sequence<Unit> = sequence {
        val open = goals.toMutableList()
        for (kind in Goal.Kind.entries) while (true) {
            val goal = open.filter { it.kind == kind && it.value > 0 }.maxByOrNull { it.value } ?: break
            open -= goal
            when (kind) {
                Goal.Kind.TAKE -> capture(goal)?.let { open += it }
                Goal.Kind.ESCORT -> escort(goal)
                Goal.Kind.GUARD -> guard(goal)
                Goal.Kind.FETCH -> transport(goal.place!!, goal.value, Job.RETREAT, units[goal.place].pos[side])
            }
            yield(Unit)
        }
        repair()
        findWeakSpots()
        shell()
        gangs()
        with(Followers()) { send() }
    }

    private fun isOnMap(unit: BattleUnit) = !unit.isDead && !unit.isHeld

    // ---- goals

    /** Notes how far the units have to go, and returns them. */
    private fun measure(found: List<Int>, goal: Int?): List<Int> = found.onEach { n ->
        moves[n].reach = goal?.let { known.lengthTo(it, n) } ?: FAR
    }

    private fun nearest(found: List<Int>, isWanted: (Int) -> Boolean): Int? =
        found.filter { moves[it].reach < FAR && isWanted(it) }.minByOrNull { moves[it].reach }

    /** Returns the wish for an escort. */
    private fun capture(goal: Goal): Goal? {
        val found = units.indices.filter { n ->
            val unit = units[n]
            isOnMap(unit) && !unit.isLong && known.role(unit).flags has Role.CAPTURES && known.isMine(unit) && moves[n].value < goal.value
        }
        val unit = nearest(measure(found, goal.place)) { moves[it].value < goal.value - moves[it].reach } ?: return null
        val value = goal.value - moves[unit].reach
        known.give(unit, Job.GO, 2 * goal.place!!, value)
        return Goal(value - 10, unit, Goal.Kind.ESCORT).takeIf { known.role(units[unit]).flags has Role.WANTS_ESCORT }
    }

    private fun escort(goal: Goal) {
        val leader = units[goal.place!!]
        val found = units.indices.filter { n ->
            val unit = units[n]
            isOnMap(unit) && !unit.isRear && known.isMine(unit) && moves[n].value < goal.value &&
                known.role(unit).flags has (leader.flags and Role.ESCORTS)
        }
        measure(found, known.cell(leader))
        repeat(known.role(leader).escorts) {
            val unit = nearest(found) { moves[it].value < goal.value } ?: return
            known.give(unit, Job.FOLLOW, goal.place, goal.value)
            goal.value -= goal.value / 3
        }
    }

    private fun guard(goal: Goal) {
        fun fits(n: Int) = known.isMine(units[n]) && moves[n].value < goal.value && known.role(units[n]).flags has Role.GUARD
        val cell = goal.place
        // beyond the map the original reads its first byte, a ground
        val there = if (cell != null) known.unitAt(cell) else known.state.maps[side].ground(0)
        if (there <= LAST_UNIT && fits(there) && known.isOurs(units[there])) {
            known.give(there, Job.STAY, if (cell == null) 0xFFFF else 2 * cell, goal.value)
            return
        }
        val found = units.indices.filter { !units[it].isRear && isOnMap(units[it]) && fits(it) }
        val unit = nearest(measure(found, cell)) { true } ?: return
        known.give(unit, Job.GO, 2 * cell!!, goal.value)
    }

    private suspend fun SequenceScope<Unit>.repair() {
        // the others are never looked at
        val place = known.repairPlaces().lastOrNull() ?: return
        for (n in units.indices) {
            val unit = units[n]
            if (!isOnMap(unit) || unit.flags has (Flag.LONG or Flag.WATER) || !known.isMine(unit) || unit.men >= known.type(unit).group) continue
            repair(n, place)
            yield(Unit)
        }
    }

    private fun repair(n: Int, place: Int) {
        val unit = units[n]
        val value = if (unit.men < 5 && unit.xp > 1) 70 + 10 * unit.xp else 15
        val length = known.lengthTo(place, n, overEnemies = false)
        if (length != null && length <= known.type(unit).moves) {
            if (moves[n].value < 2 * value) known.give(n, Job.GO, 2 * place, 2 * value)
        } else if (moves[n].value < value && !(known.role(unit).flags has Role.TRANSPORT)) {
            transport(n, value, Job.REPAIR_FAR, 2 * place)
        }
    }

    // ---- against the enemy

    private fun findWeakSpots() = units.forEachIndexed { n, unit ->
        if (unit.isRear || !known.isTheirs(unit) || !isOnMap(unit)) return@forEachIndexed
        val type = known.type(unit)
        moves[n].reach = (if (type.targets has Knowledge.WEAPONLESS) HARMLESS else 0) or (if (type.hitAir == 0) NOT_AIR else 0) or
            (if (type.hitWater == 0) NOT_WATER else 0) or (if (type.hitGround == 0) NOT_GROUND else 0)
    }

    private fun shell() = units.forEachIndexed { n, unit ->
        if (unit.isRear || !known.isOurs(unit) || !isOnMap(unit) || unit.flags has Flag.ACTED || !(known.role(unit).flags has Role.ARTILLERY)) {
            return@forEachIndexed
        }
        val here = known.cell(unit)
        val target = known.movement.targets(n, here, side).sortedWith(compareBy(hexes::column, hexes::row))
            .maxByOrNull { moves[known.unitAt(it)].threat }?.takeIf { moves[known.unitAt(it)].threat > -1 } ?: return@forEachIndexed
        moves[n].set(Job.STAY, 2 * here, 100)
        attacks[n].set(Job.SHELL, 2 * target, 100)
    }

    /** Several units against one, the most dangerous enemy first. */
    private suspend fun SequenceScope<Unit>.gangs() {
        while (true) {
            val target = units.indices.filter { n ->
                val unit = units[n]
                !unit.isRear && known.isTheirs(unit) && isOnMap(unit) && !unit.isNeutral && moves[n].threat > -1 && moves[n].reach >= 0
            }.maxByOrNull { moves[it].threat } ?: return
            Gang(target).gather()
            moves[target].reach = -1
            yield(Unit)
        }
    }

    private inner class Gang(private val target: Int) {
        private val enemy = units[target]
        private val threat = moves[target].threat
        private val around = hexes.neighbours(known.cell(enemy))
        private val free = BooleanArray(6)
        private val isTaken = BooleanArray(6)
        private val chosen = arrayOfNulls<Int>(6)
        private val candidates = List(6) { mutableListOf<Int>() }
        private var count = 0

        fun gather() {
            findCandidates()
            lookAtCells()
            if (free.none { it }) return
            takeWhoeverIsSafe()
            takePairs()
            takeBetween()
            for (i in 0..5) if (count < MOST) first(i)?.let { take(i, it) }
            chosen.forEachIndexed { i, unit -> if (unit != null) send(unit, around[i]!!) }
        }

        private fun findCandidates() {
            val open = around.map { it != null && !known.isSurrounded(it) }
            units.forEachIndexed { n, unit ->
                if (unit.isRear || isTooWeak(unit) || !known.isOurs(unit) || !isOnMap(unit)) return@forEachIndexed
                val type = known.type(unit)
                val here = known.cell(unit)
                if (moves[n].value >= threat || hexes.distance(here, known.cell(enemy)) >= type.moves / 2 ||
                    !(type.targets and Flag.TARGETS has enemy.flags) || type.targets has TypeFlag.NOT_BESIDE
                ) return@forEachIndexed
                val reach = known.movement.reach(n, here, unit.moves, side, unit.avoids(side))
                for (i in 0..5) {
                    val near = around[i]
                    if (near == null || !open[i] || candidates[i].size >= MOST_CANDIDATES) continue
                    if (near == here || near in reach && isRoomFor(unit, near)) candidates[i] += n
                }
            }
        }

        private fun isTooWeak(unit: BattleUnit) = unit.men - enemy.men < -2 && unit.xp < 3

        private fun isRoomFor(unit: BattleUnit, cell: Int): Boolean {
            val ground = known.groundAt(cell)
            return known.unitAt(cell) > LAST_UNIT && !(ground has GroundFlag.BUILDING) &&
                !(unit.isFlying && ground has GroundFlag.NOT_AIR) && moves.none { it.goal == 2 * cell }
        }

        private fun lookAtCells() = around.forEachIndexed { i, cell ->
            if (cell == null || known.isSurrounded(cell)) return@forEachIndexed
            isTaken[i] = units.indices.any { n -> isOnMap(units[n]) && known.isMine(units[n]) && moves[n].kind != Job.NONE && moves[n].goal == 2 * cell }
            free[i] = !isTaken[i]
        }

        private fun take(i: Int, unit: Int) {
            chosen[i] = unit
            free[i] = false
            isTaken[i] = true
            candidates[i].clear()
            count++
        }

        private fun first(i: Int): Int? = candidates[i].firstOrNull { it !in chosen }

        /** Those the enemy cannot hit. */
        private fun takeWhoeverIsSafe() {
            val weak = moves[target].reach
            for (i in 0..5) if (free[i] && count < MOST) candidates[i].firstOrNull { n ->
                val flags = units[n].flags
                n !in chosen && threat > moves[n].value && (weak has HARMLESS || weak has NOT_AIR && flags has Flag.AIR ||
                    weak has NOT_GROUND && flags has Flag.GROUND || weak has NOT_WATER && flags has Flag.WATER)
            }?.let { take(i, it) }
        }

        /** On opposite sides. */
        private fun takePairs() {
            for (i in 0..5) {
                val j = (i + 3) % 6
                if (count >= MOST) return
                if (isTaken[i] && free[j]) {
                    first(j)?.let { take(j, it) }
                } else if (free[i] && free[j]) {
                    val one = candidates[i].lastOrNull { it !in chosen } ?: continue
                    val two = candidates[j].lastOrNull { it !in chosen && it != one } ?: continue
                    take(i, one)
                    take(j, two)
                }
            }
        }

        private fun takeBetween() {
            for (i in 0..5) if (free[i] && isTaken[(i + 1) % 6] && isTaken[(i + 5) % 6] && count < MOST) first(i)?.let { take(i, it) }
        }

        private fun send(unit: Int, cell: Int) {
            val isThere = known.cell(units[unit]) == cell
            moves[unit].set(if (isThere) Job.STAY else Job.GANG, 2 * cell, threat)
            attacks[unit].set(Job.ATTACK, 2 * known.cell(enemy), threat)
        }
    }

    // ---- everybody else

    private inner class Followers {
        suspend fun SequenceScope<Unit>.send() {
            moves.forEach { it.reach = FAR }
            units.forEachIndexed { n, unit ->
                if (unit.isRear || !isOnMap(unit) || unit.flags2 has TypeFlag.WORTHLESS || known.role(unit).flags has Role.TRANSPORT ||
                    !known.isMine(unit) || moves[n].kind != Job.NONE
                ) return@forEachIndexed
                measureAll(n)
                if (!toEnemy(n) && !toFriend(n)) transport(n, 0x46, Job.HOME, 2 * known.state.headquarters[side].cell)
                yield(Unit)
            }
        }

        private fun measureAll(n: Int) {
            val here = known.cell(units[n])
            units.forEachIndexed { i, other ->
                if (!isOnMap(other) || other.isNeutral || other.flags2 has TypeFlag.WORTHLESS || i == n) return@forEachIndexed
                moves[i].reach = hexes.distance(here, if (known.isMine(other)) moves[i].goal shr 1 else known.cell(other))
            }
        }

        private fun toEnemy(n: Int): Boolean {
            val targets = known.type(units[n]).targets and Flag.TARGETS
            while (true) {
                val enemy = units.indices.filter { i ->
                    val other = units[i]
                    isOnMap(other) && sameSide(other.flags, 1 - side) && moves[i].threat > -1 && moves[i].reach < FAR && targets has other.flags
                }.maxByOrNull { moves[it].threat } ?: return false
                val goal = known.cell(units[enemy])
                if (known.lengthTo(goal, n) != null) {
                    known.give(n, Job.GO, 2 * goal, 10)
                    return true
                }
                moves[enemy].reach = FAR
            }
        }

        private fun toFriend(n: Int): Boolean {
            while (true) {
                val friend = units.indices.filter { i ->
                    val other = units[i]
                    isOnMap(other) && !(known.role(other).flags has Role.TRANSPORT) && known.isMine(other) && moves[i].value > 10 &&
                        moves[i].reach < FAR && moves[i].kind !in NOT_FOLLOWED
                }.minByOrNull { moves[it].reach } ?: return false
                val goal = moves[friend].goal
                if (known.lengthTo(goal shr 1, n) != null) {
                    known.give(n, Job.GO, goal, 10)
                    return true
                }
                moves[friend].reach = FAR
            }
        }
    }

    /** Into a transport that goes there, into a free one, or calls one. [goal] is a place as jobs have it. */
    private fun transport(n: Int, value: Int, errand: Int, goal: Int) {
        val unit = units[n]
        val here = known.cell(unit)
        if (!(unit.flags2 has TypeFlag.MAN_BUILT)) {
            val cells = orders.goals(n, side, known.movement.reach(n, here, unit.moves, side, 0))
            for (kind in listOf(errand, Job.NONE)) for (cell in cells) {
                val there = known.unitAt(cell)
                if (there > LAST_UNIT || moves[there].kind != kind) continue
                known.give(n, Job.BOARD, 2 * cell, value)
                if (kind == Job.NONE) known.give(there, errand, goal, value) else moves[there].value += value
                return
            }
        }
        units.forEachIndexed { i, other ->
            if (!isOnMap(other) || !other.isCarrier || moves[i].value >= value || !known.isOurs(other) ||
                !(known.role(other).flags has Role.TRANSPORT) || moves[i].kind in BUSY ||
                !(unit.flags2 has (known.state.cargos[other.cargo].flags and TypeFlag.CARGO_CLASSES))
            ) return@forEachIndexed
            if (known.lengthTo(here, i) != null) {
                known.give(i, Job.FETCH, 2 * here, value)
                return
            }
        }
    }

    private companion object {
        const val HARMLESS = 1
        const val NOT_AIR = 2
        const val NOT_WATER = 4
        const val NOT_GROUND = 8
        const val MOST = 4
        const val MOST_CANDIDATES = 20
        val NOT_FOLLOWED = setOf(Job.NONE, 8, Job.BOARD, Job.REPAIR)
        val BUSY = setOf(Job.REPAIR_FAR, Job.RETREAT, Job.FETCH, Job.HOME)
    }
}
