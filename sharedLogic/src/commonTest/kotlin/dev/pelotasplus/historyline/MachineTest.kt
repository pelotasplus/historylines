package dev.pelotasplus.historyline

import dev.pelotasplus.historyline.data.Picture
import dev.pelotasplus.historyline.flow.Input
import dev.pelotasplus.historyline.flow.Machine
import dev.pelotasplus.historyline.flow.Scene
import dev.pelotasplus.historyline.flow.Sound
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MachineTest {
    private val dot = Picture("", key = 0, x = 0, y = 0, width = 1, height = 1, pixels = byteArrayOf(9))
    private val drum = Sound.Effect(1)

    private fun machine(program: suspend Scene.() -> Unit) = Machine(keyTables, dot, program)
    private fun Machine.steps(count: Int): List<Sound> = (1..count).flatMap { step(emptyList()) }

    /** The steps from the beginning of [wait] to its end. */
    private fun stepsOf(wait: suspend Scene.() -> Unit): Int {
        val machine = machine { play(drum); wait(); play(drum) }
        val drums = List(100) { machine.step(emptyList()) }.withIndex().flatMap { (n, sounds) -> sounds.filter { it == drum }.map { n } }
        return drums.last() - drums.first()
    }

    @Test
    fun ticksComeInTheirOwnTime() {
        var ticks = 0
        val machine = machine { while (true) { retraces(1); ticks = this.ticks } }
        machine.steps(70086)
        assertTrue(ticks in 72828..72831, "$ticks")
    }

    @Test
    fun waits() {
        assertEquals(3, stepsOf { retraces(3) })
        assertEquals(12, stepsOf { waitForInput(isNew = false) })
        assertEquals(41, stepsOf { fadeIn() })
        assertEquals(41, stepsOf { fadeOut() })
        assertEquals(0, stepsOf { stopMusic() })
        assertEquals(35, stepsOf { play(Sound.Music("a")); stopMusic(); stopMusic() })
    }

    @Test
    fun fadesEndWhereTheOriginalsDo() {
        val machine = machine { fadeIn(); retraces(1); fadeOut() }
        val seen = List(84) { machine.step(emptyList()); machine.brightness }
        assertEquals(listOf(0, 8, 12), seen.take(3))
        assertEquals(0xFC, seen[40])
        assertEquals(0xFF, seen[42])
        assertEquals(3, seen[82])
    }

    @Test
    fun onlyAFlipShowsThePage() {
        val machine = machine {
            page.pixels[5] = 7
            retraces(1)
            flip()
            page.pixels[5] = 8
            retraces(1)
        }
        val seen = List(4) { machine.step(emptyList()); machine.shown.pixels[5].toInt() to machine.flips }
        assertEquals(listOf(0 to 0, 7 to 1, 7 to 1, 7 to 1), seen)
    }

    @Test
    fun aSoundComesWithTheStepOfItsPlace() {
        val after = Sound.Effect(2)
        val machine = machine { retraces(1); play(drum); flip(); play(after); flip() }
        assertEquals(listOf(emptyList(), listOf(drum), listOf(after), emptyList()), List(4) { machine.step(emptyList()) })
    }

    @Test
    fun theEnd() {
        val machine = machine { flip() }
        machine.step(emptyList())
        assertFalse(machine.isOver)
        machine.step(emptyList())
        assertTrue(machine.isOver)
        assertEquals(emptyList(), machine.step(listOf(Input.KeyDown(SPACE))))
    }

    @Test
    fun thePointerLiesOverThePage() {
        val machine = machine { isPointerShown = true; retraces(2); isPointerShown = false; retraces(1) }
        machine.step(listOf(Input.Pointer(100, 50)))
        assertEquals(9, machine.shown.pixels[50 * 320 + 100])
        machine.step(listOf(Input.Pointer(101, 50)))
        assertEquals(listOf<Byte>(0, 9), machine.shown.pixels.slice(50 * 320 + 100..50 * 320 + 101))
        machine.step(emptyList())
        assertEquals(0, machine.shown.pixels[50 * 320 + 101])
    }

    @Test
    fun waitingForANewInput() {
        var isThrough = false
        val machine = machine { waitForInput(isNew = true); isThrough = true; retraces(1) }
        machine.step(listOf(Input.KeyDown(SPACE)))
        machine.steps(100)
        assertFalse(isThrough, "a key that is held is not new")
        machine.step(listOf(Input.KeyUp(SPACE)))
        machine.steps(20)
        assertFalse(isThrough)
        machine.step(listOf(Input.KeyDown(SPACE), Input.KeyUp(SPACE)))
        machine.steps(5)
        assertTrue(isThrough)
    }
}
