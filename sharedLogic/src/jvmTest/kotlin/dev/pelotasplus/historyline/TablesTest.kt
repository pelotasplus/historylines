package dev.pelotasplus.historyline

import dev.pelotasplus.historyline.data.DosProgram
import dev.pelotasplus.historyline.data.Library
import dev.pelotasplus.historyline.data.cp437
import dev.pelotasplus.historyline.data.gameTexts
import dev.pelotasplus.historyline.data.grounds
import dev.pelotasplus.historyline.data.names
import dev.pelotasplus.historyline.data.unitTypes
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TablesTest {
    @Test
    fun unitTypes() {
        val types = unitTypes(Original.loaded("unit.dat"))
        assertEquals(51, types.size)
        with(types[0]) {
            assertEquals(listOf("SPÄHPANZER", "PANZER"), listOf(name, category))
            assertEquals(listOf(16, 6, 30, 6, 0), listOf(moves, speed, armour, group, groupAir))
            assertEquals(listOf(50, 12, 1, 2, 0, 35, 35), listOf(classes, targets, rangeAir, rangeGround, hitAir, hitGround, hitWater))
            assertEquals(listOf(4, 0, 768, 0), listOf(flags, flags1, flags2, loads))
            assertEquals(listOf(5, 7, 1, 2, 0), listOf(nearWeight, groundWeight, stepTicks, pictureX, picture))
            assertEquals(listOf(55, 0, 3), listOf(price, room, weight))
        }
        with(types[17]) {
            assertEquals(listOf("ELITE INFANTERIE", "INFANTERIE"), listOf(name, category))
            assertEquals(listOf(12, 28, 833, 50, 35, 17), listOf(moves, targets, flags2, price, pictureX, picture))
        }
    }

    @Test
    fun grounds() {
        fun first(file: String) = grounds(Original.loaded(file)).also { assertEquals(175, it.size) }[0]
            .let { listOf(it.flags, it.classes, it.cost, it.costAir, it.cover) }
        assertEquals(listOf(32776, 16, 6, 2, 8), first("ww1gnds.dat"))
        assertEquals(listOf(32776, 16, 8, 2, 8), first("ww1gndw.dat"))
    }

    @Test
    fun everyNameHasAPicture() {
        fun check(names: String, count: Int, first: String, vararg libraries: String) {
            val all = names(Original.loaded(names))
            assertEquals(count, all.size)
            assertEquals(first, all[0])
            for (library in libraries) assertTrue(Library(Original.loaded(library)).names.containsAll(all), library)
        }
        check("lib/parts.dat", 175, "SPLAI152", "lib/parts.lib", "lib/partw.lib")
        check("lib/unit.dat", 306, "BPSPHPUA", "lib/unit.lib")
    }

    @Test
    fun gameTexts() {
        val texts = gameTexts(Original.loaded("game.txt"))
        assertEquals(120, texts.size)
        assertEquals("PROGRAMM VERLASSEN? (Y)", cp437(texts[0x3E]))
    }

    @Test
    fun tablesInThePrograms() {
        fun six(file: String, loadSegment: Int, segment: Int, offset: Int) =
            DosProgram(Original.loaded(file), loadSegment).at(segment, offset).let { b -> List(6, b::u8) }
        assertEquals(listOf(8, 14, 0, 4, 0, 0), six("hl.exe", DosProgram.HL, 0x3966, 0x05A8))
        assertEquals(listOf(2, 0, 3, 0, 82, 0), six("hl.exe", DosProgram.HL, 0x2B77, 0x0092))
        assertEquals(listOf(0, 0, 52, 1, 58, 0), six("intro/intro.exe", DosProgram.INTRO, 0x6E07, 0x0422))
    }
}
