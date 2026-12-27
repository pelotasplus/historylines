package dev.pelotasplus.historyline

import dev.pelotasplus.historyline.data.levels
import dev.pelotasplus.historyline.flow.View
import dev.pelotasplus.historyline.render.BattleArt
import dev.pelotasplus.historyline.render.BattlePainter
import dev.pelotasplus.historyline.render.Framebuffer
import dev.pelotasplus.historyline.render.HolderPainter
import dev.pelotasplus.historyline.render.Marks
import dev.pelotasplus.historyline.render.OverviewPainter
import dev.pelotasplus.historyline.render.Pen
import dev.pelotasplus.historyline.rules.battleState
import kotlin.test.Test
import kotlin.test.assertEquals

/** Whole screens, drawn from the memory of the original, against what it showed. */
class BattlePainterTest {
    private val art = listOf(false, true).associateWith { lazy { BattleArt(Original.files, it) } }

    internal fun draw(memory: Memory, texts: List<Int?>, unitLine: Int?, art: BattleArt = this.art.getValue(memory.isWinter).value): Framebuffer {
        val page = Framebuffer().apply { show(art.screen) }
        val pen = Pen(page, art.font)
        val painter = BattlePainter(art, pen, memory.state, memory.marks)
        for (view in memory.views) {
            fun line() = texts[view.side]?.let { painter.line(view.side, it) } ?: painter.emptyLine(view.side)
            line()
            if (view.side == 0 && unitLine != null) painter.unitLine(0, memory.state.units[unitLine])
            when (view.mode) {
                View.Mode.OVERVIEW -> OverviewPainter(painter, memory.state).screen(view)
                View.Mode.HOLDER -> HolderPainter(painter, memory.state).run {
                    slot(view, view.holder!!, showsValues = true)
                    if (view.step == View.Step.LIST) {
                        list(view, memory.builds)
                        price(view, memory.builds.getOrNull(view.scroll + view.listSlot))
                        line()
                    }
                }
                View.Mode.DETAILS -> if (view.unit != 0 && memory.image.u8(0x34730 + 0x4D9A + 0x31 * view.side + 0x18) == 6) painter.unitScreen(view, view.unit)
                else {
                    painter.window(view)
                    painter.marks(view)
                    painter.information(view, memory.facts[view.side])
                }
                else -> {
                    painter.window(view)
                    painter.marks(view)
                }
            }
            painter.cursor(view)
        }
        return page
    }

    private fun assertShows(name: String, left: Int?, right: Int?, unitLine: Int? = null) {
        val ours = draw(Memory(name, "screens"), listOf(left, right), unitLine).pixels
        val theirs = unpacked("screens/$name.idx.gz")
        assertEquals(emptyList(), ours.indices.filter { ours[it] != theirs[it] }.take(8).map { Triple(it % 320, it / 320, ours[it] to theirs[it]) }, name)
    }

    @Test
    fun mapAndOverview() {
        for (name in listOf("start", "overview", "overview-moved", "overview-left")) assertShows("00-$name", null, 0x33)
        assertShows("00-building", 0x52, 0x3F)
    }

    @Test
    fun factoryUnitAndInformation() {
        for (name in listOf("start", "factory", "factory-1", "factory-2", "build", "build-1", "built", "left-factory", "unit", "info", "info-left", "reach", "way")) {
            assertShows("01-$name", null, 0x33)
        }
        assertShows("01-unit-left", null, 0x33, unitLine = 34)
    }

    @Test
    fun theRightHalfOnTheLargestMap() {
        for (name in listOf("start", "overview", "factory", "build", "build-1", "transport", "back", "unit", "reach")) assertShows("71-$name", null, null)
    }

    /** Every map as it begins: side 0 at its upper left corner, side 1 at the lower right one, then both overviews. */
    @Test
    fun allMaps() = assertDecoded("start") { file ->
        val level = file.substringAfter('/').substringBefore('.').toInt()
        val state = battleState(Original.files, level)
        val art = art.getValue(levels(Original.loaded("codes.dat"))[level].isWinter).value
        val page = Framebuffer().apply { show(art.screen) }
        val painter = BattlePainter(art, Pen(page, art.font), state, Marks(state.hexes.size))
        val views = List(2, ::View)
        views[1].corner = View.lastRow(state.hexes) * state.hexes.width + View.lastColumn(state.hexes)
        views.forEach(painter::window)
        bytes(page.pixels)
        views.forEach(OverviewPainter(painter, state)::screen)
        bytes(page.pixels)
        2
    }
}
