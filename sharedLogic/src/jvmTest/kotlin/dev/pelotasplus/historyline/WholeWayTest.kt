package dev.pelotasplus.historyline

import dev.pelotasplus.historyline.computer.Chance
import dev.pelotasplus.historyline.data.bestList
import dev.pelotasplus.historyline.flow.Battle
import dev.pelotasplus.historyline.flow.Input
import dev.pelotasplus.historyline.flow.Loaded
import dev.pelotasplus.historyline.flow.Machine
import dev.pelotasplus.historyline.flow.MemoryStorage
import dev.pelotasplus.historyline.flow.Sound
import dev.pelotasplus.historyline.flow.View
import dev.pelotasplus.historyline.flow.game
import dev.pelotasplus.historyline.flow.saved
import dev.pelotasplus.historyline.render.Framebuffer
import dev.pelotasplus.historyline.render.Marks
import dev.pelotasplus.historyline.render.MenuPainter
import dev.pelotasplus.historyline.rules.BattleState
import dev.pelotasplus.historyline.rules.Flag
import dev.pelotasplus.historyline.rules.LAST_UNIT
import dev.pelotasplus.historyline.rules.Order
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val ESCAPE = 0x01
private const val SPACE = 0x39
private const val F1 = 0x3B
private const val UP = 0x48
private const val DOWN = 0x50

/** The whole program with real keys, from a battle whose next turn decides it. */
class WholeWayTest {
    private class Player(level: Int, loser: Int, round: Int = 1, hasLastFight: Boolean = false) {
        val painter = MenuPainter(Original.files)
        val storage = MemoryStorage().apply { write("05.DAT", decided(level, loser, round, hasLastFight)) {} }
        val machine: Machine = game(Original.files, storage = storage)
        var music: String? = null
        val played = mutableListOf<String>()
        val heard = mutableListOf<Sound>()

        private fun step(inputs: List<Input> = emptyList()) = machine.step(inputs).forEach {
            heard += it
            if (it is Sound.Music) played += it.file
            if (it is Sound.Music) music = it.file
            if (it is Sound.Stop) music = null
        }

        fun wait(steps: Int, vararg inputs: Input) = repeat(steps) { step(if (it == 0) inputs.toList() else emptyList()) }

        fun press(vararg scans: Int, letter: Char? = null, wait: Int = 60) = scans.forEach {
            wait(12, Input.KeyDown(it, letter))
            wait(wait, Input.KeyUp(it))
        }

        fun until(what: String, steps: Int = 6000, isSo: () -> Boolean) {
            var n = 0
            while (!isSo()) {
                step()
                assertTrue(n++ < steps, "$what does not happen, $music plays, brightness ${machine.brightness}")
            }
        }

        fun untilMusic(name: String) = until(name) { music == name && machine.brightness == 0xFC }

        fun load() {
            wait(100)
            press(SPACE, wait = 120)
            press(SPACE)
            untilMusic("mnu.adl")
            wait(30)
            press(UP, UP, SPACE, DOWN, SPACE)
            press(6, letter = '5')
            until("the battle") { music?.startsWith("ongame") == true }
            wait(60)
        }

        /** F1 ends the turn, and a key the notice of the victory. */
        fun decide() {
            press(F1)
            until("the end of the battle") {
                if (music != null) press(SPACE)
                music == null
            }
        }

        fun readThePapers(first: String) {
            untilMusic(first)
            press(ESCAPE)
            until("the next paper") { music == null }
            until("the next paper") { music?.startsWith("txt/") == true }
            press(ESCAPE)
        }

        fun enterAName() {
            untilMusic("mnuhi.adl")
            press(0x32, letter = 'm')
            press(0x1C, letter = '\r')
            press(SPACE)
        }

        fun isMenuOf(level: Int) {
            untilMusic("mnu.adl")
            wait(20)
            val choices = painter.data.firstChoices.toMutableList()
            choices[7] = if (level in 24..47) 1 else 0
            choices[8] = if (level < 24) 1 else 0
            val expected = Framebuffer().also { painter.page(it, 1, 0, choices, painter.levels[level].code) }
            assertContentEquals(expected.pixels, machine.page.pixels, "the menu of level $level")
        }

        /** The new units, if there are any, are looked at. */
        fun start(level: Int) {
            press(SPACE)
            until("the battle") {
                if (music?.startsWith("zwi/") == true && machine.brightness == 0xFF) press(SPACE)
                music?.startsWith("ongame") == true
            }
            val winner = if (level < 24) 0 else 1
            val alone = Battle(Original.files, settings(level, List(2) { it != winner }, isWinter = painter.levels[level].isWinter), Chance(1, 281))
            assertEquals(alone.music.file, music)
        }
    }

    private companion object {
        /** Both sides have ended their phase, and [loser] has no units left, or a last one that is attacked. */
        fun decided(level: Int, loser: Int, round: Int, hasLastFight: Boolean): ByteArray {
            val computers = List(2) { it == if (level < 24) 1 else 0 }
            val battle = Battle(Original.files, settings(level, computers), Chance(1, 281), round = round, attacker = if (hasLastFight) 1 - loser else 1)
            val state = battle.state
            val lost = state.units.indices.filter { n -> state.units[n].run { !isDead && !isNeutral && side == loser } }.toMutableList()
            if (hasLastFight) lost -= state.lastFight(loser)
            for (n in lost) {
                val unit = state.units[n]
                if (!unit.isHeld) for (side in 0..1) state.maps[side].setUnit(unit.cell(side), 0xFF)
                for (holder in state.headquarters + state.depots + state.factories + state.cargos) {
                    for (inside in holder.inside) for (slot in inside.indices) if (inside[slot] == n) inside[slot] = 0xFF
                }
                unit.flags = unit.flags or Flag.DEAD
            }
            state.forces[loser].units = if (hasLastFight) 1 else 0
            val views = List(2) { side -> View(side).apply { center(state.hexes, state.headquarters[side].cell) } }
            val loaded = Loaded(battle, views.map { it.place }, List(2) { View.Sign.END }, Marks(state.hexes.size), hasMusic = true, hasEffects = true)
            return with(loaded) { saved(Original.files, battle, places, signs, marks, hasMusic, hasEffects) }.bytes
        }

        /** The last man of [loser], beside infantry of the other side with orders to attack. */
        private fun BattleState.lastFight(loser: Int): Int {
            fun infantry(side: Int) = units.indices.first { n -> units[n].run { !isDead && !isHeld && type == INFANTRY && this.side == side } }
            val (attacker, last) = infantry(1 - loser) to infantry(loser)
            val from = units[attacker].cell(0)
            val target = hexes.neighbours(from).filterNotNull().first { maps[0].unit(it) > LAST_UNIT }
            for (side in 0..1) {
                maps[side].setUnit(units[last].cell(side), 0xFF)
                maps[side].setUnit(target, last)
                units[last].pos[side] = 2 * target + 1
            }
            units[last].men = 1
            units[attacker].target = 2 * target
            units[attacker].order = Order.ATTACK
            attackers[1 - loser] += attacker
            return last
        }

        const val INFANTRY = 18
    }

    @Test
    fun theLastFightIsShownBeforeTheVictory() = with(Player(0, loser = 1, hasLastFight = true)) {
        load()
        heard.clear()
        press(F1)
        until("the sequence") { heard.any { it is Sound.InFight } }
        until("the end of the sequence") { Sound.StopChannel(7) in heard }
        until("the notice of the victory") { machine.brightness == 0xFC && music?.startsWith("ongame") == true }
        decide()
        readThePapers("txt/zwtxt1.adl")
        enterAName()
        isMenuOf(1)
    }

    @Test
    fun aVictoryLeadsToTheNextLevel() {
        for ((level, music) in listOf(0 to "txt/zwtxt1.adl", 24 to "txt/zwtxt1.adl")) {
            val player = Player(level, loser = if (level < 24) 1 else 0)
            with(player) {
                load()
                decide()
                readThePapers(music)
                enterAName()
                isMenuOf(level + 1)
                assertTrue(bestList(storage.read("%02d.HI".format(level))).any { it.score > 500 })
                start(level + 1)
            }
        }
    }

    @Test
    fun aDefeatDoesNot() = with(Player(2, loser = 0)) {
        load()
        decide()
        readThePapers("txt/zwtxt1.adl")
        isMenuOf(2)
        assertNull(storage.read("02.HI"))
        assertFalse("mnuhi.adl" in played)
        start(2)
    }

    @Test
    fun theLastVictoryEndsTheGame() {
        for (level in listOf(23, 47)) with(Player(level, loser = if (level < 24) 1 else 0)) {
            load()
            decide()
            readThePapers("txt/zwtxt1.adl")
            until("the end") { machine.isOver }
        }
    }

    @Test
    fun keysPressedDuringAFilmDoNotReachThePaperOrTheMenu() = with(Player(0, loser = 1)) {
        load()
        decide()
        until("the paper") {
            if (music?.startsWith("txt/") != true) press(ESCAPE, SPACE, wait = 12)
            music?.startsWith("txt/") == true
        }
        val before = machine.flips
        wait(200)
        assertTrue(machine.flips - before > 20, "The paper stands still")
        assertEquals("txt/zwtxt1.adl", music)
    }

    @Test
    fun escInThePaperDoesNotLeaveTheMenu() = with(Player(2, loser = 0)) {
        load()
        decide()
        untilMusic("txt/zwtxt1.adl")
        press(ESCAPE)
        until("the next paper") { music == null }
        untilMusic("txt/zwtxt1.adl")
        wait(150, Input.KeyDown(ESCAPE))
        wait(1, Input.KeyUp(ESCAPE))
        isMenuOf(2)
        wait(800, Input.KeyDown(ESCAPE))
        assertFalse(machine.isOver)
    }

    @Test
    fun aBattleLeavesNoScoreBehind() = with(Player(0, loser = 1)) {
        load()
        decide()
        readThePapers("txt/zwtxt1.adl")
        enterAName()
        isMenuOf(1)
        start(1)
        played.clear()
        wait(60)
        press(ESCAPE)
        press(0x2C, letter = 'y')
        readThePapers("txt/zwtxt1.adl")
        isMenuOf(1)
        assertFalse("mnuhi.adl" in played)
        assertNull(storage.read("01.HI"))
    }
}
