package dev.pelotasplus.historyline

import dev.pelotasplus.historyline.data.bestList
import dev.pelotasplus.historyline.render.Framebuffer
import dev.pelotasplus.historyline.render.MenuPainter
import java.util.zip.GZIPInputStream
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals

class MenuPainterTest {
    private val painter by lazy { MenuPainter(Original.files) }
    private val atLevel0 by lazy { painter.data.firstChoices.toMutableList().also { it[7] = 0; it[8] = 1 } }

    private fun assertShows(name: String, x: Int, y: Int, draw: MenuPainter.(Framebuffer) -> Unit) {
        val frame = Framebuffer()
        painter.draw(frame)
        frame.draw(painter.pointer, x, y)
        assertContentEquals(GZIPInputStream(Original.capture("menu/$name.idx.gz").inputStream()).readBytes(), frame.pixels, name)
    }

    private fun assertPage(name: String, page: Int, line: Int, choices: List<Int> = atLevel0) {
        val at = painter.middle(page, line)
        assertShows(name, at.x, at.y) { page(it, page, line, choices, levels[0].code) }
    }

    @Test
    fun pages() {
        for (page in 0..4) assertPage("page-$page", page, 0)
        assertPage("page-1-line-1", 1, 1)
        assertPage("page-1-line-2", 1, 2)
    }

    @Test
    fun anotherChoice() {
        val changed = atLevel0.toMutableList().also { it[7] = 1 }
        assertPage("page-2-changed", 2, 1, changed)
        val at = painter.middle(2, 1)
        assertShows("page-2-changed", at.x, at.y) {
            page(it, 2, 1, atLevel0, levels[0].code)
            item(it, 2, 1, changed, levels[0].code)
        }
    }

    @Test
    fun questions() {
        assertShows("best", 0x9B, 0x5F) { best(it, 0, bestList(null)) }
        assertShows("load", 0x122, 0xB5) { askNumber(it) }
        assertShows("load-none", 0x122, 0xB5) { noSuchGame(it) }
        assertShows("country-0", 0x52, 0x58) { country(it, 0) }
        assertShows("country-1", 0xEB, 0x58) { country(it, 1) }
    }

    @Test
    fun whereTheItemsAre() {
        assertEquals(0, painter.lineAt(1, 26, 39))
        assertEquals(null, painter.lineAt(1, 25, 39))
        assertEquals(null, painter.lineAt(1, 26, 39 + 0x15))
        assertEquals(1, painter.lineAt(1, 26, 39 + 0x18))
        assertEquals(5, painter.lineAt(1, 260, 165))
        assertEquals(null, painter.lineAt(1, 26, 39 + 5 * 0x18))
        assertEquals(289 to 181, painter.middle(1, 5).let { it.x to it.y })
    }
}
