package dev.pelotasplus.historyline

import dev.pelotasplus.historyline.data.GameFiles
import dev.pelotasplus.historyline.data.Language
import dev.pelotasplus.historyline.data.SmallFont
import dev.pelotasplus.historyline.data.Speech
import dev.pelotasplus.historyline.render.Pen

/** How far a text reaches, as [Pen] writes it. */
internal class Room(files: GameFiles) {
    private val font = SmallFont(files.read("lib/newchar6.lib"), files.read("lib/newchar6.dat"))

    fun widths(text: ByteArray): List<Int> {
        val widths = mutableListOf(0)
        var last = 0
        for (sign in text) {
            if (sign == '|'.code.toByte()) {
                widths += 0
                continue
            }
            val letter = font.letter(sign.toInt() and 0xFF)
            if (letter != null) last = letter.width
            widths[widths.lastIndex] += if (letter != null) last else last / 2
        }
        return widths
    }

    fun width(text: ByteArray): Int = widths(text).max()

    fun missing(text: ByteArray): List<Char> =
        text.map { it.toInt() and 0xFF }.filter { font.letter(it) == null && it != ' '.code && it != '|'.code }.map(Int::toChar)
}

internal val english: GameFiles by lazy { Original.files.speaking(Speech(Language.ENGLISH)) }

internal fun assertNone(what: String, wrong: List<Any>) = kotlin.test.assertTrue(wrong.isEmpty(), "$what:\n${wrong.joinToString("\n")}")
