package dev.pelotasplus.historyline

import dev.pelotasplus.historyline.computer.Chance
import dev.pelotasplus.historyline.computer.Command
import dev.pelotasplus.historyline.computer.ComputerPlayer
import dev.pelotasplus.historyline.computer.Job
import dev.pelotasplus.historyline.computer.Memories
import dev.pelotasplus.historyline.computer.Role
import dev.pelotasplus.historyline.computer.carryOut
import dev.pelotasplus.historyline.flow.Battle
import dev.pelotasplus.historyline.rules.BattleState
import dev.pelotasplus.historyline.rules.Orders
import kotlin.reflect.KClass
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val COMPUTER = 0x3B0A0
private const val CHANCE = 0x3E550 + 0x0AF1

internal fun Memory.chance() = Chance(image.u16(CHANCE), image.u16(CHANCE + 2), image.u16(CHANCE + 6))

internal fun Memory.memories(): Memories {
    val computer = image.at(COMPUTER)
    val roles = List(51) { n -> computer.at(8 + 6 * n).let { Role(it.s8(0), it.u16(2), it.u8(4)) } }
    return Memories(roles, chance()).also { memories ->
        for ((jobs, start) in listOf(memories.moves to 0x09B3, memories.attacks to 0x013A)) for (n in jobs.indices) {
            val b = computer.at(start + 9 * n)
            jobs[n] = Job(b.u16(0), b.s16(2), b.s16(4), b.s16(6), b.u8(8))
        }
    }
}

private fun words(vararg values: Int) = values.flatMap { listOf(it.toByte(), (it shr 8).toByte()) }.toByteArray()
private fun Job.pack() = words(goal, reach, value, threat) + kind.toByte()

/** The generator and the jobs of living units, as ../tools/plays.py hashes them. */
internal fun Memories.parts(state: BattleState) = sequence {
    yield("chance" to words(chance.a, chance.b, chance.w))
    state.units.forEachIndexed { n, unit -> if (!unit.isDead) yield("jobs $n" to moves[n].pack() + attacks[n].pack()) }
}

class ComputerTest {
    @Test
    fun recorded() {
        val given = mutableSetOf<KClass<out Command>>()
        for ((battle, turns) in recordedBattles) for (turn in 1 until turns) {
            if (battle == "depot" && turn + 1 in setOf(2, 4)) continue
            val before = Memory("turns-$battle/turn$turn-after")
            val after = Memory("turns-$battle/turn${turn + 1}-before")
            val state = before.state
            val memories = before.memories()
            val orders = Orders(state, listOf(null, null))
            val attacker = before.attacker
            state.attackers.forEach { it.clear() }
            state.raw[attacker] += orders.income(attacker)
            val players = List(2) { ComputerPlayer(orders, it, memories) }
            fun give(side: Int) = players[side].commands(side == attacker).filterNotNull().forEach {
                given += it::class
                orders.carryOut(it, side, memories)
            }
            players[1 - attacker].assess()
            give(attacker)
            players[1 - attacker].plan().forEach { _ -> }
            give(1 - attacker)

            val message = "map $battle, phase before turn ${turn + 1}"
            assertSame(after.state, state, message)
            assertEquals(after.state.attackers[attacker], state.attackers[attacker], message)
            val theirs = after.memories().parts(after.state).toList()
            memories.parts(state).toList().zip(theirs) { (name, ours), (_, bytes) ->
                assertEquals(bytes.toList(), ours.toList(), "$message, $name")
            }
        }
        assertEquals(6, given.size)
    }

    /** What a side can learn from its own units before and after the other side has given its orders. */
    @Test
    fun secret() {
        var asked = 0
        for (level in listOf(0, 2, 6, 11, 15, 20, 22, 30, 32, 33, 41, 47)) {
            val battle = Battle(Original.files, twoComputers(level), Chance(1, 281))
            fun answers(side: Int) = battle.state.units.withIndex()
                .filter { (_, unit) -> !unit.isDead && !unit.isHeld && !unit.isNeutral && !unit.isRear && unit.side == side }
                .associate { (n, _) ->
                    val reach = battle.orders.reachOf(n, side)
                    n to listOf(reach.cells.map { it to reach.pointsLeft(it) }, battle.orders.goalsOf(n, side), battle.orders.targetsOf(n, side))
                }
            repeat(5) { phase ->
                for (side in listOf(battle.attacker, 1 - battle.attacker)) {
                    val before = answers(1 - side)
                    battle.think(side).forEach { _ -> }
                    assertEquals(before, answers(1 - side), "level $level, phase $phase, orders of $side")
                    asked += before.size
                }
                battle.endTurn()
            }
        }
        assertTrue(asked > 4000, "$asked")
    }
}
