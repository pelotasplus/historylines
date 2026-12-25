package dev.pelotasplus.historyline.ui

import androidx.compose.ui.geometry.Rect
import dev.pelotasplus.historyline.render.Framebuffer
import kotlin.math.floor
import kotlin.math.roundToInt

object CanvasMapping {
    /** The largest 4:3 rectangle in the middle of [w] by [h], in whole pixels; empty when there is no room. */
    fun destRect(w: Float, h: Float): Rect {
        val scale = minOf(w / 4f, h / 3f)
        val width = (4f * scale).roundToInt()
        val height = (3f * scale).roundToInt()
        if (width < 1 || height < 1) return Rect.Zero
        val left = ((w - 4f * scale) / 2f).roundToInt().toFloat()
        val top = ((h - 3f * scale) / 2f).roundToInt().toFloat()
        return Rect(left, top, left + width, top + height)
    }

    /** The pixel of the game at a place on a canvas of [w] by [h]; beside the picture the nearest one. */
    fun pixelAt(x: Float, y: Float, w: Float, h: Float): Pair<Int, Int> {
        val picture = destRect(w, h)
        if (picture.isEmpty) return 0 to 0
        fun pixel(at: Float, size: Float, pixels: Int) = floor(at * pixels / size).toInt().coerceIn(0, pixels - 1)
        return pixel(x - picture.left, picture.width, Framebuffer.WIDTH) to pixel(y - picture.top, picture.height, Framebuffer.HEIGHT)
    }
}
