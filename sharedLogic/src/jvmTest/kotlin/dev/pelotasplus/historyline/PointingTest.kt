package dev.pelotasplus.historyline

import dev.pelotasplus.historyline.data.DosProgram
import dev.pelotasplus.historyline.data.Point
import dev.pelotasplus.historyline.flow.Controls
import dev.pelotasplus.historyline.flow.Input
import dev.pelotasplus.historyline.flow.View
import dev.pelotasplus.historyline.render.BattleArt
import dev.pelotasplus.historyline.render.BattlePainter
import dev.pelotasplus.historyline.render.Framebuffer
import dev.pelotasplus.historyline.render.HolderPainter
import dev.pelotasplus.historyline.render.Marks
import dev.pelotasplus.historyline.render.Pen
import dev.pelotasplus.historyline.rules.battleState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The mouse of a battle: a pad as in the original, or a hand that clicks. */
class PointingTest {
    private fun controls(isPointing: Boolean) =
        Controls(DosProgram(Original.files.read("hl.exe"), DosProgram.HL).at(0x3E55, 0x0B30)).also { it.isPointing = isPointing }

    private fun Controls.ticks(count: Int = 4) = repeat(count) { tick() }

    private fun Controls.click(x: Int, y: Int, isRight: Boolean = false) {
        give(Input.Pointer(x, y))
        give(Input.Button(isRight, true))
        give(Input.Button(isRight, false))
    }

    private fun Controls.clicks() = generateSequence { takeClick() }.map { Triple(it.at.x, it.at.y, it.isRight) }.toList()

    @Test
    fun theMouseIsAPadAtFirst() {
        val controls = controls(isPointing = false)
        controls.mouse(0, 10)
        controls.give(Input.Pointer(100, 100))
        controls.ticks()
        controls.click(110, 100)
        controls.ticks()
        assertTrue(controls.pad(0).right)
        assertTrue(controls.pad(0).fire)
        assertNull(controls.takeClick())
    }

    @Test
    fun clicksAreKeptInTheirOrder() {
        val controls = controls(isPointing = true)
        controls.mouse(0, 10)
        controls.click(20, 30)
        controls.click(200, 100, isRight = true)
        controls.ticks()
        with(controls.pad(0)) { assertFalse(left || right || up || down || fire) }
        assertEquals(listOf(Triple(20, 30, false), Triple(200, 100, true)), controls.clicks())
    }

    @Test
    fun aHeldButtonIsOneClick() {
        val controls = controls(isPointing = true)
        controls.give(Input.Pointer(20, 30))
        repeat(2) { controls.give(Input.Button(isRight = false, isDown = true)) }
        controls.ticks(100)
        assertEquals(1, controls.clicks().size)
    }

    @Test
    fun theHandReachesTheEdges() {
        val controls = controls(isPointing = true)
        assertNull(controls.hand)
        controls.give(Input.Pointer(319, 199))
        assertEquals(listOf(319, 199, 319, 199), listOf(controls.hand!!.x, controls.hand!!.y, controls.x, controls.y))
        controls.isPointing = false
        controls.give(Input.Pointer(319, 199))
        assertEquals(298 to 192, controls.x to controls.y)
    }

    @Test
    fun aMovementIsToldOnce() {
        val controls = controls(isPointing = false)
        controls.put(100, 100)
        controls.isPointing = true
        assertFalse(controls.takeMove(), "The menu has put it there")
        controls.give(Input.Pointer(120, 100))
        assertTrue(controls.takeMove())
        assertFalse(controls.takeMove())
    }

    @Test
    fun aLossForgetsClicks() {
        val controls = controls(isPointing = true)
        controls.click(20, 30)
        controls.give(Input.LetGo)
        assertNull(controls.takeClick())
        assertNull(controls.hand)
        assertFalse(controls.takeMove())
    }

    @Test
    fun aClickCountsAsAPress() {
        val controls = controls(isPointing = true)
        assertFalse(controls.isPressed)
        controls.click(20, 30)
        assertTrue(controls.isPressed)
        assertFalse(controls.hasKey)
        assertTrue(controls.takePress())
        assertNull(controls.takeClick())
    }

    @Test
    fun aClickAnswersQuestions() {
        val controls = controls(isPointing = true)
        assertNull(controls.answer())
        controls.click(20, 30)
        assertEquals(false, controls.answer())
        assertNull(controls.takeClick())

        controls.click(20, 30)
        controls.click(20, 30, isRight = true)
        assertEquals(-1, controls.digit())
        controls.click(20, 30)
        assertNull(controls.digit())
        assertNull(controls.takeClick())
    }

    private val painter = BattleArt(Original.files, isWinter = false).let { art ->
        val state = battleState(Original.files, 48)
        BattlePainter(art, Pen(Framebuffer(), art.font), state, Marks(state.hexes.size))
    }

    @Test
    fun everyPixelOfAHexIsItsOwn() {
        for (side in 0..1) {
            val view = View(side)
            val left = (0 until 320 * 200).associateWith { painter.hexAt(view, Point(it % 320, it / 320)) }.filterValues { it != null }.toMutableMap()
            for (column in 0 until View.COLUMNS) for (row in 0 until View.ROWS) {
                val page = Framebuffer()
                val place = painter.hexPlace(view, column, row)
                painter.art.hexes.tint(page, place.x, place.y, 0..0, 1)
                for (at in page.pixels.indices) if (page.pixels[at].toInt() != 0) assertEquals(column to row, left.remove(at), "$side: $at")
            }
            assertEquals(emptyMap(), left)
        }
    }

    @Test
    fun everyPlaceOfABuilding() {
        val holders = HolderPainter(painter, painter.state)
        for (side in 0..1) {
            for (n in 0..6) assertEquals(n, holders.slotAt(side, Point(160 * side + 13 + 17 * n + 12, 0x8B - 12 * (n and 1) + 12)))
            assertNull(holders.slotAt(side, Point(160 * side + 60, 0x40)))
            assertNull(holders.slotAt(side, Point(160 * (1 - side) + 60, 0x95)))
        }
    }
}
