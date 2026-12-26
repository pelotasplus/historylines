package dev.pelotasplus.historyline

import dev.pelotasplus.historyline.computer.Chance
import dev.pelotasplus.historyline.flow.Battle
import dev.pelotasplus.historyline.flow.BattleLoop
import dev.pelotasplus.historyline.flow.Films
import dev.pelotasplus.historyline.flow.Input
import dev.pelotasplus.historyline.flow.Machine
import dev.pelotasplus.historyline.flow.MemoryStorage
import dev.pelotasplus.historyline.flow.Outcome
import dev.pelotasplus.historyline.flow.Papers
import dev.pelotasplus.historyline.flow.Scene
import dev.pelotasplus.historyline.flow.Sound
import dev.pelotasplus.historyline.flow.afterBattle
import dev.pelotasplus.historyline.flow.newUnits
import dev.pelotasplus.historyline.flow.play
import dev.pelotasplus.historyline.render.MenuPainter
import dev.pelotasplus.historyline.rules.Result
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val ESCAPE = 0x01

/** The computer plays both sides; the battle counts as won by a single player. */
class WholeCampaignTest {
    private val painter = MenuPainter(Original.files)
    private val films = Films(Original.files)
    private val papers = Papers(Original.files, films)

    private var music: String? = null

    private fun Machine.until(what: String, inputs: (Int) -> List<Input> = { emptyList() }, isSo: () -> Boolean) {
        var steps = 0
        while (!isSo()) {
            for (sound in step(inputs(steps))) if (sound is Sound.Music) music = sound.file
            assertTrue(steps++ < 1_500_000, what)
        }
    }

    /** Two computers never decide map 0: it ends after [rounds]. */
    private fun fight(level: Int, rounds: Int, hasScenes: Boolean): Battle {
        val battle = Battle(Original.files, settings(level, listOf(true, true), hasBattleScenes = hasScenes), Chance(1, 281), clock = { 0x1234 })
        lateinit var loop: BattleLoop
        val machine = Machine(Original.files) {
            loop = BattleLoop(this, Original.files, battle, NoInput)
            with(loop) {
                begin()
                play()
            }
        }
        machine.step(emptyList())
        machine.until("map $level does not end") { loop.results != null || battle.round > rounds }
        return battle
    }

    private fun escape(step: Int) = when (step % 80) {
        0 -> listOf(Input.KeyDown(ESCAPE))
        12 -> listOf(Input.KeyUp(ESCAPE))
        else -> emptyList()
    }

    private suspend fun Scene.goOn(battle: Battle, winner: Int): Int {
        val results = List(2) { if (it == winner) Result.HEADQUARTERS_TAKEN else Result.HEADQUARTERS_LOST }
        val outcome = with(battle) { Outcome(settings.level, round, score, List(2) { it != winner }, results) }
        val after = afterBattle(films, papers, painter.levels, outcome, MemoryStorage(), 0)
        newUnits(Original.files, painter, after.level)
        return after.level
    }

    private fun leadsOn(level: Int, winner: Int, rounds: Int = 60, hasScenes: Boolean = false) {
        val battle = fight(level, rounds, hasScenes)
        var next = -1
        val machine = Machine(Original.files) {
            next = goOn(battle, winner)
            play(Original.files, Battle(Original.files, settings(next, List(2) { it != winner }), Chance(1, 281)))
        }
        music = null
        machine.until("level ${level + 1} does not begin", ::escape) { music?.startsWith("ongame") == true && machine.brightness == 0xFC }
        assertEquals(level + 1, next)
    }

    @Test
    fun withBattleSequences() = leadsOn(1, winner = 0, hasScenes = true)

    @Test
    fun all() {
        leadsOn(0, winner = 0, rounds = 10)
        leadsOn(1, winner = 0)
        leadsOn(24, winner = 1)
    }
}
