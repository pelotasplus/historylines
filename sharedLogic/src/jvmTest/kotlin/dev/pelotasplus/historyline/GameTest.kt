package dev.pelotasplus.historyline

import dev.pelotasplus.historyline.computer.Chance
import dev.pelotasplus.historyline.flow.Input
import dev.pelotasplus.historyline.flow.Machine
import dev.pelotasplus.historyline.flow.battle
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

    private fun quit(machine: Machine) {
        for (input in listOf(Input.KeyDown(ESCAPE), Input.KeyUp(ESCAPE), Input.KeyDown(0x2C, 'y'), Input.KeyUp(0x2C))) {
            machine.step(listOf(input))
            repeat(12) { machine.step(emptyList()) }
        }
        repeat(200) { machine.step(emptyList()) }
    }

    /** Nothing of a battle is left in the next one. */
    @Test
    fun twice() {
        val second = settings(48, listOf(false, false))
        fun Machine.play() = List(400) { n ->
            step(when (n) { 100 -> listOf(Input.KeyDown(DOWN)); 200 -> listOf(Input.KeyUp(DOWN), Input.KeyDown(SPACE)); else -> emptyList() })
            shown.pixels.contentHashCode() to colours.contentHashCode()
        }
        val once = Machine(Original.files) { battle(Original.files, second, Chance(1, 281)) }.play()
        val twice = Machine(Original.files) {
            battle(Original.files, settings(1, listOf(false, true)), Chance(5, 7))
            battle(Original.files, second, Chance(1, 281))
        }
        repeat(500) { twice.step(if (it == 300) listOf(Input.KeyDown(DOWN)) else if (it == 400) listOf(Input.KeyUp(DOWN)) else emptyList()) }
        val flips = twice.flips
        assertTrue(flips > 50)
        for (input in listOf(Input.KeyDown(ESCAPE), Input.KeyUp(ESCAPE), Input.KeyDown(0x2C, 'y'), Input.KeyUp(0x2C))) twice.step(listOf(input)).also { repeat(12) { twice.step(emptyList()) } }
        while (twice.brightness > 0) twice.step(emptyList())
        val pages = twice.play().map { it.first }.distinct()
        assertEquals(once.map { it.first }.distinct(), pages.takeLast(once.map { it.first }.distinct().size))
    }

    /** 4 ticks a frame. */
    @Test
    fun machineTime() {
        val battle = Machine(Original.files) { battle(Original.files, settings(0, listOf(false, false)), Chance(1, 281)) }
        repeat(200) { battle.step(emptyList()) }
        val flips = battle.flips
        var steps = 0
        while (battle.flips < flips + 100) {
            battle.step(emptyList())
            steps++
        }
        assertTrue(steps in 380..400, "$steps")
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
        val battle = Machine(Original.files) { battle(Original.files, settings(0, listOf(false, false)), Chance(1, 281)) }
        repeat(300) { battle.step(emptyList()) }
        assertContentEquals(battle.page.pixels, machine.page.pixels)
        assertEquals(0xFC, machine.brightness)
        step(Input.Pointer(100, 60))
        assertContentEquals(machine.page.pixels, machine.shown.pixels)
        quit(machine)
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
