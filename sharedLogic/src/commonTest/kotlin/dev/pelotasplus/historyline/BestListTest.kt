package dev.pelotasplus.historyline

import dev.pelotasplus.historyline.data.bestList
import kotlin.test.Test
import kotlin.test.assertEquals

class BestListTest {
    private val empty = List(4) { 0 to "LEER" }

    private fun file(vararg scores: Int): ByteArray =
        ByteArray(16) { (scores[it / 4] shr 8 * (it % 4)).toByte() } + "ADA\u0000xxEVE\u0000xxUDO\u0000xxOTTO\u0000x".encodeToByteArray()

    private fun read(data: ByteArray?) = bestList(data).map { it.score to it.name }

    @Test
    fun withoutAFile() = assertEquals(empty, read(null))

    @Test
    fun inTheOrderOfTheFile() =
        assertEquals(listOf(5 to "ADA", 9 to "EVE", 1 to "UDO", 7 to "OTTO"), read(file(5, 9, 1, 7)))

    @Test
    fun aFileThatIsTooShort() = assertEquals(empty, read(file(5, 9, 1, 7).copyOf(39)))

    @Test
    fun scoresAreHeldInTheirLimits() =
        assertEquals(listOf(0, 0x7EF4, 0x7EF4, 0), read(file(-1, 0x7EF5, 0x7EF4, 0)).map { it.first })
}
