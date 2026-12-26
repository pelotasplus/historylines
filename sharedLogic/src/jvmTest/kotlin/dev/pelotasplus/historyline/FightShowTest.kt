package dev.pelotasplus.historyline

import dev.pelotasplus.historyline.computer.Chance
import dev.pelotasplus.historyline.data.screen
import dev.pelotasplus.historyline.flow.Battle
import dev.pelotasplus.historyline.flow.BattleLoop
import dev.pelotasplus.historyline.flow.BattleSettings
import dev.pelotasplus.historyline.flow.FightShow
import dev.pelotasplus.historyline.flow.Input
import dev.pelotasplus.historyline.flow.Machine
import dev.pelotasplus.historyline.flow.Sound
import dev.pelotasplus.historyline.render.Palette
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** What no recording shows of the sequences, with real keys: three fights wait for F1. */
class FightShowTest {
    private class Sequence(val begun: Int, val w: Int) {
        var pages = 0
        var end = 0
    }

    private class Table(hasScenes: Boolean = true, fights: FightShow = FightShow(Original.files)) {
        private val first = Memory("battle-fight-first", "frames")
        private val chance = Chance(1, 281, 5)
        val battle = Battle(
            Original.files, settings(hasScenes), chance, state = first.state, attacker = first.attacker,
            clock = {
                sequences += Sequence(steps, words[2])
                TICKS
            },
        )
        val sequences = mutableListOf<Sequence>()

        private fun settings(hasScenes: Boolean) = first.settings.run {
            BattleSettings(level, isWinter, isComputer, moveLimit, showsOwnDepotsOnly, palette, hasScenes, mouseSide, mouseSpeed)
        }

        val heard = mutableListOf<Sound>()
        var steps = 0
            private set
        val machine = Machine(Original.files) {
            val loop = BattleLoop(this, Original.files, battle, controls, fights = fights)
            palette = loop.palette
            with(loop) {
                begin(first.views.map { it.place }, first.views.map { it.sign })
                play()
            }
        }
        val words get() = listOf(chance.a, chance.b, chance.w)

        fun step(vararg inputs: Input) {
            steps++
            val flips = machine.flips
            val sounds = machine.step(inputs.toList())
            heard += sounds
            val now = sequences.lastOrNull()?.takeIf { it.end == 0 } ?: return
            now.pages += machine.flips - flips
            if (sounds.any { it is Sound.StopChannel && it.channel == 7 }) now.end = steps
        }

        fun tap(scan: Int, letter: Char? = null) {
            step(Input.KeyDown(scan, letter))
            step(Input.KeyUp(scan))
        }

        fun until(what: String, test: () -> Boolean) {
            var n = 0
            while (!test()) {
                step()
                assertTrue(n++ < 6000, "$what does not happen")
            }
        }

        fun begin() {
            repeat(10) { step() }
            tap(F1)
        }

        fun untilSequence(n: Int) = until("sequence $n") { sequences.size == n && sequences.last().pages > 3 }
        fun untilTheEnd() = until("the next turn") { battle.attacker == 0 && sequences.none { it.end == 0 } }.also { repeat(200) { step() } }

        fun watch() = apply {
            begin()
            untilTheEnd()
        }

        fun cutAll() = apply {
            begin()
            for (n in 1..3) {
                untilSequence(n)
                tap(A)
            }
            untilTheEnd()
        }
    }

    @Test
    fun aBattlesMusicIsChosenAnewAfterAFight() {
        val table = Table()
        assertEquals(Sound.Music("ongame2.adl"), table.battle.music)
        table.battle.state.forces[0].units += 1000
        table.watch()
        assertEquals(listOf(Sound.Music("ongame3.adl")), table.heard.filterIsInstance<Sound.Music>())
    }

    @Test
    fun aKeyEndsOneSequence() {
        val whole = Table().watch()
        assertEquals(listOf(WHOLE, WHOLE, WHOLE), whole.sequences.map { it.pages })
        val table = Table()
        table.begin()
        table.untilSequence(1)
        table.tap(A)
        table.untilTheEnd()
        assertTrue(table.sequences[0].pages < 10)
        assertEquals(listOf(WHOLE, WHOLE), table.sequences.drop(1).map { it.pages })
        fun board(of: Table) = of.sequences[1].begun - of.sequences[0].end
        assertTrue(board(table) in board(whole) - 8..board(whole) + 8, "The next board has its own wait")
    }

    @Test
    fun aSequenceHasItsOwnColours() {
        val table = Table()
        table.begin()
        table.until("full light") { table.sequences.size == 1 && table.machine.brightness == 0xFF }
        assertEquals(Palette(screen(Original.files.read("ahhimmel.lbm")).colours).argb(0xFF).toList(), table.machine.colours.toList())
        table.untilTheEnd()
        assertEquals(Palette(Original.files.read("0${table.battle.settings.palette}.pal")).argb().toList(), table.machine.colours.toList())
    }

    @Test
    fun aKeyInTheLastStep() {
        val whole = Table().watch()
        val table = Table()
        table.begin()
        table.until("the last page") { table.sequences.size == 1 && table.sequences[0].pages == WHOLE - 2 }
        table.tap(A)
        table.untilTheEnd()
        assertEquals(3, table.sequences.size)
        assertSame(whole.battle.state, table.battle.state, "a key in the last step")
    }

    @Test
    fun aKeyHeldFromTheBoard() {
        val table = Table()
        table.begin()
        table.until("the board") { table.machine.brightness == 0xFC }
        table.step(Input.KeyDown(A))
        table.until("the end of the first sequence") { table.sequences.size == 1 && table.sequences[0].end > 0 }
        table.step(Input.KeyUp(A))
        table.untilTheEnd()
        assertTrue(table.sequences[0].pages < 20)
        assertEquals(WHOLE, table.sequences[1].pages)
    }

    @Test
    fun theMouseDoesNotEndASequence() {
        val table = Table()
        table.begin()
        table.untilSequence(1)
        table.step(Input.Button(false, true))
        repeat(20) { table.step() }
        table.step(Input.Button(false, false))
        table.untilTheEnd()
        assertEquals(WHOLE, table.sequences[0].pages)
    }

    @Test
    fun escapeAsksOnlyInTheLastFight() {
        for (fight in 1..3) {
            val table = Table()
            table.begin()
            table.untilSequence(fight)
            table.tap(ESCAPE)
            table.untilTheEnd()
            table.tap(Y, 'y')
            repeat(20) { table.step() }
            assertEquals(fight == 3, table.machine.isOver, "Esc in fight $fight")
        }
    }

    @Test
    fun threeWaysOfShowing() {
        for (presses in 0..3) {
            val table = Table()
            repeat(presses) {
                table.tap(F9)
                repeat(60) { table.step() }
            }
            table.watch()
            val pages = table.sequences.map { it.pages }
            when (presses) {
                1 -> assertTrue(pages.size == 3 && pages.all { it in WHOLE / 2..WHOLE * 3 / 4 }, "$pages")
                2 -> assertEquals(emptyList(), pages)
                else -> assertEquals(listOf(WHOLE, WHOLE, WHOLE), pages)
            }
        }
    }

    @Test
    fun aNewBattleHasTheChoiceOfTheMenu() {
        val fights = FightShow(Original.files)
        assertEquals(emptyList(), Table(hasScenes = false, fights).watch().sequences.map { it.pages })
        assertEquals(3, Table(hasScenes = true, fights).cutAll().sequences.size)
        val table = Table(hasScenes = false, fights)
        table.tap(F9)
        repeat(60) { table.step() }
        assertEquals(3, table.watch().sequences.size)
    }

    @Test
    fun watchingChangesNothingButTheGenerator() {
        val (off, cut, whole) = listOf(Table(hasScenes = false).watch(), Table().cutAll(), Table().watch())
        assertSame(off.battle.state, cut.battle.state, "ended early")
        assertSame(off.battle.state, whole.battle.state, "watched")
        assertEquals(listOf(1, 281, 5), off.words)
        assertEquals(listOf(TICKS shr 8, TICKS, 5), cut.words)
        val seeded = Chance(TICKS shr 8, TICKS, whole.sequences.last().w)
        val later = List(50) { seeded.next().let { listOf(seeded.a, seeded.b, seeded.w) } }
        assertTrue(whole.words in later)
    }

    private companion object {
        /** The background twice, 749 steps, and the first page after them. */
        const val WHOLE = 752
        const val TICKS = 0x1234
        const val ESCAPE = 1
        const val Y = 0x15
        const val A = 0x1E
        const val F1 = 0x3B
        const val F9 = 0x43
    }
}
