package dev.pelotasplus.historyline.render

import dev.pelotasplus.historyline.data.DosProgram
import dev.pelotasplus.historyline.data.GameFiles
import dev.pelotasplus.historyline.data.Library
import dev.pelotasplus.historyline.data.Picture
import dev.pelotasplus.historyline.data.Screen
import dev.pelotasplus.historyline.data.SmallFont
import dev.pelotasplus.historyline.data.UnitType
import dev.pelotasplus.historyline.data.dosLetters
import dev.pelotasplus.historyline.data.gameTexts
import dev.pelotasplus.historyline.data.names
import dev.pelotasplus.historyline.data.screen

/** The pictures, texts and colours of the battle screens, see THE BATTLE SCREENS in historyline.chani. */
internal class BattleArt(files: GameFiles, isWinter: Boolean) {
    /** Adds [more] to [colours]; the original's 255 is none at all. */
    class Tint(val colours: IntRange, val more: Int)

    private val program = DosProgram(files.read("hl.exe"), DosProgram.HL)
    private val season = if (isWinter) "w" else "s"

    val screen: Screen = screen(files.read("game.iff"))
    val texts: List<ByteArray> = gameTexts(files.read("game.txt"))
    val font = SmallFont(files.read("lib/newchar6.lib"), files.read("lib/newchar6.dat"))
    val hexes = BattleMap(
        program.at(0x2B77, 0x0092),
        files.pictures("lib/parts.dat", "lib/part$season.lib"),
        files.pictures("lib/unit.dat", "lib/unit.lib"),
    )
    val cursors = files.pictures("lib/cursor.lib")
    val experience = files.pictures("lib/exp.lib")
    val explosion = files.pictures("lib/bum.lib")
    val panels = files.pictures("lib/newshop.lib")
    val tints: List<Tint> = program.at(0x3465, 0x000A).let { b -> List(16) { Tint(b.u8(3 * it)..b.u8(3 * it + 1), b.u8(3 * it + 2)) } }
    val frequencies: List<Int> = program.at(STATE, 0x000E).let { listOf(it.u8(1), it.u8(0)) }

    private val colours = files.read("amok.dat")
    val plain = colour(0x0B)
    val second = colour(0x0C)
    val first = colour(0x0D)
    val overviewGround = colour(0x0E)

    /** How many of [explosion] are shown, from the last. */
    val explosions = colour(8)
    val pictureGround = colour(0x10)
    val activeDots = List(2) { colour(0x20 + it) }
    val dots = List(2) { colour(0x22 + it) }

    private val bigUnits = files.pictures("lib/bigunit.lib").associateBy { it.name }
    private val bigUnitNames = names(files.read("lib/bigunit.dat"))
    private val sky = bigUnits.getValue("UNI96HIM")

    private class BigPlace(val x: Int, val y: Int, val textX: Int, val textY: Int)

    private val bigPlaces = program.at(STATE, 0x0215).let { b -> List(4) { BigPlace(b.u16(8 * it), b.u16(8 * it + 2), b.u16(8 * it + 4), b.u16(8 * it + 6)) } }

    val overviewTable = files.read("lib/umapdata.dat")
    private val overviewPieces = listOf("2", "a").map { files.pictures("lib/umapda$season$it.lib") }
    val overviewSigns: List<Int> = program.at(0x3468, 0x000C).let { b -> List(12) { b.u8(it) } }
    val overviewRivers: List<Int> = program.at(0x3468, 0x0018).let { b -> List(8) { b.u16(2 * it) } }.let { if (isWinter) it.drop(4) else it }

    fun overviewPieces(scale: Int): List<Picture> = overviewPieces[scale - 1]

    private fun colour(number: Int) = colours[number].toInt() and 0xFF

    enum class BigUnitAt { ATTACKER, UNIT_SCREEN, HOLDER, DEFENDER }

    /** All but the one on the unit screen are half as large. */
    fun bigUnit(pen: Pen, at: BigUnitAt, left: Int, type: UnitType) {
        val place = bigPlaces[at.ordinal]
        val picture = bigUnits.getValue(bigUnitNames[type.picture])
        val x = left + place.x
        if (at == BigUnitAt.UNIT_SCREEN) {
            pen.page.draw(sky, x, place.y, BIG_UNIT)
            pen.page.draw(picture, x, place.y + type.pictureX, BIG_UNIT)
        } else {
            pen.page.drawHalf(sky, x, place.y, BIG_UNIT)
            pen.page.drawHalf(picture, x, place.y + type.pictureX / 2, BIG_UNIT)
        }
        val name = dosLetters(type.name)
        val isOnBoard = at == BigUnitAt.ATTACKER || at == BigUnitAt.DEFENDER
        pen.write(left + place.textX + if (isOnBoard) 1 else 0x37 - Pen.half(name), place.textY, name, second)
    }

    companion object {
        private const val STATE = 0x3473
        private const val BIG_UNIT = 0x40

        fun sideColour(side: Int) = if (side == 1) 0x30 else 0x20

        private fun GameFiles.pictures(library: String): List<Picture> = Library(read(library)).pictures()

        private fun GameFiles.pictures(names: String, library: String): List<Picture> {
            val byName = pictures(library).associateBy { it.name }
            return names(read(names)).map(byName::getValue)
        }
    }
}
