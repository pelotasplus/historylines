package dev.pelotasplus.historyline.render

import dev.pelotasplus.historyline.data.Bytes
import dev.pelotasplus.historyline.data.Picture

/** The pictures of hexes. [units] has six directions of each type. */
internal class BattleMap(hexagon: Bytes, private val grounds: List<Picture>, private val units: List<Picture>) {
    /** Rows of 24 pixels, as in the pictures of the grounds. */
    private val hexagon: List<Int> = buildList {
        var p = 0
        for (plane in 0..3) {
            while (true) {
                val place = hexagon.s16(p)
                p += 2
                if (place < 0) break
                add(place / PLANE_ROW * SIZE + place % PLANE_ROW * 4 + plane)
            }
        }
    }

    private val isHex = BooleanArray(SIZE * SIZE).also { all -> this.hexagon.forEach { all[it] = true } }

    /** Whether the hex covers this place of its picture. */
    fun holds(x: Int, y: Int) = x in 0 until SIZE && y in 0 until SIZE && isHex[y * SIZE + x]

    fun ground(page: Framebuffer, number: Int, x: Int, y: Int) {
        val picture = grounds[number]
        for (i in hexagon) page.pixels[(y + i / SIZE) * Framebuffer.WIDTH + x + i % SIZE] = picture.pixels[i]
    }

    /** Adds [more] to those colours of the hex that are in [colours]. */
    fun tint(page: Framebuffer, x: Int, y: Int, colours: IntRange, more: Int) {
        for (i in hexagon) {
            val at = (y + i / SIZE) * Framebuffer.WIDTH + x + i % SIZE
            val colour = page.pixels[at].toInt() and 0xFF
            if (colour in colours) page.pixels[at] = (colour + more).toByte()
        }
    }

    fun unit(page: Framebuffer, type: Int, direction: Int, x: Int, y: Int, colour: Int) =
        page.draw(units[type * DIRECTIONS + direction], x, y, colour)

    companion object {
        const val DIRECTIONS = 6
        const val SIZE = 24
        private const val PLANE_ROW = 80
    }
}
