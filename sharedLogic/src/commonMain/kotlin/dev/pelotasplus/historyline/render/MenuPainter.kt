package dev.pelotasplus.historyline.render

import dev.pelotasplus.historyline.data.Best
import dev.pelotasplus.historyline.data.Box
import dev.pelotasplus.historyline.data.GameFiles
import dev.pelotasplus.historyline.data.Level
import dev.pelotasplus.historyline.data.MenuData
import dev.pelotasplus.historyline.data.MenuItem
import dev.pelotasplus.historyline.data.Picture
import dev.pelotasplus.historyline.data.Point
import dev.pelotasplus.historyline.data.Screen
import dev.pelotasplus.historyline.data.levels
import dev.pelotasplus.historyline.data.pictures
import dev.pelotasplus.historyline.data.screen

/** The pages, questions and lists of the menu; the numbers are those of THE MAIN MENU in historyline.chani. */
internal class MenuPainter(files: GameFiles) {
    enum class Ground(val file: String) { MENU("mnutit.iff"), BEST("mnuscore.iff"), COUNTRY("mnufahn.iff") }

    private class Letters(files: GameFiles, name: String, private val gap: Int) {
        private val pictures = files.pictures(name)

        fun width(text: ByteArray): Int = text.sumOf { sign -> number(sign)?.let { pictures[it].width + gap } ?: 0 }

        fun write(to: Framebuffer, x: Int, y: Int, text: ByteArray, colour: Int = 0) {
            var at = x
            for (sign in text) {
                val number = number(sign) ?: continue
                to.draw(pictures[number], at, if (number in RAISED) y - 6 else y, colour)
                at += pictures[number].width + gap
            }
        }

        private fun number(sign: Byte): Int? = when (val c = sign.toInt().toChar()) {
            in '0'..'9' -> c - '0'
            in 'A'..'Z' -> c - 'A' + 10
            in 'a'..'z' -> c - 'a' + 10
            else -> SIGNS.indexOf(c).takeIf { it >= 0 }?.plus(36)
        }

        private companion object {
            const val SIGNS = "!?-.$%&#[] "
            val RAISED = 36..43
        }
    }

    val data = MenuData(files.read("mnudata.dat"))
    val levels: List<Level> = levels(files.read("codes.dat"))

    private val big = Letters(files, "mnuchr18.lib", 0)
    private val middle = Letters(files, "mnuchr14.lib", 3)
    private val narrow = Letters(files, "mnuchr14.lib", 2)
    private val small = Letters(files, "mnuchr8.lib", 1)
    private val icons = files.pictures("mnuicon.lib")
    private val flags = files.pictures("mnufahn.lib")
    private val misc = files.pictures("mnumisc.lib")
    private val grounds: Map<Ground, Screen> = Ground.entries.associateWith { screen(files.read(it.file)) }

    val pointer: Picture = misc[0]

    /** All three grounds have the same. */
    val palette = Palette(grounds.getValue(Ground.MENU).colours)

    /** The original leaves out the last item of a page, whose box in the file is over an arrow in the picture. */
    private val boxes: List<List<Box>> = data.pages.map { page ->
        page.items.mapIndexed { line, number ->
            val item = data.items[number]
            if (line == page.items.lastIndex) return@mapIndexed item.box
            val left = page.itemsAt.x
            val top = page.itemsAt.y + LINE * line
            Box(left, top, left + item.choices.maxOf(big::width) + 0x27, top + 0x15)
        }
    }

    fun ground(to: Framebuffer, ground: Ground, x: Int = 0, y: Int = 0, width: Int = Framebuffer.WIDTH, height: Int = Framebuffer.HEIGHT) {
        val pixels = grounds.getValue(ground).pixels
        for (row in y until y + height) {
            val from = row * Framebuffer.WIDTH + x
            pixels.copyInto(to.pixels, from, from, from + width)
        }
    }

    fun page(to: Framebuffer, page: Int, line: Int, choices: List<Int>, code: String) {
        ground(to, Ground.MENU)
        help(to, page, line)
        for (each in data.pages[page].items.indices) drawItem(to, page, each, choices, code)
        with(data.pages[page]) { big.write(to, titleAt.x + 0x12, titleAt.y + 5, title, 0x70) }
    }

    /** One line again, after its choice has changed. */
    fun item(to: Framebuffer, page: Int, line: Int, choices: List<Int>, code: String) {
        with(boxes[page][line]) { ground(to, Ground.MENU, left, top, right - left, bottom - top) }
        drawItem(to, page, line, choices, code)
    }

    private fun drawItem(to: Framebuffer, page: Int, line: Int, choices: List<Int>, code: String) {
        val number = data.pages[page].items[line]
        val item = data.items[number]
        if (item.isHidden) return
        val at = data.pages[page].itemsAt
        val y = at.y + LINE * line
        to.draw(icons[item.icons[choices[number]]], at.x, y)
        val text = if (item.kind == MenuItem.Kind.CODE) codeText(code) else item.choices[choices[number]]
        big.write(to, at.x + TEXT_X, y + TEXT_Y, text)
    }

    /** The text of the item that has the code of a level. */
    fun codeText(code: String): ByteArray =
        data.items.first { it.kind == MenuItem.Kind.CODE }.choices[0].copyOf(CODE_AT) + "$code]".encodeToByteArray()

    fun textAt(page: Int, line: Int): Point = with(boxes[page][line]) { Point(left + TEXT_X, top + TEXT_Y) }

    /** The help of a line, or the empty box. */
    fun help(to: Framebuffer, page: Int, line: Int?) {
        val at = data.pages[page].helpAt
        to.draw(misc[1], at.x, at.y)
        if (line == null) return
        val help = data.items[data.pages[page].items[line]].help
        small.write(to, at.x + 9, at.y + 3, help[0])
        small.write(to, at.x + 5, at.y + 0x0D, help[1])
        small.write(to, at.x + 5, at.y + 0x16, help[2])
    }

    /** [side]: 0 France, 1 Germany. */
    fun country(to: Framebuffer, side: Int) {
        ground(to, Ground.COUNTRY)
        writeInTheMiddle(to, 0x0A, data.texts[13])
        writeInTheMiddle(to, 0xAD, data.texts[14 + side])
        to.draw(flags[0], 0x0B, 0x33)
        to.draw(flags[1], 0xA1, 0x33)
    }

    fun askNumber(to: Framebuffer) {
        ground(to, Ground.MENU)
        for ((n, y) in listOf(6, 0x37, 0x50, 0x69, 0x82).withIndex()) writeInTheMiddle(to, y, data.texts[6 + n])
    }

    fun noSuchGame(to: Framebuffer) {
        ground(to, Ground.MENU)
        writeInTheMiddle(to, 0x50, data.texts[11])
        writeInTheMiddle(to, 0x69, data.texts[12])
    }

    fun newUnits(to: Framebuffer, title: ByteArray, date: ByteArray, flag: Picture) {
        ground(to, Ground.COUNTRY)
        writeNarrowInTheMiddle(to, 0x0C, title)
        writeNarrowInTheMiddle(to, 0xAE, date)
        to.draw(flag, 0x58, 0x37)
    }

    private fun writeNarrowInTheMiddle(to: Framebuffer, y: Int, text: ByteArray) = narrow.write(to, 0xA0 - narrow.width(text) / 2, y, text)

    fun askName(to: Framebuffer, level: Int) {
        ground(to, Ground.BEST)
        writeInTheMiddle(to, 6, "[${levels[level].code}]".encodeToByteArray())
        for ((n, y) in listOf(0x3C, 0x55, 0x6E).withIndex()) {
            writeNarrowInTheMiddle(to, y, data.texts[1 + n])
        }
    }

    fun best(to: Framebuffer, level: Int, list: List<Best>) {
        ground(to, Ground.BEST)
        writeInTheMiddle(to, 6, "[${levels[level].code}]".encodeToByteArray())
        writeInTheMiddle(to, 0xAE, data.texts[5])
        for ((n, best) in list.sortedByDescending { it.score }.withIndex()) {
            val y = 0x38 + LINE * n
            middle.write(to, 0xAF, y, ByteArray(best.name.length) { best.name[it].code.toByte() })
            middle.write(to, 0x41, y, best.score.toString().padStart(5, '0').encodeToByteArray())
        }
    }

    /** Where a key puts the pointer. */
    fun middle(page: Int, line: Int): Point =
        with(boxes[page][line]) { Point(left + (right - left) / 2, top + (bottom - top) / 2) }

    fun lineAt(page: Int, x: Int, y: Int): Int? =
        boxes[page].indexOfFirst { x >= it.left && x < it.right && y >= it.top && y < it.bottom }.takeIf { it >= 0 }

    fun write(to: Framebuffer, x: Int, y: Int, text: ByteArray) = big.write(to, x, y, text)

    fun width(text: ByteArray): Int = big.width(text)

    fun writeInTheMiddle(to: Framebuffer, y: Int, text: ByteArray) = big.write(to, 0xA0 - big.width(text) / 2, y, text)

    companion object {
        /** The first letter of the code in its item's text. */
        const val CODE_AT = 7
        private const val LINE = 0x18
        private const val TEXT_X = 0x26
        private const val TEXT_Y = 2
    }
}
