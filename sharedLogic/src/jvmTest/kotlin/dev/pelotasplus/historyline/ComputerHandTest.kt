package dev.pelotasplus.historyline

import dev.pelotasplus.historyline.computer.Chance
import dev.pelotasplus.historyline.flow.Battle
import dev.pelotasplus.historyline.flow.BattleInput
import dev.pelotasplus.historyline.flow.BattleLoop
import dev.pelotasplus.historyline.flow.Controls
import dev.pelotasplus.historyline.flow.Machine
import dev.pelotasplus.historyline.flow.View
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

internal object NoInput : BattleInput {
    override val isPressed = false
    override val hasKey = false
    override fun pad(player: Int) = Controls.Record()
    override fun takeKey() = 0
    override fun answer() = null
    override fun digit() = null
    override fun takePress() = false
    override fun forgetFire() = Unit
    override fun takeLoss() = false
    override fun mouse(player: Int?, speed: Int) = Unit
}

class ComputerHandTest {
    private fun assertPlays(name: String) = assertNull(Plan("battle-$name").difference()?.also(::println))

    @Test
    fun one() = assertPlays("one")

    @Test
    fun france() = assertPlays("france")

    /** With battle sequences, each of which gives the generator a new start. */
    @Test
    fun fights() = assertPlays("fight-computer")

    @Test
    fun computers() = assertPlays("computers")

    /** The orders of whole turns of the original. */
    @Test
    fun recorded() {
        for ((name, turns) in recordedBattles) for (turn in 1 until turns) {
            if (name == "depot" && turn + 1 in setOf(2, 4)) continue
            val before = Memory("turns-$name/turn$turn-after")
            val after = Memory("turns-$name/turn${turn + 1}-before")
            val state = before.state
            state.attackers.forEach { it.clear() }
            val battle = Battle(Original.files, before.settings, before.chance(), before.memories().roles, state, before.attacker)
            state.raw[before.attacker] += battle.orders.income(before.attacker)
            val jobs = before.memories()
            state.units.indices.forEach { n ->
                battle.memories.moves[n] = jobs.moves[n]
                battle.memories.attacks[n] = jobs.attacks[n]
            }
            lateinit var loop: BattleLoop
            val machine = Machine(Original.files) {
                loop = BattleLoop(this, Original.files, battle, NoInput)
                with(loop) {
                    begin()
                    play()
                }
            }
            var steps = 0
            do {
                if (battle.attacker != before.attacker) error("$name, turn $turn: too late")
                machine.step(emptyList())
            } while (steps++ < 60_000 && loop.views.any { it.mode != View.Mode.ENDED })
            assertSame(after.state, state, "map $name before turn ${turn + 1}")
        }
    }

    /** With its hand on the pad it does what [Battle.think] does at once. */
    @Test
    fun sameAsThought() {
        for (level in listOf(2, 6, 22, 47)) {
            val battle = Battle(Original.files, twoComputers(level), Chance(1, 281))
            val thought = Battle(Original.files, twoComputers(level), Chance(1, 281))
            val machine = Machine(Original.files) {
                with(BattleLoop(this, Original.files, battle, NoInput)) {
                    begin()
                    play()
                }
            }
            repeat(4) { phase ->
                val attacker = battle.attacker
                for (side in listOf(attacker, 1 - attacker)) thought.think(side).forEach { _ -> }
                thought.endTurn()
                var steps = 0
                while (battle.attacker == attacker) {
                    machine.step(emptyList())
                    assertTrue(steps++ < 60_000, "map $level, phase $phase does not end")
                }
                assertSame(thought.state, battle.state, "map $level after phase $phase")
                assertEquals(
                    thought.memories.parts(thought.state).map { (name, bytes) -> name to bytes.toList() }.toList(),
                    battle.memories.parts(battle.state).map { (name, bytes) -> name to bytes.toList() }.toList(),
                    "map $level after phase $phase",
                )
            }
        }
    }
}
