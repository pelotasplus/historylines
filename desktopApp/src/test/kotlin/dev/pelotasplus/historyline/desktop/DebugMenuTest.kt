package dev.pelotasplus.historyline.desktop

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEventType
import dev.pelotasplus.historyline.data.Language
import dev.pelotasplus.historyline.flow.MemoryStorage
import dev.pelotasplus.historyline.ui.Start
import org.jetbrains.skia.Bitmap
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)
class DebugMenuTest : InTheApp() {
    private fun ImageComposeScene.press(at: Offset, button: PointerButton = PointerButton.Primary) {
        for (type in listOf(PointerEventType.Move, PointerEventType.Press, PointerEventType.Release)) {
            val isDown = type == PointerEventType.Press
            sendPointerEvent(
                type, at, timeMillis = time / 1_000_000,
                buttons = PointerButtons(isDown && button == PointerButton.Primary, isDown && button == PointerButton.Secondary), button = button.takeIf { type != PointerEventType.Move },
            )
            wait(0.1)
        }
        wait(0.4)
    }

    private fun Start.picture() = machine.shown.pixels.contentHashCode()

    private fun ImageComposeScene.open() = press(BUTTON)
    private fun ImageComposeScene.switch() = press(LANGUAGE)
    private fun ImageComposeScene.shut() = press(CLOSE)

    /** The game's pointer follows the mouse to where "Close" was; keys bring it back to the first line. */
    private fun ImageComposeScene.toTheFirstLine() {
        press(Key.DirectionDown)
        press(Key.DirectionUp)
    }

    private fun ImageComposeScene.speak(start: Start, language: Language) {
        open()
        assertTrue(start.isMenuOpen)
        switch()
        assertEquals(language, start.language)
        shut()
        assertFalse(start.isMenuOpen)
    }

    private fun ImageComposeScene.colour(at: Offset) = Bitmap.makeFromImage(render(time)).getColor(at.x.toInt(), at.y.toInt())

    @Test
    fun theButtonOpensAndClosesThePanelOnTheStartPage() {
        val own = Files.createTempDirectory("historyline").toFile()
        val missing = DesktopSource(null, File(folder, "nowhere"), File(own, "settings"), File(own, "language.txt"), File(own, "mouse.txt"), MemoryStorage(), { null }) {
            work, done -> done(work())
        }
        app(start = Start(missing, makeSpeaker = { Remembering().also { speakers += it } })) {
            wait(0.2)
            assertIs<Start.Page.Ask>(it.page)
            speak(it, Language.ENGLISH)
            speak(it, Language.GERMAN)
        }
        own.deleteRecursively()
    }

    @Test
    fun theLanguageButtonSwitches() = app {
        toTheMenu()
        val german = it.machine.shown.pixels.copyOf()
        speak(it, Language.ENGLISH)
        wait(0.2)
        val english = it.machine.shown.pixels.copyOf()
        assertFalse(german.contentEquals(english))
        speak(it, Language.GERMAN)
        toTheFirstLine()
        assertShows("menu/page-1.idx.gz", it.machine)
    }

    @Test
    fun theLanguageIsThereInTheNextProgram() {
        val file = File(Files.createTempDirectory("historyline").toFile(), "own/language.txt")
        lateinit var english: ByteArray
        app(start = start(language = file)) {
            toTheMenu()
            speak(it, Language.ENGLISH)
            toTheFirstLine()
            english = it.machine.shown.pixels.copyOf()
        }
        app(start = start(language = file)) {
            assertEquals(Language.ENGLISH, it.language)
            toTheMenu()
            assertContentEquals(english, it.machine.shown.pixels)
        }
        file.parentFile.parentFile.deleteRecursively()
    }

    @Test
    fun theGameStandsStillUnderThePanel() = app {
        wait(6.0)
        val speaker = speakers.single()
        assertTrue(speaker.isOn)
        open()
        val before = it.picture()
        val frames = speaker.frames
        assertFalse(speaker.isOn)
        press(Key.Escape)
        press(Offset(300f, 300f))
        wait(5.0)
        assertEquals(before to frames, it.picture() to speaker.frames)
        shut()
        assertTrue(speaker.isOn)
        wait(5.0)
        assertNotEquals(before, it.picture())
    }

    @Test
    fun keysGoToTheGameAgain() = app {
        toTheMenu()
        open()
        press(Key.DirectionDown)
        press(Key.DirectionDown)
        shut()
        press(Key.DirectionDown)
        assertShows("menu/page-1-line-1.idx.gz", it.machine)
    }

    /** "Close" has the focus; a click beside the panel does not take it. */
    @Test
    fun enterClosesThePanel() = app {
        toTheMenu()
        open()
        press(Offset(300f, 300f))
        press(Key.Enter, '\r')
        assertFalse(it.isMenuOpen)
        press(Key.DirectionDown)
        assertShows("menu/page-1-line-1.idx.gz", it.machine)
    }

    /** Tab is a key of the game. */
    @Test
    fun tabDoesNotLeaveTheGame() = app {
        toTheMenu()
        press(Key.Tab)
        press(Key.DirectionDown)
        assertShows("menu/page-1-line-1.idx.gz", it.machine)
        press(Key.Tab)
        press(Key.Spacebar)
        assertFalse(it.isMenuOpen)
    }

    @Test
    fun tabStaysInThePanel() = app {
        toTheMenu()
        open()
        repeat(4) { press(Key.Tab) }
        press(Key.Enter, '\r')
        assertFalse(it.isMenuOpen)
    }

    /** The mouse was at "Close", where the menu has nothing and fire would lead to its exit. */
    @Test
    fun fireStartsTheGameAfterASwitch() = app {
        toTheMenu()
        speak(it, Language.ENGLISH)
        repeat(2) { _ ->
            sendPointerEvent(PointerEventType.Move, CLOSE, timeMillis = time / 1_000_000)
            wait(0.1)
        }
        press(Key.Spacebar)
        wait(0.5)
        val after = it.picture()
        press(Key.Escape)
        wait(0.5)
        toTheFirstLine()
        press(Key.Spacebar)
        wait(0.5)
        assertEquals(it.picture(), after)
    }

    @Test
    fun nothingStaysHeld() = app {
        toTheMenu()
        key(Key.DirectionDown, true)
        wait(0.2)
        assertShows("menu/page-1-line-1.idx.gz", it.machine)
        open()
        key(Key.DirectionDown, false)
        shut()
        press(Key.DirectionDown)
        assertShows("menu/page-1-line-2.idx.gz", it.machine)
        press(Key.DirectionUp)
        press(Key.DirectionUp)

        mouse(PointerEventType.Move, 40, 97)
        wait(0.1)
        val main = it.picture()
        click(40, 97, PointerButton.Secondary)
        wait(0.5)
        val exit = it.picture()
        assertNotEquals(main, exit)
        click(40, 97, PointerButton.Secondary)
        wait(0.5)
        mouse(PointerEventType.Press, 40, 97, PointerButton.Secondary)
        wait(0.3)
        it.isMenuOpen = true
        wait(0.2)
        mouse(PointerEventType.Release, 40, 97, PointerButton.Secondary)
        wait(0.2)
        it.isMenuOpen = false
        wait(0.2)
        assertEquals(exit, it.picture())
        click(40, 97, PointerButton.Secondary)
        wait(0.5)
        assertNotEquals(exit, it.picture())
    }

    @Test
    fun theGamesPointerIsNotUnderThePanel() = app {
        toTheMenu()
        open()
        val panel = colour(Offset(PANEL_LEFT, 12f))
        press(Offset(PANEL_LEFT, 12f))
        assertTrue(it.isMenuOpen)
        assertEquals(panel, colour(Offset(PANEL_LEFT, 12f)))
    }

    @Test
    fun theMouseButtonSwitches() {
        val file = File(Files.createTempDirectory("historyline").toFile(), "own/mouse.txt")
        app(start = start(mouse = file)) {
            toTheMenu()
            press(Key.Spacebar)
            press(Key.Spacebar)
            wait(8.0)
            fun ring(): Boolean {
                click(80, 90)
                wait(1.0)
                val before = it.picture()
                click(80, 90, PointerButton.Secondary)
                return it.picture() != before
            }
            assertFalse(it.isPointing)
            assertFalse(ring())
            open()
            press(MOUSE)
            assertTrue(it.isPointing)
            shut()
            assertTrue(ring())
        }
        app(start = start(mouse = file)) { assertTrue(it.isPointing) }
        file.parentFile.parentFile.deleteRecursively()
    }

    @Test
    fun theShortcutsAreShownAndHidden() = app {
        toTheMenu()
        open()
        val game = it.picture()
        val panel = colour(Offset(PANEL_LEFT, 12f))
        assertNotEquals(panel, colour(IN_THE_SHORTCUTS))
        press(SHORTCUTS)
        assertEquals(panel, colour(IN_THE_SHORTCUTS))
        assertEquals(game, it.picture())
        press(SHORTCUTS)
        assertNotEquals(panel, colour(IN_THE_SHORTCUTS))
        press(SHORTCUTS)
        shut()
        assertFalse(it.isMenuOpen)
        open()
        assertNotEquals(panel, colour(IN_THE_SHORTCUTS))
    }

    private fun ImageComposeScene.change(start: Start) = speak(start, Language.entries.first { it != start.language })

    @Test
    fun switchedInTheIntro() = app {
        val seen = List(12) { _ ->
            wait(8.0)
            change(it)
            assertFalse(it.machine.isOver)
            it.picture()
        }
        assertTrue(seen.distinct().size > 8, "$seen")
    }

    @Test
    fun switchedInABattle() = app {
        toTheMenu()
        press(Key.Spacebar)
        change(it)
        press(Key.Spacebar)
        wait(8.0)
        for (key in listOf(Key.F2, Key.DirectionLeft, Key.Spacebar, Key.F3, Key.DirectionDown)) {
            key(key, true)
            wait(0.1)
            change(it)
            key(key, false)
            wait(1.0)
            val before = it.picture()
            press(Key.DirectionRight)
            assertNotEquals(before, it.picture(), "$key")
            assertFalse(it.machine.isOver)
        }
    }

    private companion object {
        val BUTTON = Offset(920f, 22f)
        val CLOSE = Offset(862f, 36f)
        val LANGUAGE = Offset(862f, 80f)
        val MOUSE = Offset(862f, 124f)
        val SHORTCUTS = Offset(862f, 168f)
        val IN_THE_SHORTCUTS = Offset(558f, 204f)
        const val PANEL_LEFT = 776f
    }
}
