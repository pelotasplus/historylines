package dev.pelotasplus.historyline

import dev.pelotasplus.historyline.data.Animation
import dev.pelotasplus.historyline.data.ImportException
import dev.pelotasplus.historyline.data.Library
import dev.pelotasplus.historyline.data.screen
import dev.pelotasplus.historyline.render.Palette
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class PictureFilesTest {
    @Test
    fun screens() = assertDecoded("picture") { file ->
        val s = screen(Original.loaded(file))
        u16(s.width, s.height)
        bytes(s.colours)
        bytes(s.pixels)
        1
    }

    @Test
    fun libraries() = assertDecoded("library") { file ->
        val pictures = Library(Original.loaded(file)).pictures()
        for (p in pictures) {
            bytes(p.name.toByteArray(charset("IBM437")).copyOf(8))
            u16(p.key, p.x, p.y, p.width, p.height)
            bytes(p.pixels)
        }
        pictures.size
    }

    @Test
    fun animations() = assertDecoded("animation") { file ->
        val animation = Animation(Original.loaded(file))
        val page = ByteArray(64000)
        repeat(animation.size) {
            animation.apply(it, page)
            bytes(page)
        }
        animation.size
    }

    @Test
    fun totals() {
        assertEquals(66, decoded("picture").size)
        assertEquals(1481, decoded("library").sumOf { it.count })
        assertEquals(981, decoded("animation").sumOf { it.count })
    }

    @Test
    fun logo() {
        val s = screen(Original.loaded("bb.iff"))
        assertContentEquals(Original.capture("boot/logo.idx"), s.pixels)
        assertContentEquals(Original.capture("boot/logo.pal"), Palette(s.colours).vga(Palette.AT_ONCE))
    }

    @Test
    fun title() {
        val s = screen(Original.loaded("hllogo.iff"))
        assertContentEquals(Original.capture("boot/title.idx"), s.pixels)
        assertContentEquals(Original.capture("boot/title.pal"), Palette(s.colours).vga(Palette.FULL))
    }

    @Test
    fun cutFilesAreRefused() {
        for (size in listOf(0, 3, 11, 40, 5000)) {
            assertFailsWith<ImportException>("screen $size") { screen(Original.loaded("hllogo.iff").copyOf(size)) }
            assertFailsWith<ImportException>("library $size") { Library(Original.loaded("lib/unit.lib").copyOf(size)).pictures() }
            assertFailsWith<ImportException>("animation $size") { Animation(Original.loaded("zwi/zepp.ani").copyOf(size)) }
        }
    }
}
