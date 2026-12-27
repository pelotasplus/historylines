package dev.pelotasplus.historyline

import dev.pelotasplus.historyline.data.SAME
import dev.pelotasplus.historyline.data.cp437
import dev.pelotasplus.historyline.data.gameTexts
import dev.pelotasplus.historyline.data.nameOf
import dev.pelotasplus.historyline.data.unitTypes
import dev.pelotasplus.historyline.english.ENGLISH
import dev.pelotasplus.historyline.render.Pen
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class EnglishWordsTest {
    private val room by lazy { Room(Original.files) }
    private val german by lazy { gameTexts(Original.files.read("game.txt")) }
    private val texts by lazy { english.gameTexts() }
    private val types by lazy { unitTypes(Original.files.read("unit.dat")) }

    private fun name(number: Int) = "%02X".format(number)
    private fun bars(text: ByteArray) = text.count { it == '|'.code.toByte() }

    @Test
    fun everyTextOfTheBattleIsTranslated() {
        val withLetters = german.indices.filter { n -> cp437(german[n]).any(Char::isLetter) }
        assertEquals(withLetters.map(::name), ENGLISH.gameTexts.keys.sorted().map(::name))
        assertEquals(german.size, texts.size)
    }

    @Test
    fun whatIsTheSameSaysSo() {
        assertNone("as in German", ENGLISH.gameTexts.filter { (n, text) -> text == cp437(german[n]) }.map { name(it.key) })
        assertNone("names as in German", types.filter { ENGLISH.units[it.number] == it.name }.map { it.name })
    }

    @Test
    fun everySignIsInTheFont() {
        assertNone("texts", ENGLISH.gameTexts.filterValues { it != SAME }.keys.flatMap { n -> room.missing(texts[n]).map { "${name(n)} $it" } })
        assertNone("names", types.flatMap { type -> room.missing(english.nameOf(type)).map { "${type.number} $it" } })
    }

    @Test
    fun linesStayLines() {
        val withNumbers = listOf(0x06, 0x0A, 0x12, 0x22, 0x23, 0x25)
        assertNone("lines", german.indices.filter { n ->
            if (n in withNumbers) bars(texts[n]) != bars(german[n]) else bars(texts[n]) > bars(german[n])
        }.map(::name))
    }

    @Test
    fun everyTextHasRoom() {
        val limits = buildMap {
            fun room(pixels: Int, vararg numbers: Int) = numbers.forEach { put(it, pixels) }
            room(76, 0x01, 0x08, 0x09)
            room(90, 0x02)
            room(57, 0x03, 0x04, 0x05)
            room(44, 0x06, 0x25)
            room(96, 0x07, 0x1C)
            room(52, 0x0A)
            room(60, 0x0B, 0x0F, 0x10)
            room(114, 0x11)
            room(46, 0x12)
            room(84, 0x13)
            room(98, 0x1D, 0x1E)
            room(30, 0x22)
            room(78, 0x23)
            room(58, 0x24)
            room(80, 0x26, 0x27, 0x28, 0x29, 0x2A)
        }
        assertNone("too wide", limits.filter { (n, pixels) -> room.width(texts[n]) > pixels }.map { "${name(it.key)} ${room.width(texts[it.key])}" })
        assertNone("messages", (0x32..0x72).filter { n ->
            val left = 0x3E - Pen.half(texts[n])
            texts[n].size > 38 || left < 5 || left + room.width(texts[n]) > if (n == 0x59) 0x62 else 0x94
        }.map(::name))
    }

    @Test
    fun namesOfUnitsHaveRoom() {
        assertEquals(types.size, ENGLISH.units.size)
        assertNone("names", types.map { english.nameOf(it) }.filter { it.size !in 1..16 || room.width(it) > 68 }.map { it.decodeToString() })
    }

    @Test
    fun theHeadsStandOverTheirColumns() {
        val words = texts[0x0B].decodeToString()
        val starts = words.indices.filter { words[it] != ' ' && (it == 0 || words[it - 1] == ' ') }.map { room.width(words.take(it).encodeToByteArray()) }
        assertEquals(3, starts.size)
        for ((start, places) in starts.zip(listOf(0..6, 18..24, 36..42))) assertTrue(start in places, "$starts")
    }
}
