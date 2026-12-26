package dev.pelotasplus.historyline.data

import dev.pelotasplus.historyline.render.Framebuffer

/** A text with marks such as ^F1, laid out as the original does it while it scrolls up. */
internal class Column(
    text: ByteArray,
    fonts: List<TimesFont>,
    pictures: List<Picture>,
    width: Int,
    ink: Int,
    before: ColumnLayout.Rest = ColumnLayout.Rest(),
    end: Int = 9999,
) {
    private val across = width + MARGIN
    private val pixels: ShortArray

    /** How many can come up until the text says that it ends. */
    val rows: Int

    /** What the text asks for when so many rows have come up, that of the end included. */
    val programs: Map<Int, Int>

    /** By the number of rows that have come up. */
    private val rests: List<ColumnLayout.Rest>

    init {
        val layout = ColumnLayout(text, fonts, pictures, across, before, end)
        rows = layout.run()
        rests = listOf(before) + layout.rests
        programs = layout.programs
        pixels = ShortArray(across * rows) { NOTHING }
        for (placed in layout.pictures) for ((i, value) in placed.picture.pixels.withIndex()) {
            dot(placed.x + i % placed.picture.width, placed.y + i / placed.picture.width, value.toInt() and 0xFF)
        }
        for (line in layout.lines) draw(line, ink)
    }

    /** [shown] rows have come up; the end of the text is one more than all [rows]. */
    fun rest(shown: Int): ColumnLayout.Rest = rests[shown]

    /** The colour numbers, or ffffh where nothing is. */
    fun row(y: Int): IntArray = IntArray(across) { pixels[y * across + it].toInt() and 0xFFFF }

    /** The window shows [first] and the [height] - 1 rows after it, if there are any. */
    fun draw(page: ByteArray, first: Int, left: Int, top: Int, height: Int) {
        for (y in maxOf(first, 0) until minOf(first + height, rows)) {
            val to = (top + y - first) * Framebuffer.WIDTH + left
            for (x in 0 until minOf(across, Framebuffer.WIDTH - left)) {
                val value = pixels[y * across + x]
                if (value != NOTHING) page[to + x] = value.toByte()
            }
        }
    }

    private fun dot(x: Int, y: Int, value: Int) {
        if (y in 0 until rows && x < across) pixels[y * across + x] = value.toShort()
    }

    /** In four planes of two pixels a byte. */
    private fun draw(line: ColumnLayout.Line, ink: Int) {
        val bytes = across / 8
        val planes = List(4) { ByteArray(bytes * (line.font.height + 2)) }
        for ((x, sign) in line.letters) line.font.letters[sign]?.let { put(it, planes, bytes, x) }
        for ((plane, data) in planes.withIndex()) for ((at, byte) in data.withIndex()) {
            for ((x, value) in listOf(byte.toInt() shr 4 and 15, byte.toInt() and 15).withIndex()) {
                if (value != 0) dot(at % bytes * 8 + plane + 4 * x, line.y + at / bytes, value + ink)
            }
        }
    }

    /** As the original's put_glyph: at the right edge a letter goes on at the left, a row below. */
    private fun put(letter: TimesLetter, planes: List<ByteArray>, bytes: Int, x: Int) {
        val size = letter.planes.size / 2
        for (n in 0..3) {
            val plane = planes[x + n and 3]
            val isMoved = x + n and 4 != 0
            for (y in 0 until letter.rows) {
                val at = y * bytes + (x + n shr 3)
                val from = (n * letter.rows + y) * letter.bytesARow + if (isMoved) size else 0
                val before = plane[at].toInt()
                letter.planes.copyInto(plane, at, from, from + letter.bytesARow)
                if (isMoved) plane[at] = (plane[at].toInt() or before).toByte()
            }
        }
    }

    private companion object {
        const val MARGIN = 8
        const val NOTHING: Short = -1
    }
}
