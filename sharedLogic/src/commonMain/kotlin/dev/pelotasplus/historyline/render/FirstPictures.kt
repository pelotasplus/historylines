package dev.pelotasplus.historyline.render

import dev.pelotasplus.historyline.data.DosProgram
import dev.pelotasplus.historyline.data.GameFiles
import dev.pelotasplus.historyline.data.Library
import dev.pelotasplus.historyline.data.Picture
import dev.pelotasplus.historyline.data.hexMap
import dev.pelotasplus.historyline.data.names
import dev.pelotasplus.historyline.data.screen
import dev.pelotasplus.historyline.data.unitTypes

/** What the app shows until there is a game to play: the title, and the first battle as it begins. */
class FirstPictures(private val files: GameFiles) {
    class Shown(val frame: Framebuffer, val palette: Palette)

    val title: Shown = screen(files.read("hllogo.iff")).let { Shown(Framebuffer().apply { show(it) }, Palette(it.colours)) }
    val battle: Shown = battle()

    private fun battle(): Shown {
        val frame = Framebuffer().apply { show(screen(files.read("game.iff"))) }
        val map = hexMap(files.read("map/00.fin"))
        val types = unitTypes(files.read("unit.dat"))
        val hexes = BattleMap(
            DosProgram(files.read("hl.exe"), DosProgram.HL).at(0x2B77, 0x0092),
            pictures("lib/parts.dat", "lib/parts.lib"),
            pictures("lib/unit.dat", "lib/unit.lib"),
        )
        for ((viewer, corner) in listOf(0 to 0, 6 to 16).withIndex()) {
            BattleMap.window(viewer) { column, row, x, y ->
                val cell = (corner.second + row) * map.width + corner.first + column
                hexes.ground(frame, map.grounds[cell].toInt() and 0xFF, x, y)
                val unit = map.units[cell].toInt() and 0xFF
                if (unit != NO_UNIT) {
                    val type = unit shr 1
                    val side = unit and 1
                    val isHidden = types[type].flags2 and HIDDEN != 0
                    if (!isHidden || side == viewer) hexes.unit(frame, type, if (side == 0) DOWN else UP, side, x, y)
                }
            }
        }
        return Shown(frame, Palette(files.read("00.pal")))
    }

    private fun pictures(names: String, library: String): List<Picture> {
        val byName = Library(files.read(library)).pictures().associateBy { it.name }
        return names(files.read(names)).map(byName::getValue)
    }

    private companion object {
        const val NO_UNIT = 0xFF
        const val HIDDEN = 2
        const val UP = 0
        const val DOWN = 3
    }
}
