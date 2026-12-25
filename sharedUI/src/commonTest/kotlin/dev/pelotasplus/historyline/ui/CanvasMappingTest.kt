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
}
