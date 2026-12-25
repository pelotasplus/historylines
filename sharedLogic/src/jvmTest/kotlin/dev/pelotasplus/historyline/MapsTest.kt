package dev.pelotasplus.historyline

import dev.pelotasplus.historyline.data.ImportException
import dev.pelotasplus.historyline.data.hexMap
import dev.pelotasplus.historyline.data.levels
import dev.pelotasplus.historyline.data.mapBuildings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

private const val NOBODY = 0xFF

class MapsTest {
    private fun name(level: Int, ending: String) = "map/${level.toString().padStart(2, '0')}.$ending"
    private fun ByteArray.numbers() = map { it.toInt() and 0xFF }

    @Test
    fun maps() = assertDecoded("map") { file ->
        val m = hexMap(Original.loaded(file))
        u16(m.width, m.height)
        bytes(m.grounds)
        bytes(m.units)
        m.width * m.height
    }

    @Test
    fun theFirstMap() {
        val m = hexMap(Original.loaded(name(0, "fin")))
        assertEquals(listOf(16, 24), listOf(m.width, m.height))
        assertEquals(listOf(80, 142, 55, 0), m.grounds.numbers().take(4))
        assertEquals(28, m.units.numbers().count { it != NOBODY })
    }

    @Test
    fun everyMapHoldsKnownThings() {
        for (level in 0..71) {
            val m = hexMap(Original.loaded(name(level, "fin")))
            assertTrue(m.grounds.numbers().all { it < 175 }, "$level")
            assertTrue(m.units.numbers().all { it < 102 || it == NOBODY }, "$level")
            val b = mapBuildings(Original.loaded(name(level, "shp")))
            assertEquals(51, b.notBuildable.size)
            assertTrue(b.buildings.all { it.owner in 0..2 && it.kind in 0..3 }, "$level")
        }
    }

    @Test
    fun buildingsOfTheFirstMap() {
        val b = mapBuildings(Original.loaded(name(0, "shp")))
        assertEquals(38, b.notBuildable.count { it })
        val (first, second) = b.buildings
        assertEquals(listOf(0, 0, 0, 5, 50), listOf(first.owner, first.kind, first.number, first.yields, first.worth))
        assertEquals(List(7) { NOBODY }, first.units)
        assertEquals(listOf(1, 0, 1, 5, 45), listOf(second.owner, second.kind, second.number, second.yields, second.worth))
    }

    @Test
    fun levels() {
        val all = levels(Original.loaded("codes.dat"))
        assertEquals(72, all.size)
        fun check(number: Int, code: String, players: Int, step: Int, isLast: Boolean, isWinter: Boolean) = with(all[number]) {
            assertEquals(listOf(code, players, step, isLast, isWinter), listOf(this.code, this.players, this.step, this.isLast, this.isWinter))
        }
        check(0, "PULSE", 1, 1, isLast = false, isWinter = false)
        check(1, "CIVIL", 1, 1, isLast = false, isWinter = true)
        check(23, "STERN", 1, 0, isLast = true, isWinter = false)
        check(71, "GREEN", 2, 0, isLast = false, isWinter = false)
    }

    @Test
    fun cutFilesAreRefused() {
        for (cut in listOf("fin", "shp")) {
            val data = Original.loaded(name(0, cut)).let { it.copyOf(it.size - 1) }
            assertFailsWith<ImportException> { if (cut == "fin") hexMap(data) else mapBuildings(data) }
        }
    }
}
