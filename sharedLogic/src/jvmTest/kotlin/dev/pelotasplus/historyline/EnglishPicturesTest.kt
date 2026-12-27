package dev.pelotasplus.historyline

import dev.pelotasplus.historyline.data.NewUnitPage
import dev.pelotasplus.historyline.data.Newspaper
import dev.pelotasplus.historyline.data.bestList
import dev.pelotasplus.historyline.data.newUnitPages
import dev.pelotasplus.historyline.flow.Machine
import dev.pelotasplus.historyline.flow.extro
import dev.pelotasplus.historyline.flow.intro
import dev.pelotasplus.historyline.render.BattleArt
import dev.pelotasplus.historyline.render.Framebuffer
import dev.pelotasplus.historyline.render.MenuPainter
import dev.pelotasplus.historyline.render.NewUnitPainter
import dev.pelotasplus.historyline.render.Palette
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test

/** Draws what a person has to look at into the folder of -Dhistoryline.pictures. */
class EnglishPicturesTest {
    private val folder: File? = System.getProperty("historyline.pictures")?.let(::File)

    private fun write(name: String, page: Framebuffer, palette: Palette) {
        val colours = palette.argb()
        val image = BufferedImage(320, 200, BufferedImage.TYPE_INT_RGB)
        for (i in page.pixels.indices) image.setRGB(i % 320, i / 320, colours[page.pixels[i].toInt() and 0xFF])
        File(folder, "$name.png").apply { parentFile.mkdirs() }.let { ImageIO.write(image, "png", it) }
    }

    @Test
    fun menu() {
        if (folder == null) return
        val painter = MenuPainter(english)
        val choices = painter.data.firstChoices
        fun show(name: String, draw: MenuPainter.(Framebuffer) -> Unit) = write("menu/$name", Framebuffer().also { painter.draw(it) }, painter.palette)
        for ((page, record) in painter.data.pages.withIndex()) for (line in record.items.indices) show("page-$page-$line") { page(it, page, line, choices, "PULSE") }
        show("best") { best(it, 0, bestList(null)) }
        show("load") { askNumber(it) }
        show("load-none") { noSuchGame(it) }
        show("name") { askName(it, 0) }
        for (side in 0..1) show("country-$side") { country(it, side) }
        val units = NewUnitPainter(english, painter)
        for (level in 0 until 48) for ((n, page) in newUnitPages(english, level).withIndex()) {
            val palette = if (page is NewUnitPage.Side) painter.palette else Palette(english.read("00.pal"))
            write("units/%02d-$n".format(level), Framebuffer().also { units.draw(it, page) }, palette)
        }
    }

    @Test
    fun papers() {
        if (folder == null) return
        val palette = Palette(english.read("txt/zwtxt.pal"))
        for (n in 0 until 48) {
            val paper = Newspaper(english, n)
            for ((part, first) in (0 until paper.column.rows step 180).withIndex()) {
                val page = Framebuffer().apply { show(paper.page) }
                paper.column.draw(page.pixels, first, 24, 10, 180)
                write("papers/%02d-$part".format(n), page, palette)
            }
        }
    }

    @Test
    fun shows() {
        if (folder == null) return
        for ((name, machine) in listOf("intro" to Machine(english) { intro(english) }, "extro" to Machine(english) { extro(english) })) {
            var step = 0
            while (!machine.isOver) {
                machine.step(emptyList())
                if (step++ % 450 == 440) {
                    val image = BufferedImage(320, 200, BufferedImage.TYPE_INT_RGB)
                    for (i in machine.shown.pixels.indices) image.setRGB(i % 320, i / 320, machine.colours[machine.shown.pixels[i].toInt() and 0xFF])
                    File(folder, "shows/$name-%06d.png".format(step)).apply { parentFile.mkdirs() }.let { ImageIO.write(image, "png", it) }
                }
            }
        }
    }

    @Test
    fun battle() {
        if (folder == null) return
        val palette = Palette(Original.files.read("00.pal"))
        val names = Original.captured("screens").filter { it.endsWith(".mem.gz") }.map { it.removeSuffix(".mem.gz") }
        for (name in names) {
            val memory = Memory(name, "screens")
            write("battle/$name", BattlePainterTest().draw(memory, listOf(0x4C, 0x33), null, BattleArt(english, memory.isWinter)), palette)
        }
        for (name in listOf("save", "limit", "transport", "load", "turn")) {
            val seen = mutableSetOf<Int>()
            var n = 0
            Frames("battle-$name", english) {
                n++
                if (seen.add(it.pixels.contentHashCode()) && n % 25 == 1) write("frames/$name-$n", it, palette)
            }.difference()?.also { println("$name: $it") }
        }
    }
}
