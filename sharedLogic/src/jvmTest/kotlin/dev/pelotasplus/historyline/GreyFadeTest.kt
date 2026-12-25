package dev.pelotasplus.historyline

import dev.pelotasplus.historyline.render.GreyFade
import dev.pelotasplus.historyline.render.Palette
import kotlin.test.Test
import kotlin.test.assertEquals

class GreyFadeTest {
    private val fade = GreyFade(Palette(ByteArray(768) { n -> listOf(200, 100, 40)[n % 3].toByte() }))

    private fun Palette.colour(n: Int) = vga(GreyFade.BRIGHTNESS).copyOfRange(3 * n, 3 * n + 3).toList().map { it.toInt() }

    @Test
    fun toBlack() {
        val steps = fade.toBlack().toList()
        assertEquals(96, steps.size)
        assertEquals(listOf(50, 25, 10), steps[0].colour(5))
        assertEquals(listOf(42, 29, 21), steps[16].colour(5))
        assertEquals(listOf(33, 33, 33), steps[32].colour(5))
        assertEquals(listOf(0, 0, 0), steps[95].colour(5))
        for (still in listOf(0x41, 0x8F, 0xD0)) assertEquals(listOf(50, 25, 10), steps[95].colour(still))
        for (moving in listOf(0x40, 0x90, 0xCF)) assertEquals(listOf(0, 0, 0), steps[95].colour(moving))
    }

    @Test
    fun fromBlack() {
        val steps = fade.fromBlack().toList()
        assertEquals(96, steps.size)
        assertEquals(listOf(0, 0, 0), steps[0].colour(5))
        assertEquals(listOf(16, 16, 16), steps[32].colour(0x3F))
        assertEquals(listOf(33, 33, 33), steps[64].colour(0x3F))
        assertEquals(listOf(49, 25, 10), steps[95].colour(5))
        assertEquals(listOf(50, 25, 10), steps[95].colour(0x80))
    }
}
