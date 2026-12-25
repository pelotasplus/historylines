package dev.pelotasplus.historyline.render

import dev.pelotasplus.historyline.data.Picture
import dev.pelotasplus.historyline.data.Screen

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
    }
}
