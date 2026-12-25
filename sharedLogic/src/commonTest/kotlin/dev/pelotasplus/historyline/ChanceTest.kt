package dev.pelotasplus.historyline

import dev.pelotasplus.historyline.computer.Chance
import kotlin.test.Test
import kotlin.test.assertEquals

private val NUMBERS = listOf(
    1, 140, 70, 32869, 16401, 57402, 20501, 55319, 50177, 3595, 25861, 13703,
    10305, 3811, 4945, 3801, 3780, 14, 34661, 17333, 57960, 20718, 55619, 17622,
)

class ChanceTest {
    @Test
    fun fromTheClock() {
        val chance = Chance.fromClock(350)
        assertEquals(listOf(1, 350, 0), listOf(chance.a, chance.b, chance.w))
    }

    @Test
    fun theLateHoursOfTheDay() {
        val chance = Chance.fromClock(0x0017A2B3)
        assertEquals(listOf(0x17A2, 0xA2B3 xor 0x17), listOf(chance.a, chance.b))
    }

    @Test
    fun asTheOriginal() {
        val chance = Chance(1, 281)
        assertEquals(NUMBERS, List(NUMBERS.size) { chance.next() })
        assertEquals(3, chance.between(3, 3))
        assertEquals(true, (1..500).all { chance.between(2, 5) in 2..5 })
    }
}
