package dev.pelotasplus.historyline.render

import dev.pelotasplus.historyline.data.Picture
import dev.pelotasplus.historyline.data.Screen
import kotlin.math.abs

/** The 320 by 200 colour numbers on the screen. */
class Framebuffer {
    val pixels = ByteArray(WIDTH * HEIGHT)

    /** Adds [base] to the colours. What lies outside, or at [bottom] and below, is left out. */
    fun draw(picture: Picture, x: Int, y: Int, base: Int = 0, bottom: Int = HEIGHT) {
        val key = picture.key.toByte()
        for (row in 0 until picture.height) {
            val toY = y + picture.y + row
            if (toY !in 0 until bottom) continue
            for (column in 0 until picture.width) {
                val toX = x + picture.x + column
                val value = picture.pixels[row * picture.width + column]
                if (value != key && toX in 0 until WIDTH) pixels[toY * WIDTH + toX] = (value + base).toByte()
            }
        }
    }

    /**
     * Its middle at [x], [y], as large as in the file at a scale of 0x100 and smaller at more, mirrored if
     * [scaleX] is less than 0 (draw_scaled).
     */
    fun drawScaled(picture: Picture, x: Int, y: Int, scaleX: Int, scaleY: Int = scaleX) {
        val key = picture.key.toByte()
        val wide = scaled(picture.width, scaleX)
        val high = scaled(picture.height, scaleY)
        val stepX = if (scaleX < 0) 1 else -1
        var toX = x - wide / 2 + if (scaleX < 0) 0 else wide
        for (column in (picture.width - 1 shl 8) downTo 0 step abs(scaleX)) {
            var toY = y - high / 2 + high
            for (row in (picture.height - 1 shl 8) downTo 0 step abs(scaleY)) {
                val value = picture.pixels[(row shr 8) * picture.width + (column shr 8)]
                if (value != key && toX in 0 until WIDTH && toY in 0 until HEIGHT) pixels[toY * WIDTH + toX] = value
                toY--
            }
            toX += stepX
        }
    }

    /** Every second pixel of every second row. */
    fun drawHalf(picture: Picture, x: Int, y: Int, base: Int) {
        for (row in 0 until picture.height / 2) for (column in 0 until (picture.width + 1) / 2) {
            val value = picture.pixels[2 * (row * picture.width + column)]
            if (value != picture.key.toByte()) pixels[(y + picture.y + row) * WIDTH + x + picture.x + column] = (value + base).toByte()
        }
    }

    fun show(screen: Screen) {
        require(screen.width == WIDTH && screen.height == HEIGHT)
        screen.pixels.copyInto(pixels)
    }

    companion object {
        const val WIDTH = 320
        const val HEIGHT = 200

        internal fun scaled(size: Int, scale: Int) = (size shl 16) / abs(scale) shr 8 and 0xFF
    }
}
