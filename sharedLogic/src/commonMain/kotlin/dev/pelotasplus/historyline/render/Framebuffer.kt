package dev.pelotasplus.historyline.render

import dev.pelotasplus.historyline.data.Picture
import dev.pelotasplus.historyline.data.Screen

/** The 320 by 200 colour numbers on the screen. */
class Framebuffer {
    val pixels = ByteArray(WIDTH * HEIGHT)

    /** Adds [base] to the colours. What lies outside is left out. */
    fun draw(picture: Picture, x: Int, y: Int, base: Int = 0) {
        val key = picture.key.toByte()
        for (row in 0 until picture.height) {
            val toY = y + picture.y + row
            if (toY !in 0 until HEIGHT) continue
            for (column in 0 until picture.width) {
                val toX = x + picture.x + column
                val value = picture.pixels[row * picture.width + column]
                if (value != key && toX in 0 until WIDTH) pixels[toY * WIDTH + toX] = (value + base).toByte()
            }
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
