package dev.pelotasplus.historyline.ui

import androidx.compose.ui.geometry.Rect
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CanvasMappingTest {
    @Test
    fun fourToThree() {
        assertEquals(Rect(0f, 0f, 800f, 600f), CanvasMapping.destRect(800f, 600f))
        assertEquals(Rect(100f, 0f, 900f, 600f), CanvasMapping.destRect(1000f, 600f))
        assertEquals(Rect(0f, 100f, 800f, 700f), CanvasMapping.destRect(800f, 800f))
        assertTrue(CanvasMapping.destRect(0f, 0f).isEmpty)
    }

    @Test
    fun pixelsOfThePicture() {
        fun at(x: Int, y: Int) = CanvasMapping.pixelAt(x.toFloat(), y.toFloat(), 960f, 720f)
        assertEquals(0 to 0, at(0, 0))
        assertEquals(319 to 199, at(959, 719))
        assertEquals(160 to 100, at(480, 360))
    }

    @Test
    fun besideThePictureTheNearestPixelCounts() {
        assertEquals(0 to 100, CanvasMapping.pixelAt(50f, 360f, 1160f, 720f))
        assertEquals(319 to 100, CanvasMapping.pixelAt(1159f, 360f, 1160f, 720f))
        assertEquals(0 to 0, CanvasMapping.pixelAt(5f, 5f, 0f, 0f))
    }
}
