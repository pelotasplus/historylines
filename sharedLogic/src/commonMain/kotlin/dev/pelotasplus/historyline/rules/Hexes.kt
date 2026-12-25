package dev.pelotasplus.historyline.rules

import kotlin.math.abs

/** Cells are row * width + column; odd columns stand half a hex lower. */
internal class Hexes(val width: Int, val height: Int) {
    val size = width * height
    private val around = List(size) { cell -> DIRECTIONS.map { neighbour(cell, it) } }

    fun column(cell: Int): Int = cell.mod(width)
    fun row(cell: Int): Int = cell.floorDiv(width)

    /** Up, up right, down right, down, down left, up left; null beyond the map. */
    fun neighbours(cell: Int): List<Int?> = if (cell in 0 until size) around[cell] else DIRECTIONS.map { neighbour(cell, it) }

    private fun neighbour(cell: Int, direction: Int): Int? {
        val low = column(cell) and 1
        val x = column(cell) + when (direction) { 0, 3 -> 0; 1, 2 -> 1; else -> -1 }
        val y = row(cell) + when (direction) { 0 -> -1; 3 -> 1; 1, 5 -> low - 1; else -> low }
        return if (x in 0 until width && y in 0 until height) y * width + x else null
    }

    /** The number of steps. */
    fun distance(from: Int, to: Int): Int = distance(column(from), row(from), column(to), row(to))

    /** The direction from a cell to its neighbour. */
    fun direction(from: Int, to: Int): Int {
        val right = column(to) - column(from)
        val down = row(to) - row(from)
        val low = column(from) and 1
        return when {
            right == 0 -> if (down < 0) 0 else 3
            right > 0 -> if (down < low) 1 else 2
            else -> if (down < low) 5 else 4
        }
    }

    companion object {
        private val DIRECTIONS = 0..5

        fun distance(x0: Int, y0: Int, x1: Int, y1: Int): Int {
            if (y0 > y1) return distance(x1, y1, x0, y0)
            val down = if (x1 >= x0) (y1 - x1 / 2) - (y0 - x0 / 2) else (y1 - (x0 + 1) / 2) - (y0 - (x1 + 1) / 2)
            return abs(x1 - x0) + maxOf(0, down)
        }
    }
}
