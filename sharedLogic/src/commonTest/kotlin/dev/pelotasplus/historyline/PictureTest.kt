package dev.pelotasplus.historyline

import dev.pelotasplus.historyline.data.ImportException
import dev.pelotasplus.historyline.data.Picture
import dev.pelotasplus.historyline.data.picture
import dev.pelotasplus.historyline.render.Framebuffer
import dev.pelotasplus.historyline.render.Palette
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class PictureTest {
    private fun item(form: Int, width: Int, height: Int, vararg stored: Int) =
        "INFOTEST".encodeToByteArray() + bytes(0, form, 0, 0, 0, 0, width, 0, height, 0) + bytes(*stored)

    private fun bytes(vararg values: Int) = ByteArray(values.size) { values[it].toByte() }

    @Test
    fun planes() {
        assertContentEquals(bytes(0, 1, 2, 3, 4), picture(item(0x55, 5, 1, 0, 4, 1, 2, 3)).pixels)
    }

    @Test
    fun halfBytes() {
        assertContentEquals(bytes(0, 1, 2, 3, 4), picture(item(0x50, 5, 1, 0x04, 0x10, 0x20, 0x30)).pixels)
    }

    @Test
    fun cut() {
        assertFailsWith<ImportException> { picture(item(0x55, 5, 1, 0, 4, 1, 2)) }
    }

    @Test
    fun aHugeSizeIsRefused() {
        val huge = "INFOTEST".encodeToByteArray() + bytes(0, 0x55, 0, 0, 0, 0, 0xFF, 0xFF, 0xFF, 0xFF, 1)
        assertFailsWith<ImportException> { picture(huge) }
    }

    @Test
    fun drawing() {
        val frame = Framebuffer()
        frame.draw(Picture("", 0, 1, 0, 2, 1, bytes(5, 9)), 318, 0, 0x20)
        assertEquals(mapOf(319 to 0x25), changed(frame))
    }

    @Test
    fun keyAndBase() {
        val frame = Framebuffer()
        frame.draw(Picture("", 9, 0, 0, 2, 1, bytes(9, 5)), 0, 0, 0x20)
        assertEquals(mapOf(1 to 0x25), changed(frame))
    }

    @Test
    fun onlyTheLowByteOfTheKeyCounts() {
        val frame = Framebuffer()
        frame.draw(Picture("", 0x0109, 0, 0, 2, 1, bytes(9, 5)), 0, 0)
        assertEquals(mapOf(1 to 5), changed(frame))
    }

    @Test
    fun brightness() {
        val white = Palette(ByteArray(768) { -1 })
        assertEquals(62, white.vga(0xFC)[0])
        assertEquals(63, white.vga(0xFF)[0])
        assertEquals(-1, white.argb(0xFF)[0])
    }

    private fun changed(frame: Framebuffer) = frame.pixels.withIndex().filter { it.value.toInt() != 0 }.associate { it.index to it.value.toInt() }
}
