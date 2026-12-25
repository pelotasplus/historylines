package dev.pelotasplus.historyline.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RetraceClockTest {
    private val clock = RetraceClock()

    private fun stepsIn(seconds: Int): Int = (0..60L * seconds).sumOf { clock.advance(it * 1_000_000_000 / 60) }

    @Test
    fun asOftenAsTheScreenOfThePc() = assertEquals(70, stepsIn(1))

    @Test
    fun doesNotDrift() = assertTrue(stepsIn(1000) in 70085..70087)

    @Test
    fun doesNotRaceAfterAStall() {
        clock.advance(0)
        assertEquals(8, clock.advance(5_000_000_000))
    }
}
