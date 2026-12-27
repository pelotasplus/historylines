package dev.pelotasplus.historyline.render

import dev.pelotasplus.historyline.data.DosProgram
import dev.pelotasplus.historyline.data.GameFiles
import dev.pelotasplus.historyline.data.NewUnitLabels
import dev.pelotasplus.historyline.data.NewUnitPage
import dev.pelotasplus.historyline.data.SmallFont
import dev.pelotasplus.historyline.data.cp437
import dev.pelotasplus.historyline.data.dosLetters
import dev.pelotasplus.historyline.data.nameOf
import dev.pelotasplus.historyline.data.names
import dev.pelotasplus.historyline.data.pictures
import dev.pelotasplus.historyline.data.screen
import dev.pelotasplus.historyline.data.unitTypes

internal const val GERMAN_TITLE = "NEUE EINHEITEN"
private val GERMAN_LABELS = NewUnitLabels(
    weapons = "BEWAFFNUNG",
    range = "STÄRKE/RADIUS",
    air = "LUFT",
    sea = "WASSER",
    ground = "BODEN",
    armour = "PANZERUNG",
    speed = "GESCHWINDIGKEIT",
    weight = "GEWICHT",
    group = "MAX. GRUPPENSTÄRKE",
)

internal class NewUnitPainter(private val files: GameFiles, private val menu: MenuPainter) {
    private val words get() = files.translation?.newUnits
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
        val title = words?.title ?: GERMAN_TITLE
        menu.newUnits(to, title.encodeToByteArray(), date(page).encodeToByteArray(), flags.getValue(if (page.isFrench) "FA_FRA" else "FA_GER"))
    }

    fun date(page: NewUnitPage.Side): String = "${words?.months?.get(page.month) ?: month(page.month)} - ${page.year}"

    private fun month(number: Int) = cp437(months.copy(MONTH * number, 3 * MONTH))

    private fun unit(to: Framebuffer, page: NewUnitPage.Unit) {
        val type = types[page.type]
        val labels = words?.labels ?: GERMAN_LABELS
        val pen = Pen(to, font)
        fun name(x: Int, y: Int, text: String) = pen.write(x, y, dosLetters(text), NAME)
        fun width(text: String) = dosLetters(text).sumOf { font.letter(it.toInt() and 0xFF)?.width ?: 0 }

        /** Ends where the German one does. */
        fun label(x: Int, y: Int, of: (NewUnitLabels) -> String) = name(x + width(of(GERMAN_LABELS)) - width(of(labels)), y, of(labels))
        fun value(x: Int, y: Int, text: String) = pen.write(x, y, dosLetters(text), VALUE)

        to.show(ground)
        pen.write(0x15, 0x75, files.nameOf(type), NAME)
        to.draw(bigUnits.getValue("UNI96HIM"), 0x19, 0x16, BIG_UNIT)
        to.draw(bigUnits.getValue(bigUnitNames[type.picture]), 0x19, 0x16 + type.pictureX, BIG_UNIT)
        to.draw(units[6 * type.number], 0x97, 0x65, page.colour + 0x20)
        label(0xAA, 0x27) { it.weapons }
        label(0xA8, 0x2D) { it.range }
        name(0xE1, 0x27, labels.air)
        value(0x100, 0x27, "${type.hitAir}/${type.rangeAir - 1}")
        name(0xE1, 0x2D, labels.sea)
        value(0x100, 0x2D, "${type.hitWater}/${type.rangeGround - 1}")
        name(0xE1, 0x33, labels.ground)
        value(0x100, 0x33, "${type.hitGround}/${type.rangeGround - 1}")
        label(0xB7, 0x39) { it.armour }
        value(0xF1, 0x39, "${type.armour}")
        label(0xAF, 0x40) { it.speed }
        value(0xF1, 0x40, "${type.speed}")
        label(0xBC, 0x47) { it.weight }
        value(0xF1, 0x47, if (type.weight > 0) "${type.weight}" else "-")
        label(0xA8, 0x4E) { it.group }
        value(0xF1, 0x4E, "${type.group}")
        for ((n, line) in (words?.stories?.get(page.type)?.map(::dosLetters) ?: page.lines).withIndex()) pen.write(0x14, 0x92 + Pen.LINE * n, line, NAME)
    }

    private companion object {
        /** Bytes of a name; the one of December runs into what follows. */
        const val MONTH = 10
        const val NAME = 0x6F
        const val VALUE = 0x71
        const val BIG_UNIT = 0x40
    }
}
