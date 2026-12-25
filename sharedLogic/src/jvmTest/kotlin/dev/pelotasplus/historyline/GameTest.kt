package dev.pelotasplus.historyline

import dev.pelotasplus.historyline.flow.Input
import dev.pelotasplus.historyline.flow.Machine
import dev.pelotasplus.historyline.flow.game
import dev.pelotasplus.historyline.render.Framebuffer
import dev.pelotasplus.historyline.render.MenuPainter
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class GameTest {
    private val painter = MenuPainter(Original.files)
    private val machine = game(Original.files)
    private val atStart = painter.data.firstChoices.toMutableList().also { it[8] = 1 }

    private fun step(vararg inputs: Input) { machine.step(inputs.toList()) }
    private fun wait(steps: Int) = repeat(steps) { step() }

    private fun press(vararg scans: Int, wait: Int = 40) {
        for (scan in scans) {
            step(Input.KeyDown(scan))
            wait(10)
            step(Input.KeyUp(scan))
            wait(wait)
        }
    }

    private fun toTheMenu() {
        wait(100)
        press(SPACE, wait = 120)
        press(SPACE, wait = 180)
        showsPage(1, 0, atStart)
    }

    private fun shows(draw: MenuPainter.(Framebuffer) -> Unit) =
        assertContentEquals(Framebuffer().also { painter.draw(it) }.pixels, machine.page.pixels)

    private fun showsPage(page: Int, line: Int, choices: List<Int>) = shows { page(it, page, line, choices, levels[0].code) }

    private fun showsStart(vararg texts: String) = shows { frame ->
        ground(frame, MenuPainter.Ground.MENU)
        for ((text, y) in texts.zip(listOf(6, 0x37, 0x50, 0x69, 0x82))) writeInTheMiddle(frame, y, text.encodeToByteArray())
    }

    @Test
    fun startAndBack() {
        toTheMenu()
        press(DOWN, DOWN, SPACE)
        press(DOWN, DOWN, SPACE, DOWN, DOWN, SPACE)
        val changed = atStart.toMutableList().also { it[8] = 0; it[0x0A] = 1 }
        showsPage(2, 4, changed)
        press(ESCAPE, SPACE)
        press(SPACE, wait = 300)
        showsStart("[PULSE]", "[MENSCH]", "[MENSCH]", "[ZUGLIMIT 4]", "[NOCH NICHT SPIELBAR]")
        assertEquals(0xFC, machine.brightness)
        step(Input.Pointer(100, 60))
        val withPointer = Framebuffer().also { machine.page.pixels.copyInto(it.pixels) }
        withPointer.draw(painter.pointer, 100, 60)
        assertContentEquals(withPointer.pixels, machine.shown.pixels)
        press(SPACE, wait = 200)
        val kept = atStart.toMutableList().also { it[0x0A] = 1 }
        showsPage(1, 0, kept)
        assertEquals(0xFC, machine.brightness)
        press(DOWN, DOWN, SPACE)
        showsPage(2, 0, kept)
    }

    @Test
    fun aSavedGameIsNotPlayableYet() {
        val machine = game(Original.files) { if (it == "03.dat") ByteArray(1) else null }
        assertFalse(machine.isOver)
        val inputs = listOf(SPACE, SPACE) + List(4) { DOWN } + listOf(SPACE, DOWN, SPACE)
        repeat(100) { machine.step(emptyList()) }
        for (scan in inputs) {
            machine.step(listOf(Input.KeyDown(scan)))
            repeat(10) { machine.step(emptyList()) }
            machine.step(listOf(Input.KeyUp(scan)))
            repeat(180) { machine.step(emptyList()) }
        }
        machine.step(listOf(Input.KeyDown(4, '3'), Input.KeyUp(4)))
        repeat(300) { machine.step(emptyList()) }
        val expected = Framebuffer()
        painter.ground(expected, MenuPainter.Ground.MENU)
        painter.writeInTheMiddle(expected, 6, "[PULSE]".encodeToByteArray())
        painter.writeInTheMiddle(expected, 0x37, "[SPIELSTAND]".encodeToByteArray())
        painter.writeInTheMiddle(expected, 0x82, "[NOCH NICHT SPIELBAR]".encodeToByteArray())
        assertContentEquals(expected.pixels, machine.page.pixels)
    }

    /** 501 ticks. */
    @Test
    fun thePicturesOfTheTitlesStayForAWhile() {
        val seen = List(1300) { step(); machine.flips to machine.brightness }
        val still = seen.groupingBy { it }.eachCount().values.filter { it > 100 }
        assertEquals(2, still.size)
        for (steps in still) assertTrue(steps in 480..490, "$still")
    }

    @Test
    fun toDosEndsIt() {
        toTheMenu()
        press(ESCAPE)
        press(SPACE, wait = 100)
        assertTrue(machine.isOver)
    }

    @Test
    fun theSameInputsGiveTheSame() {
        val scans = listOf(SPACE, DOWN, UP, 0x4B, 0x4D)
        fun run(machine: Machine): List<Any> {
            val random = Random(14)
            return List(3000) {
                val inputs = when (random.nextInt(20)) {
                    0 -> listOf(Input.KeyDown(scans.random(random)))
                    in 1..3 -> scans.map { Input.KeyUp(it) }
                    4 -> listOf(Input.Pointer(random.nextInt(320), random.nextInt(200)))
                    else -> emptyList()
                }
                machine.step(inputs) to (machine.shown.pixels.contentHashCode() to machine.colours.contentHashCode())
            }
        }
        val first = run(machine)
        assertEquals(first, run(game(Original.files)))
        assertTrue(first.distinct().size > 100)
    }

    private companion object {
        const val ESCAPE = 0x01
        const val DOWN = 0x50
    }
}
