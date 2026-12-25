package dev.pelotasplus.historyline

import dev.pelotasplus.historyline.data.GameFiles
import dev.pelotasplus.historyline.data.ImportException
import kotlin.test.Test
import kotlin.test.assertFailsWith

class ArchiveTest {
    @Test
    fun rubbish() {
        assertFailsWith<ImportException> { GameFiles.fromArchive(ByteArray(10) { 0xFF.toByte() }) }
    }

    @Test
    fun empty() {
        assertFailsWith<ImportException> { GameFiles.fromArchive(ByteArray(0)) }
    }
}
