package dev.pelotasplus.historyline

import dev.pelotasplus.historyline.data.GameFiles
import dev.pelotasplus.historyline.data.ImportException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class LocateTest {
    @Test
    fun inTheFolderItself() {
        assertEquals("HL.EXE", GameFiles.locate(listOf("HL.EXE", "LIB/UNIT.LIB"))["hl.exe"])
    }

    @Test
    fun oneFolderDown() {
        val found = GameFiles.locate(listOf("readme.txt", "HL/hl.exe", "HL/MAP/00.FIN"))
        assertEquals("HL/MAP/00.FIN", found["map/00.fin"])
    }

    @Test
    fun otherFilesAreLeftOut() {
        assertEquals(setOf("hl.exe"), GameFiles.locate(listOf("hl.exe", "00.HI", "00.DAT", "map/99.fin")).keys)
    }

    @Test
    fun wrongFolder() {
        val e = assertFailsWith<ImportException> { GameFiles.locate(listOf("a.txt", "x/y/z/hl.exe")) }
        assertEquals("This is not the folder of Historyline 1914-1918: hl.exe is not in it.", e.message)
    }
}
