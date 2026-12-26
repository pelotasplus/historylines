package dev.pelotasplus.historyline

import dev.pelotasplus.historyline.computer.Chance
import dev.pelotasplus.historyline.flow.Battle
import dev.pelotasplus.historyline.flow.Loaded
import dev.pelotasplus.historyline.flow.View
import dev.pelotasplus.historyline.flow.saved
import dev.pelotasplus.historyline.render.Marks
import dev.pelotasplus.historyline.rules.resolve
import java.io.File
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Games saved by the app that the original has loaded and gone on with, see ../replays/load-app-two.txt and -one.txt. */
class ExchangeTest {
    /** Map 02 at the end of the ninth phase; the orders are those of a computer. */
    private fun battle(computers: List<Boolean>, moveLimit: Int?): Loaded {
        val played = Battle(Original.files, twoComputers(2), Chance(1, 281))
        repeat(9) { phase ->
            for (side in listOf(played.attacker, 1 - played.attacker)) played.think(side).forEach { _ -> }
            if (phase < 8) played.endTurn()
        }
        val battle = with(played) { Battle(Original.files, settings(2, computers, moveLimit), Chance(1, 281), state = state, attacker = attacker, round = round, best = 1234) }
        played.memories.moves.forEachIndexed { n, job -> battle.memories.moves[n] = job }
        played.memories.attacks.forEachIndexed { n, job -> battle.memories.attacks[n] = job }
        val hexes = battle.state.hexes
        val views = List(2) { side -> View(side).apply { center(hexes, battle.state.headquarters[side].cell + hexes.width) } }
        val marks = Marks(hexes.size)
        for (unit in battle.state.units.filter { !it.isDead && !it.isHeld && !it.isNeutral && it.hasActed }) marks.set(unit.cell(unit.side), Marks.Kind.ACTED, unit.side)
        return Loaded(battle, views.map { it.place }, List(2) { View.Sign.END }, marks, hasMusic = true, hasEffects = false)
    }

    private fun assertGoesOn(name: String, computers: List<Boolean>, moveLimit: Int?) {
        val ours = battle(computers, moveLimit)
        val bytes = with(ours) { saved(Original.files, battle, places, signs, marks, hasMusic, hasEffects) }.bytes
        val file = File(System.getProperty("historyline.captures.dir"), "battle/app-$name.dat")
        if (!file.exists()) file.writeBytes(bytes)
        assertContentEquals(file.readBytes(), bytes)
        val before = Memory("app-$name-before")
        assertSame(ours.battle.state, before.state, "loaded")
        assertTrue(ours.battle.state.attackers[ours.battle.attacker].size > 1)
        assertEquals(listOf(moveLimit, 1234, ours.battle.round), with(before.facts[0]) { listOf(limit, best, round) })
        ours.battle.state.resolve(ours.battle.attacker)
        assertSame(ours.battle.state, Memory("app-$name-after").state, "after the turn")
    }

    @Test
    fun twoPeople() = assertGoesOn("two", listOf(false, false), null)

    @Test
    fun onePerson() = assertGoesOn("one", listOf(false, true), 8)
}
