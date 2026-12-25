package dev.pelotasplus.historyline

import dev.pelotasplus.historyline.data.SmallFont
import dev.pelotasplus.historyline.data.TimesFont
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class FontsTest {
    private fun times(name: String) = TimesFont(Original.loaded("$name.new"), Original.loaded("$name.chr"))

    @Test
    fun letters() = assertDecoded("font") { name ->
        val letters = times(name).letters
        for ((sign, letter) in letters.toSortedMap()) {
            u8(sign)
            u8(letter.width)
            u16(letter.bytesARow, letter.rows)
            bytes(letter.planes)
        }
        letters.size
    }

    @Test
    fun sizes() {
        fun check(name: String, vararg expected: Int) = with(times(name)) {
            assertEquals(expected.toList(), listOf(letters.size, height, blank, letters.getValue('A'.code).width))
        }
        check("times_8", 83, 8, 3, 7)
        check("times_10", 83, 12, 5, 9)
        check("times_12", 54, 16, 8, 12)
    }

    @Test
    fun smallFont() {
        val font = SmallFont(Original.loaded("lib/newchar6.lib"), Original.loaded("lib/newchar6.dat"))
        fun size(sign: Char) = font.letter(sign.code)!!.let { it.width to it.height }
        assertEquals(6 to 5, size('W'))
        assertEquals(4 to 5, size('A'))
        assertNull(font.letter(0))
    }
}
