package dev.pelotasplus.historyline

import dev.pelotasplus.historyline.data.Newspaper
import dev.pelotasplus.historyline.flow.Films
import dev.pelotasplus.historyline.flow.Input
import dev.pelotasplus.historyline.flow.Machine
import dev.pelotasplus.historyline.flow.Papers
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class PaperTest {
    private val machine = Machine(Original.files) { with(Papers(Original.files, Films(Original.files))) { show(0) } }

    private fun step(vararg inputs: Input) = machine.step(inputs.toList())
    private fun wait(steps: Int) = repeat(steps) { step() }
    private fun press(scan: Int) {
        step(Input.KeyDown(scan))
        wait(5)
        step(Input.KeyUp(scan))
    }

    @Test
    fun allColumns() = assertDecoded("paper") { number ->
        val paper = Newspaper(Original.files, number.toInt())
        bytes(paper.page.pixels)
        for (y in 0 until paper.column.rows) u16(*paper.column.row(y))
        paper.column.rows
    }

    @Test
    fun itScrollsARowEvery8Ticks() {
        wait(200)
        val flips = machine.flips
        wait(700)
        assertTrue(machine.flips - flips in 90..92, "${machine.flips - flips}")
    }

    @Test
    fun spaceHoldsThePaper() {
        wait(200)
        press(SPACE)
        wait(20)
        val held = machine.flips
        wait(300)
        assertEquals(held, machine.flips)
        press(SPACE)
        wait(50)
        assertNotEquals(held, machine.flips)
    }

    @Test
    fun escEndsOnlyThisPaper() {
        wait(200)
        press(ESCAPE)
        wait(400)
        assertTrue(!machine.isOver)
        assertEquals(252, machine.brightness)
        press(ESCAPE)
        wait(400)
        assertTrue(machine.isOver)
    }

    private companion object {
        const val ESCAPE = 1
        const val SPACE = 0x39
    }
}
