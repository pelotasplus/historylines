package dev.pelotasplus.historyline

import dev.pelotasplus.historyline.Scan.DOWN
import dev.pelotasplus.historyline.data.Best
import dev.pelotasplus.historyline.data.Language
import dev.pelotasplus.historyline.data.MenuData
import dev.pelotasplus.historyline.data.MenuItem
import dev.pelotasplus.historyline.data.NewUnitPage
import dev.pelotasplus.historyline.data.SAME
import dev.pelotasplus.historyline.data.Speech
import dev.pelotasplus.historyline.data.bestList
import dev.pelotasplus.historyline.data.cp437
import dev.pelotasplus.historyline.data.levels
import dev.pelotasplus.historyline.data.newUnitPages
import dev.pelotasplus.historyline.data.toBytes
import dev.pelotasplus.historyline.english.ENGLISH
import dev.pelotasplus.historyline.flow.Input
import dev.pelotasplus.historyline.render.Framebuffer
import dev.pelotasplus.historyline.render.GERMAN_TITLE
import dev.pelotasplus.historyline.render.Letters
import dev.pelotasplus.historyline.render.MenuPainter
import dev.pelotasplus.historyline.render.NewUnitPainter
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class EnglishMenuTest {
    private val german by lazy { MenuPainter(Original.files) }
    private val painter by lazy { MenuPainter(english) }
    private val room by lazy { Room(Original.files) }
    private val words = ENGLISH.newUnits

    private fun font(name: String, gap: Int) = Letters(Original.files, name, gap)
    private fun signs(text: ByteArray) = text.decodeToString().filterNot { it in 'A'..'Z' || it in '0'..'9' || it in " !?-.[]" }
    private fun picture(draw: (Framebuffer) -> Unit) = Framebuffer().also(draw).pixels

    @Test
    fun everyTextOfTheMenuIsTranslated() {
        val (theirs, ours) = german.data to painter.data
        assertEquals(theirs.texts.size, ENGLISH.menu.texts.size)
        assertEquals("[]", ours.texts[4].decodeToString())
        assertEquals(theirs.items.map { it.choices.size to it.help.size }, ENGLISH.menu.items.map { it.choices.size to it.help.size })
        assertEquals(theirs.pages.size, ENGLISH.menu.titles.size)
        assertEquals(theirs.items.map { it.kind to it.target }, ours.items.map { it.kind to it.target })
        for ((before, now) in theirs.items.zip(ours.items)) assertEquals(before.help.map { it.isEmpty() }, now.help.map { it.isEmpty() })
    }

    @Test
    fun whatIsTheSameSaysSo() {
        val shared = setOf("[START]", "[LEVEL ", "[EXTRAS]", "EXTRAS", "[COMPUTER]", "[EXIT]", " ", "")
        fun all(data: MenuData) = data.texts + data.items.flatMap { it.choices + it.help } + data.pages.map { it.title }
        val written = ENGLISH.menu.run { texts + items.flatMap { it.choices + it.help } + titles }
        assertNone("as in German", written.zip(all(german.data)).filter { (now, before) -> now == cp437(before) && now !in shared })
    }

    @Test
    fun theMenuHasRoom() {
        val data = painter.data
        val big = font("mnuchr18.lib", 0)
        val narrow = font("mnuchr14.lib", 2)
        val small = font("mnuchr8.lib", 1)
        fun check(what: String, texts: List<ByteArray>, font: Letters, most: Int) =
            assertNone(what, texts.filter { font.width(it) > most || signs(it).isNotEmpty() }.map { "${it.decodeToString()} ${font.width(it)}" })
        check("texts", data.texts.drop(5), big, 306)
        check("questions", data.texts.slice(1..3), narrow, 300)
        check("nobody", data.texts.take(1), font("mnuchr14.lib", 3), 120)
        check("items", data.items.flatMap { it.choices }, big, 248)
        check("codes", levels(Original.files.read("codes.dat")).map { painter.codeText(it.code) }, big, 248)
        check("titles", data.pages.map { it.title }, big, 172)
        check("help", data.items.flatMap { it.help }, small, 192)
        check("new units", (words.months + words.title).map { "$it - 1918".encodeToByteArray() }, narrow, 300)
    }

    @Test
    fun theCodeOfALevelStandsBehindItsWord() {
        assertEquals("[LEVEL PULSE]", painter.codeText("PULSE").decodeToString())
        val player = MenuPlayer(files = english)
        player.press(DOWN)
        player.press(SPACE)
        player.type("TRACK")
        player.press(ENTER, '\r')
        assertEquals(48, player.menu.level)
        assertContentEquals(picture { painter.page(it, 1, 1, player.choicesForTwo(), "TRACK") }, player.machine.page.pixels)
    }

    private fun MenuPlayer.choicesForTwo() = painter.data.firstChoices.toMutableList().also { it[7] = 0; it[8] = 0 }

    @Test
    fun theMenuChangesWhereItStands() {
        val speech = Speech()
        val player = MenuPlayer(files = Original.files.speaking(speech))
        player.press(DOWN)
        player.press(DOWN)
        player.press(SPACE)
        player.point(100, 90)
        val line = player.painter.lineAt(2, 100, 90)!!
        player.showsPage(2, line)
        player.hasPointerAt(100, 90)
        val before = player.machine.shown.pixels.copyOf()
        val choices = german.data.firstChoices.toMutableList().also { it[8] = 1 }
        speech.language = Language.ENGLISH
        player.wait(10)
        assertContentEquals(picture { painter.page(it, 2, line, choices, "PULSE") }, player.machine.page.pixels)
        player.hasPointerAt(100, 90)
        player.point(310, 5)
        speech.language = Language.GERMAN
        player.wait(10)
        assertContentEquals(picture { german.page(it, 2, line, choices, "PULSE") }, player.machine.page.pixels)
        player.painter.middle(2, line).let { player.hasPointerAt(it.x, it.y) }
        player.point(100, 90)
        assertContentEquals(before, player.machine.shown.pixels)
    }

    /** "Debug" stops the game before the menu has seen where the mouse went. */
    @Test
    fun aPointerThatHasJustLeftComesBack() {
        val speech = Speech()
        val player = MenuPlayer(files = Original.files.speaking(speech))
        player.machine.step(listOf(Input.Pointer(319, 7)))
        speech.language = Language.ENGLISH
        player.wait(10)
        player.painter.middle(1, 0).let { player.hasPointerAt(it.x, it.y) }
        assertContentEquals(picture { painter.page(it, 1, 0, german.data.firstChoices.toMutableList().also { it[8] = 1 }, "PULSE") }, player.machine.page.pixels)
    }

    @Test
    fun aCodeIsTypedToItsEnd() {
        val speech = Speech()
        val player = MenuPlayer(files = Original.files.speaking(speech))
        player.press(DOWN)
        player.press(SPACE)
        player.type("TR")
        speech.language = Language.ENGLISH
        player.type("ACK")
        player.press(ENTER, '\r')
        assertEquals(48, player.menu.level)
    }

    @Test
    fun itemsAnswerWhereTheyAreDrawn() {
        val big = font("mnuchr18.lib", 0)
        for ((number, page) in painter.data.pages.withIndex()) for ((line, item) in page.items.withIndex()) {
            val it = painter.data.items[item]
            if (it.isHidden) continue
            val at = painter.textAt(number, line)
            assertEquals(line, painter.lineAt(number, at.x, at.y + 4))
            assertEquals(line, painter.lineAt(number, at.x + it.choices.maxOf(big::width) - 1, at.y + 4), "page $number, line $line")
        }
        assertEquals(MenuItem.Kind.CODE, painter.data.items[painter.data.pages[1].items[1]].kind)
    }

    @Test
    fun anEmptyPlaceInTheListSaysSo() {
        val list = bestList(null)
        assertFalse(picture { german.best(it, 0, list) }.contentEquals(picture { painter.best(it, 0, list) }))
        val typed = list.mapIndexed { n, best -> if (n == 0) Best(5, "LEERE\u0000".encodeToByteArray()) else best }
        assertEquals("EMPTY", painter.data.texts[0].decodeToString())
        assertTrue(typed.toBytes().decodeToString().contains("LEER \u0000"))
        assertContentEquals(list.toBytes(), bestList(list.toBytes()).toBytes())
    }

    private val units by lazy { (0 until 24).flatMap { newUnitPages(Original.files, it) + newUnitPages(Original.files, it + 24) }.filterIsInstance<NewUnitPage.Unit>() }

    @Test
    fun everyNewUnitHasItsStory() {
        assertEquals(units.map { it.type }.toSet(), words.stories.keys)
        for ((type, lines) in words.stories) {
            assertTrue(lines.size in 1..7, "$type")
            assertNone("$type", lines.filter { room.width(it.encodeToByteArray()) > 285 || room.missing(it.encodeToByteArray()).isNotEmpty() })
        }
    }

    @Test
    fun labelsEndBeforeTheirNumbers() = with(words.labels) {
        val limits = listOf(weapons to 54, range to 56, air to 30, sea to 30, ground to 30, armour to 57, speed to 65, weight to 52, group to 72)
        assertNone("labels", limits.filter { (text, most) -> room.width(text.encodeToByteArray()) > most || room.missing(text.encodeToByteArray()).isNotEmpty() })
    }

    @Test
    fun monthsAreThoseOfTheOriginal() {
        fun date(level: Int) = (newUnitPages(english, level).first() as NewUnitPage.Side).let(NewUnitPainter(english, painter)::date)
        assertEquals("MARCH - 1915", date(3))
        assertEquals("NEW UNITS - 1916", date(14))
        assertEquals(13, words.months.size)
    }

    @Test
    fun aPageOfNewUnitsIsInOneLanguage() {
        val speech = Speech()
        val files = Original.files.speaking(speech)
        val switched = NewUnitPainter(files, MenuPainter(files))
        val page = newUnitPages(files, 14).filterIsInstance<NewUnitPage.Unit>().first()
        speech.language = Language.ENGLISH
        assertContentEquals(picture { NewUnitPainter(english, painter).draw(it, page) }, picture { switched.draw(it, page) })
        assertTrue(GERMAN_TITLE != words.title && SAME !in words.months)
    }
}

private const val ENTER = 0x1C
