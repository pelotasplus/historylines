package dev.pelotasplus.historyline.render

import dev.pelotasplus.historyline.data.SmallFont

/** Fills and writes on [page]. A number has the colour of the last fill, as in the original. */
internal class Pen(val page: Framebuffer, private val font: SmallFont) {
    var colour = 0

    /** [right] and [bottom] are filled, too. */
    fun fill(colour: Int, left: Int, top: Int, right: Int, bottom: Int) {
        this.colour = colour
        for (y in top..bottom) page.pixels.fill(colour.toByte(), y * Framebuffer.WIDTH + left, y * Framebuffer.WIDTH + right + 1)
    }

    fun box(left: Int, top: Int, right: Int, bottom: Int, light: Int, dark: Int, inside: Int) {
        fill(inside, left, top, right, bottom)
        fill(light, left, top, left, bottom - 1)
        fill(dark, right, top + 1, right, bottom)
        fill(light, left, top, right - 1, top)
        fill(dark, left + 1, bottom, right, bottom)
    }

    fun write(x: Int, y: Int, text: ByteArray, colour: Int) {
        var atX = x
        var atY = y
        var width = 0
        for (sign in text) {
            if (sign == NEW_LINE || sign == BAR) {
                atX = x
                atY += LINE
                continue
            }
            val letter = font.letter(sign.toInt() and 0xFF)
            if (letter == null) {
                atX += width / 2
                continue
            }
            page.draw(letter, atX, atY, colour)
            width = letter.width
            atX += width
        }
    }

    fun number(value: Int, x: Int, y: Int) = write(x, y, value.toString().encodeToByteArray(), colour)

    companion object {
        const val LINE = 6
        private const val NEW_LINE: Byte = 13
        private const val BAR = '|'.code.toByte()

        /** Half the width of a text as the original reckons it. */
        fun half(text: ByteArray) = 3 * text.size / 2
    }
}
