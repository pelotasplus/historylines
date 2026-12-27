package dev.pelotasplus.historyline

import dev.pelotasplus.historyline.data.GameFiles
import dev.pelotasplus.historyline.data.Language
import dev.pelotasplus.historyline.data.SAME
import dev.pelotasplus.historyline.data.Speech
import dev.pelotasplus.historyline.data.gameTexts
import dev.pelotasplus.historyline.data.runs
import dev.pelotasplus.historyline.data.unitTypes
import dev.pelotasplus.historyline.data.withRuns
import dev.pelotasplus.historyline.render.BattleArt
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

class TranslationTest {
    private fun hex(texts: List<ByteArray>) = texts.map { it.toHexString() }

    @Test
    fun germanIsTheFileItself() {
        val german = Original.files.speaking(Speech())
        assertNull(german.translation)
        assertNull(Original.files.translation)
        assertEquals(hex(gameTexts(Original.loaded("game.txt"))), hex(german.gameTexts()))
    }

    @Test
    fun theFilesStayGerman() {
        for (name in GameFiles.fileNames) assertContentEquals(Original.files.read(name), english.read(name), name)
        assertContentEquals(Original.files.toArchive(), english.toArchive())
    }

    @Test
    fun theSwitchCountsAtOnce() {
        val speech = Speech()
        val files = Original.files.speaking(speech)
        val art = BattleArt(files, isWinter = false)
        val cavalry = unitTypes(files.read("unit.dat"))[21]
        fun now() = hex(art.texts) + art.nameOf(cavalry).toHexString()
        val german = now()
        speech.language = Language.ENGLISH
        assertNotEquals(german, now())
        assertEquals("CAVALRY", art.nameOf(cavalry).decodeToString())
        assertEquals("HEADQUARTERS", art.texts[3].decodeToString())
        speech.language = Language.GERMAN
        assertEquals(german, now())
    }

    @Test
    fun runsPutBackGiveTheSameFile() {
        val names = GameFiles.fileNames.filter { it in SHOW_TEXTS || Regex("txt/\\d{4}\\.txt").matches(it) }
        assertEquals(53, names.size)
        for (name in names) {
            val file = Original.files.read(name)
            assertContentEquals(file, withRuns(file, runs(file).map { it.text }), name)
            assertContentEquals(file, withRuns(file, runs(file).map { SAME }), name)
        }
    }

    @Test
    fun marksStayWhereTheyAre() {
        val text = "^F1^AL\r\nab c\r\n^N5\r\n^R9201De".encodeToByteArray()
        assertEquals("^F1^AL\r\nX\r\n^N5\r\n^R9201Y", withRuns(text, listOf("X", "Y")).decodeToString())
        assertEquals("^F1^AL\r\nab c\r\n^N5\r\n^R9201Y", withRuns(text, listOf(SAME, "Y")).decodeToString())
        assertEquals(listOf(1 to false, 1 to true), runs(text).map { it.font to it.isBehindNumber })
    }

    @Test
    fun tooFewOrTooManyRunsAreRefused() {
        val text = "^F1ab^N5cd".encodeToByteArray()
        for (words in listOf(listOf("a"), listOf("a", "b", "c"))) assertFailsWith<IllegalArgumentException> { withRuns(text, words) }
    }
}

internal val SHOW_TEXTS = listOf("intro/buch3.txt") + listOf("warend", "vertrag", "krater", "staff").map { "extro/$it.txt" }
