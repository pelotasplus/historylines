package dev.pelotasplus.historyline

import dev.pelotasplus.historyline.rules.Hexes
import dev.pelotasplus.historyline.rules.sameSide
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class HexesTest {
    private val hexes = Hexes(5, 4)
    private fun cell(x: Int, y: Int) = y * 5 + x

    @Test
    fun neighbours() {
        assertEquals(listOf(null, null, cell(1, 0), cell(0, 1), null, null), hexes.neighbours(cell(0, 0)))
        assertEquals(listOf(null, cell(2, 0), cell(2, 1), cell(1, 1), cell(0, 1), cell(0, 0)), hexes.neighbours(cell(1, 0)))
        assertEquals(listOf(cell(4, 2), null, null, null, cell(3, 3), cell(3, 2)), hexes.neighbours(cell(4, 3)))
    }

    @Test
    fun distanceIsTheNumberOfSteps() {
        val hexes = Hexes(9, 8)
        for (from in 0 until hexes.size) {
            val steps = mutableMapOf(from to 0)
            val open = ArrayDeque(listOf(from))
            while (open.isNotEmpty()) {
                val at = open.removeFirst()
                for (next in hexes.neighbours(at)) if (next != null && next !in steps) {
                    steps[next] = steps.getValue(at) + 1
                    open += next
                }
            }
            for ((to, count) in steps) assertEquals(count, hexes.distance(from, to), "$from to $to")
        }
    }

    @Test
    fun directionLeadsToTheNeighbour() {
        for (cell in 0 until hexes.size) hexes.neighbours(cell).forEachIndexed { i, next ->
            if (next != null) assertEquals(i, hexes.direction(cell, next), "$cell to $next")
        }
    }

    @Test
    fun neutralUnitsBelongToSide0OnlyOnOneWay() {
        assertFalse(sameSide(2, 0))
        assertTrue(sameSide(0, 2))
        assertTrue(sameSide(1, 1))
        assertFalse(sameSide(1, 0))
        assertFalse(sameSide(0, 1))
        assertTrue(sameSide(2, 2))
    }
}
