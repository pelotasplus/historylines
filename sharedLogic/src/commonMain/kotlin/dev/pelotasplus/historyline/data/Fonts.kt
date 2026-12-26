package dev.pelotasplus.historyline.data

/** The font of the battle screens: NEWCHAR6.LIB, with the place of each of 256 signs in NEWCHAR6.DAT. */
internal class SmallFont(library: ByteArray, places: ByteArray) {
    private val letters: List<Picture?> = List(places.size / 2) { sign ->
        val place = Bytes(places).u16(2 * sign)
        if (place == NONE) null else picture(library.copyOfRange(minOf(place, library.size), library.size))
    }

    fun letter(sign: Int): Picture? = letters.getOrNull(sign)

    private companion object {
        const val NONE = 0xFFFF
    }
}

/**
 * [planes]: the letter in four planes of two pixels a byte, then once more 4 pixels to the right.
 * [bytesARow] and [rows] are those of one plane.
 */
class TimesLetter(val width: Int, val bytesARow: Int, val rows: Int, val planes: ByteArray)

/** A font of the newspapers: TIMES_n.NEW, and a line "sign, width" for each letter in TIMES_n.CHR. */
internal class TimesFont(letters: ByteArray, widths: ByteArray) {
    val letters: Map<Int, TimesLetter>

    init {
        val from = Bytes(letters)
        if (from.ascii(0, 4) != "PLIB") damaged()
        val lines = linesOf(widths)
        val count = from.u16(8)
        if (count == 0 || lines.size < count) damaged()
        this.letters = (0 until count).associate { n ->
            val letter = from.at(from.u16(12 + 2 * n))
            val line = lines[n]
            val width = Bytes(line).ascii(1, line.size - 1).trim().ifEmpty { "0" }.toIntOrNull() ?: damaged()
            Bytes(line).u8(0) to TimesLetter(width, letter.u16(2), letter.u16(4), letter.copy(8, 2 * letter.u16(0)))
        }
    }

    val height: Int = this.letters.values.maxOf { it.rows }

    /** The width of a blank. */
    val blank: Int = this.letters.values.sumOf { it.width } / this.letters.size

    private fun damaged(): Nothing = throw ImportException("A font is damaged.")

    private fun linesOf(data: ByteArray): List<ByteArray> {
        val lines = mutableListOf<ByteArray>()
        var start = 0
        for (i in 0..data.size) {
            if (i < data.size && data[i] != CR && data[i] != LF) continue
            if (i > start) lines += data.copyOfRange(start, i)
            start = i + 1
        }
        return lines
    }

    private companion object {
        const val CR: Byte = 13
        const val LF: Byte = 10
    }
}

internal fun timesFonts(files: GameFiles) = listOf(8, 10, 12).map { TimesFont(files.read("times_$it.new"), files.read("times_$it.chr")) }
