package dev.pelotasplus.historyline.render

import dev.pelotasplus.historyline.data.DosProgram
import dev.pelotasplus.historyline.data.GameFiles
import dev.pelotasplus.historyline.data.NewUnitPage
import dev.pelotasplus.historyline.data.SmallFont
import dev.pelotasplus.historyline.data.dosLetters
import dev.pelotasplus.historyline.data.names
import dev.pelotasplus.historyline.data.pictures
import dev.pelotasplus.historyline.data.screen
import dev.pelotasplus.historyline.data.unitTypes

internal class NewUnitPainter(files: GameFiles, private val menu: MenuPainter) {
    private val months = DosProgram(files.read("hl.exe"), DosProgram.HL).at(0x3CB1, 0x00A5)
    private val flags = files.pictures("lib/fahnen.dat").associateBy { it.name }
    private val ground = screen(files.read("newunit.lbm"))
    private val font = SmallFont(files.read("lib/newchar6.lib"), files.read("lib/newchar6.dat"))
    private val types = unitTypes(files.read("unit.dat"))
    private val bigUnits = files.pictures("lib/bigunit.lib").associateBy { it.name }
    private val bigUnitNames = names(files.read("lib/bigunit.dat"))
    private val units = files.pictures("lib/unit.dat", "lib/unit.lib")

    fun draw(to: Framebuffer, page: NewUnitPage) = when (page) {
        is NewUnitPage.Side -> side(to, page)
        is NewUnitPage.Unit -> unit(to, page)
    }

    private fun side(to: Framebuffer, page: NewUnitPage.Side) {
        val month = generateSequence(MONTH * page.month) { it + 1 }.map(months::u8).takeWhile { it != 0 }.map { it.toByte() }.toList()
        val date = month.toByteArray() + " - ${page.year}".encodeToByteArray()
        menu.newUnits(to, "NEUE EINHEITEN".encodeToByteArray(), date, flags.getValue(if (page.isFrench) "FA_FRA" else "FA_GER"))
    }

    private fun unit(to: Framebuffer, page: NewUnitPage.Unit) {
        val type = types[page.type]
        val pen = Pen(to, font)
        fun name(x: Int, y: Int, text: String) = pen.write(x, y, dosLetters(text), NAME)
        fun value(x: Int, y: Int, text: String) = pen.write(x, y, dosLetters(text), VALUE)

        to.show(ground)
        name(0x15, 0x75, type.name)
        to.draw(bigUnits.getValue("UNI96HIM"), 0x19, 0x16, BIG_UNIT)
        to.draw(bigUnits.getValue(bigUnitNames[type.picture]), 0x19, 0x16 + type.pictureX, BIG_UNIT)
        to.draw(units[6 * type.number], 0x97, 0x65, page.colour + 0x20)
        name(0xAA, 0x27, "BEWAFFNUNG")
        name(0xA8, 0x2D, "STÄRKE/RADIUS")
        name(0xE1, 0x27, "LUFT")
        value(0x100, 0x27, "${type.hitAir}/${type.rangeAir - 1}")
        name(0xE1, 0x2D, "WASSER")
        value(0x100, 0x2D, "${type.hitWater}/${type.rangeGround - 1}")
        name(0xE1, 0x33, "BODEN")
        value(0x100, 0x33, "${type.hitGround}/${type.rangeGround - 1}")
        name(0xB7, 0x39, "PANZERUNG")
        value(0xF1, 0x39, "${type.armour}")
        name(0xAF, 0x40, "GESCHWINDIGKEIT")
        value(0xF1, 0x40, "${type.speed}")
        name(0xBC, 0x47, "GEWICHT")
        value(0xF1, 0x47, if (type.weight > 0) "${type.weight}" else "-")
        name(0xA8, 0x4E, "MAX. GRUPPENSTÄRKE")
        value(0xF1, 0x4E, "${type.group}")
        for ((n, line) in page.lines.withIndex()) pen.write(0x14, 0x92 + Pen.LINE * n, line, NAME)
    }

    private companion object {
        /** Bytes of a name; the one of December runs into what follows. */
        const val MONTH = 10
        const val NAME = 0x6F
        const val VALUE = 0x71
        const val BIG_UNIT = 0x40
    }
}
