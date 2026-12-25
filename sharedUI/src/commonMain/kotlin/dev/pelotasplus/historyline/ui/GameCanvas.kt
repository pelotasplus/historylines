package dev.pelotasplus.historyline.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import dev.pelotasplus.historyline.render.FirstPictures
import dev.pelotasplus.historyline.render.Framebuffer

/** Every pixel is opaque. */
expect fun uploadPixels(argb: IntArray, width: Int, height: Int): ImageBitmap

/** Stretched to 4:3, on black, without smoothing. */
@Composable
fun GameCanvas(shown: FirstPictures.Shown, modifier: Modifier = Modifier) {
    val image = remember(shown) {
        val colours = shown.palette.argb()
        val pixels = shown.frame.pixels
        uploadPixels(IntArray(pixels.size) { colours[pixels[it].toInt() and 0xFF] }, Framebuffer.WIDTH, Framebuffer.HEIGHT)
    }
    Canvas(modifier) {
        drawRect(Color.Black)
        val to = CanvasMapping.destRect(size.width, size.height)
        if (to.isEmpty) return@Canvas
        drawImage(
            image,
            dstOffset = IntOffset(to.left.toInt(), to.top.toInt()),
            dstSize = IntSize(to.width.toInt(), to.height.toInt()),
            filterQuality = FilterQuality.None,
        )
    }
}
