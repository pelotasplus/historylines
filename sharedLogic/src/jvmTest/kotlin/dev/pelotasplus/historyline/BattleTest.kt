package dev.pelotasplus.historyline

import dev.pelotasplus.historyline.computer.Chance
import dev.pelotasplus.historyline.flow.Battle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class BattleTest {
    private fun Battle.phase() {
        for (side in listOf(attacker, 1 - attacker)) think(side).forEach { _ -> }
    }

    private fun Battle.hash() = sha1Of(state.parts() + memories.parts(state))

    @Test
    fun beginsAsTheGameDoes() {
        for (level in listOf(2, 6, 47)) {
            val theirs = Memory("turns-${level.toString().padStart(2, '0')}/turn1-before")
            val battle = Battle(Original.files, twoComputers(level), theirs.chance())
            battle.phase()
            assertSame(theirs.state, battle.state, "level $level")
            assertEquals(theirs.state.attackers[1], battle.state.attackers[1])
            assertEquals(theirs.memories().parts(theirs.state).last().second.toList(), battle.memories.parts(battle.state).last().second.toList())
        }
    }

    @Test
    fun score() {
        for ((battle, turns) in recordedBattles) {
            val level = if (battle == "depot") 22 else battle.toInt()
            val ours = Battle(Original.files, twoComputers(level), Chance(1, 281))
            for (turn in 1..turns) {
                val memory = Memory("turns-$battle/turn$turn-after")
                ours.state.units.clear()
                ours.state.units += memory.state.units
                assertEquals(memory.score, ours.worth(), "map $battle, turn $turn")
            }
        }
    }

    @Test
    fun scoreByTheRulesOfTheMenu() {
        fun score(limit: Int?, isSecret: Boolean = false) =
            Battle(Original.files, settings(0, listOf(true, false), limit, isSecret), Chance(1, 281)).score
        val plain = score(null)
        assertEquals(listOf(4 * plain, 3 * plain, 2 * plain), listOf(4, 8, 16).map(::score))
        assertEquals(plain + 100, score(null, isSecret = true))
        assertEquals(4 * (plain + 100), score(4, isSecret = true))
    }

    @Test
    fun aSecondBattleIsLikeTheFirst() {
        fun play() = Battle(Original.files, twoComputers(22), Chance(1, 281)).run { List(10) { phase(); hash().also { endTurn() } } }
        assertEquals(play(), play())
    }

    @Test
    fun computersWithoutRoles() {
        for (level in 48..71) Battle(Original.files, twoComputers(level), Chance(1, 281)).run { repeat(10) { phase(); endTurn() } }
    }

    @Test
    fun twoPeople() {
        val battle = Battle(Original.files, settings(48, listOf(false, false)), Chance(1, 281))
        val expected = IntArray(2)
        repeat(5) {
            assertNull(battle.endTurn().results)
            expected[battle.attacker] += battle.orders.income(battle.attacker)
        }
        assertEquals(2, battle.round)
        assertEquals(expected.toList(), battle.state.raw.toList())
        assertEquals(true, expected.all { it > 0 })
    }
}
