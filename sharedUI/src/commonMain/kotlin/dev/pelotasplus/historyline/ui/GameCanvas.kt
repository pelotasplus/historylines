package dev.pelotasplus.historyline.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import dev.pelotasplus.historyline.flow.Machine
import dev.pelotasplus.historyline.render.Framebuffer

/** Every pixel is opaque. */
expect fun uploadPixels(argb: IntArray, width: Int, height: Int): ImageBitmap

/** What [machine] shows, stretched to 4:3, on black, without smoothing. Drawn again when what [steps] reads changes. */
@Composable
internal fun GameCanvas(machine: Machine, steps: () -> Int, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        steps()
        drawRect(Color.Black)
        val to = CanvasMapping.destRect(size.width, size.height)
        if (to.isEmpty) return@Canvas
        val pixels = machine.shown.pixels
        val colours = machine.colours
        drawImage(
            uploadPixels(IntArray(pixels.size) { colours[pixels[it].toInt() and 0xFF] }, Framebuffer.WIDTH, Framebuffer.HEIGHT),
            dstOffset = IntOffset(to.left.toInt(), to.top.toInt()),
            dstSize = IntSize(to.width.toInt(), to.height.toInt()),
            filterQuality = FilterQuality.None,
        )
    }
}
