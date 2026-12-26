package dev.pelotasplus.historyline

import dev.pelotasplus.historyline.data.newUnitPages
import dev.pelotasplus.historyline.render.Framebuffer
import dev.pelotasplus.historyline.render.MenuPainter
import dev.pelotasplus.historyline.render.NewUnitPainter
import kotlin.test.Test
import kotlin.test.assertEquals

class NewUnitsTest {
    @Test
    fun allPages() = assertDecoded("newunits") { level ->
        val painter = NewUnitPainter(Original.files, MenuPainter(Original.files))
        val pages = newUnitPages(Original.files, level.toInt())
        for (each in pages) bytes(Framebuffer().also { painter.draw(it, each) }.pixels)
        pages.size
    }

    @Test
    fun onlySomeLevelsHaveAny() {
        val with = (0 until 72).filter { newUnitPages(Original.files, it).isNotEmpty() }
        assertEquals(decoded("newunits").map { it.file.toInt() }.sorted(), with)
    }
}
