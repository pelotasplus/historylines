package dev.pelotasplus.historyline.data

/**
 * Where the lines and pictures of a [Column] stand. The original lays out a line when the row below the last one comes up,
 * and what a mark does depends on that moment.
 */
internal class ColumnLayout(
    private val text: ByteArray,
    private val fonts: List<TimesFont>,
    private val items: List<Picture>,
    private val across: Int,
    before: Rest,
    private val end: Int,
) {
    /** What the original forgets to reset: the next text begins with it. */
    class Rest(val align: Char = 'L', val blank: Int = 0, val isSkipping: Boolean = false)

    class Line(val y: Int, val font: TimesFont, val letters: List<Pair<Int, Int>>)
    class Placed(val y: Int, val x: Int, val picture: Picture)

    private enum class Side { LEFT, MIDDLE, RIGHT }
    private enum class Stop { END, WRAP, FONT_OR_SIDE, BLANK, UNKNOWN }
    private class Beside(val picture: Picture, val side: Side, var rowsLeft: Int = picture.height)

    val lines = mutableListOf<Line>()
    val pictures = mutableListOf<Placed>()

    /** After each row, that of the end included. */
    val rests = mutableListOf<Rest>()
    val programs = mutableMapOf<Int, Int>()

    private var at = 0
    private var font = fonts[0]
    private var align = before.align
    private var blank = before.blank
    private var isSkipping = before.isSkipping
    private var side = Side.RIGHT
    private val beside = mutableListOf<Beside>()
    private val waiting = mutableListOf<Pair<Int, Beside>>()
    private var y = 0

    /** The number of rows until the text ends. */
    fun run(): Int {
        var row = 0
        while (comesUp(row)) if (++row > MOST_ROWS) throw ImportException("A newspaper is damaged.")
        return row
    }

    private fun comesUp(row: Int): Boolean {
        if ((beside + waiting.map { it.second }).any { it.side == Side.MIDDLE }) isSkipping = true
        var program = 0
        while (y <= row) program = step().takeIf { it != 0 } ?: program
        beside.forEach { it.rowsLeft-- }
        beside.removeAll { it.rowsLeft <= 0 }
        when (program) {
            end -> Unit
            in 9100..9199 -> side = when (program) { 9101 -> Side.MIDDLE; 9102 -> Side.RIGHT; else -> Side.LEFT }
            in 9200..9298 -> place(items.getOrNull(program - 9200) ?: throw ImportException("A newspaper is damaged."))
        }
        rests += Rest(align, blank, isSkipping)
        if (program != 0) programs[row + 1] = program
        return program != end
    }

    private fun place(picture: Picture) {
        val x = when (side) {
            Side.MIDDLE -> (across - picture.width) shr 1
            Side.LEFT -> 0
            Side.RIGHT -> across - picture.width - 8
        }
        if (side == Side.MIDDLE) {
            blank = picture.height + 2 * GAP
            isSkipping = true
        }
        waiting += x to Beside(picture, side)
    }

    private fun next(): Int = (text.getOrNull(at)?.toInt() ?: 0).also { at++ } and 0xFF

    private fun number(): Int {
        var n = 0
        while (at < text.size && text[at] in DIGITS) n = minOf(n * 10 + (text[at++] - DIGITS.first), 99_999)
        return n
    }

    /** One line, or one blank row; the last number that a ^R gave. */
    private fun step(): Int {
        for ((x, item) in waiting) {
            beside += item
            pictures += Placed(y + 1, x, item.picture)
        }
        waiting.clear()
        if (isSkipping) {
            if (blank > 0) {
                y++
                blank--
                return 0
            }
            isSkipping = false
        }
        return Reader().read()
    }

    /** Reads one line. */
    private inner class Reader {
        private val lineFont = font
        private val room = across - 8 - beside.sumOf { it.picture.width + 2 * GAP }
        private val signs = mutableListOf<Int>()
        private var wide = 0
        private var hyphen = 0
        private var olderHyphen = 0
        private var word = 0
        private var wideAtBreak = 0
        private var wideBefore = 0
        private var newAlign = align
        private var program = 0

        fun read(): Int {
            var stop: Stop? = null
            var c = next()
            while (stop == null) {
                stop = take(c)
                if (wide >= room) stop = Stop.WRAP
                c = next()
            }
            if (signs.isNotEmpty()) finish(stop)
            when (stop) {
                Stop.END -> {
                    align = 'L'
                    at = 0
                }
                Stop.BLANK -> {
                    isSkipping = true
                    align = newAlign
                }
                Stop.FONT_OR_SIDE -> align = newAlign
                else -> Unit
            }
            return program
        }

        private fun take(c: Int): Stop? {
            when {
                at > text.size -> {
                    align = 'L'
                    return Stop.END
                }
                signs.size >= MOST_SIGNS -> return Stop.WRAP
                c == '^'.code -> return mark()
                c == '|'.code -> if (signs.isNotEmpty()) {
                    olderHyphen = hyphen
                    hyphen = signs.lastIndex
                    noteBreak()
                }
                c == BLANK || c == 10 || c == 13 -> if (c == BLANK || signs.size >= 2) {
                    while (signs.lastOrNull() == BLANK) {
                        wide -= GAP + lineFont.blank
                        signs.removeLast()
                    }
                    signs += BLANK
                    word = signs.size - 2
                    noteBreak()
                    wide += GAP + lineFont.blank
                }
                else -> {
                    signs += if (c in lineFont.letters) c else if ('.'.code in lineFont.letters) '.'.code else BLANK
                    wide += GAP + lineFont.width(signs.last())
                }
            }
            return null
        }

        private fun noteBreak() {
            wideBefore = wideAtBreak
            wideAtBreak = wide
        }

        private fun mark(): Stop? {
            when (next().toChar()) {
                'F' -> {
                    font = fonts.getOrElse(number()) { fonts[0] }
                    at--
                    return Stop.FONT_OR_SIDE
                }
                'A' -> {
                    newAlign = (text.getOrNull(at) ?: 0).toInt().toChar()
                    return Stop.FONT_OR_SIDE
                }
                'N' -> {
                    val rows = number()
                    at--
                    if (rows != 0) blank = rows
                    if (align == 'B') {
                        newAlign = 'B'
                        align = 'L'
                    }
                    return Stop.BLANK
                }
                'R' -> {
                    program = number()
                    return null
                }
                else -> return Stop.UNKNOWN
            }
        }

        /** Goes back to where the line may break, or leaves out the blanks at its end. */
        private fun finish(stop: Stop) {
            var last = signs.lastIndex
            var back = 0
            fun backTo(hyphen: Int) {
                while (last > hyphen && last > word) {
                    last--
                    back++
                }
            }
            fun addHyphen() {
                while (signs.size > last + 1) signs.removeLast()
                signs += HYPHEN
                last++
                back++
            }
            if (stop == Stop.WRAP) {
                backTo(hyphen)
                wide = wideAtBreak
                if (last == hyphen) {
                    addHyphen()
                    wide += GAP + lineFont.width(HYPHEN)
                    if (wide >= room) {
                        backTo(olderHyphen)
                        wide = wideBefore
                        if (last == olderHyphen) addHyphen()
                    }
                }
                at -= back
            } else if (stop != Stop.UNKNOWN) {
                while (last > 0 && signs[last] == BLANK) {
                    wide -= GAP + lineFont.blank
                    last--
                }
            }
            place(signs.take(last + 1))
        }

        private fun place(signs: List<Int>) {
            val left = beside.filter { it.side == Side.LEFT }.sumOf { it.picture.width + 2 * GAP }
            val extra = if (align == 'B') (room - wide shl 16) / maxOf(1, signs.size - 1) else 0
            val start = when (align) {
                'R' -> left + room - wide
                'C' -> across - wide shr 1
                else -> left
            }
            var run = start
            lines += Line(y, lineFont, signs.mapIndexed { i, sign ->
                (run + i * GAP + (extra * i shr 16) to sign).also { run += lineFont.width(sign) }
            })
            y += lineFont.height + GAP
        }
    }

    private fun TimesFont.width(sign: Int) = if (sign == BLANK) blank else letters[sign]?.width ?: 0

    private companion object {
        const val GAP = 1
        const val BLANK = 0x20
        const val HYPHEN = 0x2D

        /** A line holds no more. */
        const val MOST_SIGNS = 80
        const val MOST_ROWS = 20_000
        val DIGITS = '0'.code.toByte()..'9'.code.toByte()
    }
}
