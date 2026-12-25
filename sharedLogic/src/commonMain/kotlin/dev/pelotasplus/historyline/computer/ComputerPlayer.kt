package dev.pelotasplus.historyline.computer

import dev.pelotasplus.historyline.rules.GroundFlag
import dev.pelotasplus.historyline.rules.LAST_UNIT
import dev.pelotasplus.historyline.rules.Orders
import dev.pelotasplus.historyline.rules.TypeFlag
import dev.pelotasplus.historyline.rules.avoids
import dev.pelotasplus.historyline.rules.has
import dev.pelotasplus.historyline.rules.sameSide

/** Plays one side. It sees its own view only, but, as the original's does, the losses and repairs of all units. */
internal class ComputerPlayer(private val orders: Orders, private val side: Int, private val memories: Memories) {
    private val state = orders.state
    private val units = state.units
    private val hexes = state.hexes
    private val known = Knowledge(state, side, memories)
    private var goals = emptyList<Goal>()

    fun assess() {
        goals = Assessment(known).goals()
    }

    fun plan(): Sequence<Unit> = Planning(known, orders).plan(goals)

    /** Each has to be given before the next is asked for. Null means that it still looks for one, a frame of the original. */
    fun commands(attacks: Boolean): Sequence<Command?> = sequence {
        val jobs = if (attacks) memories.attacks else memories.moves
        units.forEachIndexed { n, unit -> if (!unit.isDead && known.isMine(unit)) jobs[n].reach = -1 }
        yield(null)
        askThoseInBuildings(attacks)
        yield(null)
        first(jobs)
        while (true) {
            yield(null)
            val next = units.indices.filter { n ->
                val unit = units[n]
                jobs[n].value > -1 && !unit.isDead && !unit.hasActed && known.isMine(unit) && jobs[n].kind != Job.NONE && jobs[n].reach < 0
            }.maxByOrNull { jobs[it].value } ?: break
            order(next, jobs[next])
        }
        yield(null)
        if (attacks) yieldAll(purchases())
        yield(Command.End)
    }

    private fun askThoseInBuildings(attacks: Boolean) {
        for (n in known.stores().flatMap { it.units(side) }) {
            val unit = units[n]
            if (unit.flags2 has (TypeFlag.WORTHLESS or TypeFlag.MAN_BUILT)) continue
            if (!attacks) {
                memories.moves[n].kind = Job.LEAVE
                memories.moves[n].value = 7
            } else if (known.money() >= Knowledge.REPAIR && unit.men < known.type(unit).group) {
                memories.attacks[n].kind = Job.REPAIR
                memories.attacks[n].value = 7
            }
        }
    }

    private suspend fun SequenceScope<Command?>.first(jobs: List<Job>) = units.forEachIndexed { n, unit ->
        val job = jobs[n]
        if (unit.isDead || !known.isMine(unit) || job.kind == Job.NONE) return@forEachIndexed
        yield(null)
        when (job.kind) {
            Job.GANG -> {
                yield(Command.Move(n, job.goal shr 1))
                job.finish(job.value)
            }
            Job.STAY -> {
                job.finish(job.value)
                yield(null)
            }
            Job.BOARD -> {
                walk(n, job.goal shr 1)
                job.finish()
            }
            Job.SHELL -> {
                job.finish()
                attack(n, job.goal shr 1)
            }
            else -> yield(null)
        }
    }

    private fun Job.finish(value: Int = -1) {
        kind = Job.NONE
        reach = 1
        this.value = value
    }

    private suspend fun SequenceScope<Command?>.order(n: Int, job: Job) {
        when (job.kind) {
            Job.ATTACK -> attack(n, job.goal shr 1)
            Job.GO, Job.FETCH -> walk(n, job.goal shr 1)
            Job.LEAVE -> yield(Command.Leave(n))
            Job.REPAIR -> yield(Command.Repair(n))
            Job.FOLLOW -> return follow(n, job)
            Job.REPAIR_FAR, Job.RETREAT, Job.HOME -> {
                walk(n, job.goal shr 1)
                job.reach = 1
                return
            }
        }
        job.finish()
    }

    private suspend fun SequenceScope<Command?>.attack(n: Int, cell: Int) {
        val there = known.unitAt(cell)
        if (there <= LAST_UNIT && !units[there].isDead) yield(Command.Attack(n, there))
    }

    /** As far along the way to the goal as this turn allows. */
    private suspend fun SequenceScope<Command?>.walk(n: Int, goal: Int) {
        val way = known.wayTo(goal, n, overEnemies = false, overOwn = false) ?: known.wayTo(goal, n, overOwn = false)
            ?: known.wayTo(goal, n) ?: return
        val cells = orders.goals(n, side, orders.reachOnMap(n, side)).toSet()
        val cell = way.firstOrNull { it in cells && (it == goal || !isBuildingOrTransport(it)) } ?: return
        yield(Command.Move(n, cell))
    }

    private fun isBuildingOrTransport(cell: Int): Boolean {
        val there = known.unitAt(cell)
        return known.groundAt(cell) has GroundFlag.BUILDING || there <= LAST_UNIT && units[there].isCarrier
    }

    /** To a cell beside the leader; else the job becomes a walk to it. */
    private suspend fun SequenceScope<Command?>.follow(n: Int, job: Job) {
        val unit = units[n]
        val leader = units[job.goal]
        val here = known.cell(leader)
        val looks = leader.dir[side]
        val beside = state.tables.beside
        val reach = known.movement.reach(n, known.cell(unit), unit.moves, side, unit.avoids(side))
        val cell = beside.firstNotNullOfOrNull { step ->
            hexes.neighbours(here)[(looks + step) % 6]?.takeIf {
                it in reach && known.unitAt(it) > LAST_UNIT && !(unit.isFlying && known.groundAt(it) has GroundFlag.NOT_AIR)
            }
        }
        if (cell == null) {
            job.kind = Job.GO
            job.goal = 2 * here
            return
        }
        yield(Command.Move(n, cell))
        job.finish()
        for (step in beside) {
            val near = hexes.neighbours(cell)[(looks + step) % 6] ?: continue
            val there = known.unitAt(near)
            if (there <= LAST_UNIT && !known.isOurs(units[there]) && known.type(unit).targets and TARGETS has units[there].flags) {
                memories.attacks[n].set(Job.ATTACK, 2 * near, memories.moves[there].threat)
            }
        }
    }

    /** All chosen before the first is carried out: every factory counts with the whole raw material. */
    private fun purchases(): List<Command.Build> {
        val chosen = mutableListOf<Command.Build>()
        state.factories.forEachIndexed { number, factory ->
            var money = known.money()
            if (factory.isDead || factory.isNeutral || !sameSide(factory.flags, side)) return@forEachIndexed
            repeat(factory.freeSlots(side)) {
                val offer = if (money > KEPT) orders.buildList(side, money - KEPT) else emptyList()
                if (offer.isEmpty() || chosen.size >= MOST_BUILT) return@forEachIndexed
                val type = pick(offer) ?: return@repeat
                money -= state.types[type].price
                chosen += Command.Build(type, number)
            }
        }
        return chosen
    }

    private fun pick(offer: List<Int>): Int? {
        repeat(MOST_TRIES) {
            val type = offer[memories.chance.between(0, offer.lastIndex)]
            if (memories.roles[type].flags has Role.MAY_BE_BUILT) return type
        }
        return null
    }

    private companion object {
        const val TARGETS = 0x3C
        const val KEPT = 0x3D
        const val MOST_BUILT = 10
        const val MOST_TRIES = 100
    }
}
