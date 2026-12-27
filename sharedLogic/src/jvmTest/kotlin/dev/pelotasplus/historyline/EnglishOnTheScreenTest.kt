package dev.pelotasplus.historyline

import dev.pelotasplus.historyline.data.Newspaper
import dev.pelotasplus.historyline.english.ENGLISH
import dev.pelotasplus.historyline.flow.Machine
import dev.pelotasplus.historyline.flow.Scene
import dev.pelotasplus.historyline.flow.extro
import dev.pelotasplus.historyline.flow.intro
import dev.pelotasplus.historyline.render.BattleArt
import dev.pelotasplus.historyline.render.BattlePainter
import dev.pelotasplus.historyline.render.Framebuffer
import dev.pelotasplus.historyline.render.Letters
import dev.pelotasplus.historyline.render.Pen
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** That the texts are not only there, but drawn. */
class EnglishOnTheScreenTest {
    private val arts by lazy { BattleArt(Original.files, false) to BattleArt(english, false) }

    @Test
    fun newspapers() {
        fun drawn(paper: Newspaper) = Framebuffer().also { paper.column.draw(it.pixels, 0, 24, 10, 180) }.pixels
        assertNone("in German", (0 until 48).filter { drawn(Newspaper(Original.files, it)).contentEquals(drawn(Newspaper(english, it))) })
    }

    private fun pages(show: suspend Scene.() -> Unit): Set<String> {
        val machine = Machine(english, show)
        return buildSet { while (!machine.isOver) { machine.step(emptyList()); add(hash(machine.shown.pixels)) } }
    }

    @Test
    fun introAndExtro() {
        val intro = pages { intro(english) }
        val letters = Letters(english, "intro/chr14.lib", 1)
        fun question(lines: IntRange, top: Int) = Framebuffer().also { page ->
            for ((n, line) in lines.withIndex()) letters.writeInTheMiddle(page, top + 20 * n, ENGLISH.question[line].encodeToByteArray(), 0xB0)
        }
        assertTrue(hash(question(0..2, 0x50).pixels) in intro)
        assertTrue(hash(question(3..6, 0x3C).pixels) in intro)
        assertTrue((intro - pages { intro(Original.files) }).size > 200)
        assertTrue((pages { extro(english) } - pages { extro(Original.files) }).size > 200)
    }

    private fun lines(name: String): Set<String> = buildSet {
        assertEquals(null, Frames(name, english) { page -> add(Part.LEFT_LINE.hash(page)); add(Part.RIGHT_LINE.hash(page)) }.difference())
    }

    @Test
    fun messagesOfABattle() {
        val memory = Memory("battle-save-first", "frames")
        val seen = lines("battle-save") + lines("battle-limit") + lines("battle-transport")
        fun drawn(art: BattleArt, number: Int) = List(2) { side ->
            val page = Framebuffer().apply { show(art.screen) }
            BattlePainter(art, Pen(page, art.font), memory.state, memory.marks).line(side, number)
            if (side == 0) Part.LEFT_LINE.hash(page) else Part.RIGHT_LINE.hash(page)
        }
        val (german, ours) = arts
        val messages = ENGLISH.gameTexts.keys.filter { !german.texts[it].contentEquals(ours.texts[it]) }
        assertTrue(messages.count { number -> drawn(ours, number).any { it in seen } } > 5)
        assertNone("in German", messages.filter { number -> drawn(german, number).any { it in seen } })
    }

    @Test
    fun namesOfUnits() {
        val memory = Memory("01-start", "screens")
        val state = memory.state
        fun drawn(draw: BattleArt.(Framebuffer) -> Unit) = arts.toList().map { art -> Framebuffer().also { art.draw(it) }.pixels.toList() }.distinct().size
        val names = ENGLISH.units.mapIndexedNotNull { number, name -> number.takeIf { name != "=" } }
        for (unit in state.units.filter { !it.isDead && !it.isNeutral && it.type in names }.distinctBy { it.type }) {
            val type = state.type(unit)
            assertEquals(2, drawn { BattlePainter(this, Pen(it, font), state, memory.marks).unitLine(0, unit) }, "the line of ${unit.type}")
            assertEquals(2, drawn { page -> bigUnit(Pen(page, font), BattleArt.BigUnitAt.UNIT_SCREEN, 0, type) }, "the picture of ${unit.type}")
        }
    }
}
