package dev.pelotasplus.historyline.ui

import androidx.compose.ui.geometry.Rect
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
}
