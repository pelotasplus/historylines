package dev.pelotasplus.historyline.render

import dev.pelotasplus.historyline.data.Bytes
import dev.pelotasplus.historyline.data.Picture

/** The hexes of a battle, in a window for each side. [units] has six directions of each type. */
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

    fun ground(frame: Framebuffer, number: Int, x: Int, y: Int) {
        val picture = grounds[number]
        for (i in hexagon) frame.pixels[(y + i / SIZE) * Framebuffer.WIDTH + x + i % SIZE] = picture.pixels[i]
    }

    fun unit(frame: Framebuffer, type: Int, direction: Int, side: Int, x: Int, y: Int) =
        frame.draw(units[type * DIRECTIONS + direction], x, y, if (side == 0) 0x20 else 0x30)

    companion object {
        const val COLUMNS = 9
        const val ROWS = 7
        const val DIRECTIONS = 6
        private const val SIZE = 24
        private const val PLANE_ROW = 80

        /** Column by column, each from the top: units lie over the hexes to their left. */
        inline fun window(side: Int, draw: (column: Int, row: Int, x: Int, y: Int) -> Unit) {
            for (column in 0 until COLUMNS) {
                for (row in 0 until ROWS) draw(column, row, 160 * side + 16 * column, SIZE * row + 12 * (column and 1))
            }
        }
    }
}
