package dev.pelotasplus.historyline

import dev.pelotasplus.historyline.data.GameFiles
import dev.pelotasplus.historyline.data.ImportException
import dev.pelotasplus.historyline.data.ShippedFiles
import dev.pelotasplus.historyline.data.cp437
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class GameFilesTest {
    private fun all() = ShippedFiles.sha1.keys.associateWith(Original::file)

    @Test
    fun opens() {
        assertEquals(768, GameFiles.from(all()).read("00.pal").size)
    }

    @Test
    fun missing() {
        val e = assertFailsWith<ImportException> { GameFiles.from(all() - listOf("00.pal", "hl.exe", "mnu.adl", "unit.dat")) }
        assertEquals("Files are missing: 00.pal, hl.exe, mnu.adl and 1 more.", e.message)
    }

    @Test
    fun different() {
        val e = assertFailsWith<ImportException> { GameFiles.from(all() + ("hl.exe" to byteArrayOf(1))) }
        assertEquals("Not the files of the German DOS release: hl.exe.", e.message)
    }

    @Test
    fun archive() {
        val archive = GameFiles.from(all()).toArchive()
        assertContentEquals(Original.loaded("lib/unit.lib"), GameFiles.fromArchive(archive).read("lib/unit.lib"))
        assertFailsWith<ImportException> { GameFiles.fromArchive(archive.copyOf(archive.size - 1)) }
    }

    @Test
    fun dosLetters() {
        val data = ByteArray(255) { (it + 1).toByte() }
        assertEquals(String(data, charset("IBM437")).drop(31), cp437(data).drop(31))
    }

    @Test
    fun aTextEndsAtZero() {
        assertEquals("AB", cp437(byteArrayOf(65, 66, 0, 67)))
    }
}
