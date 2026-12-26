package dev.pelotasplus.historyline.desktop

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.use
import dev.pelotasplus.historyline.audio.SoundOrder
import dev.pelotasplus.historyline.flow.Machine
import dev.pelotasplus.historyline.flow.game
import dev.pelotasplus.historyline.flow.MemoryStorage
import dev.pelotasplus.historyline.flow.Storage
import dev.pelotasplus.historyline.ui.App
import dev.pelotasplus.historyline.ui.GameSource
import dev.pelotasplus.historyline.ui.Keyboard
import dev.pelotasplus.historyline.ui.Saves
import dev.pelotasplus.historyline.ui.Speaker
import dev.pelotasplus.historyline.ui.Start
import org.jetbrains.skia.Bitmap
import org.junit.Assume.assumeTrue
import java.io.File
import java.nio.file.Files
import java.util.zip.GZIPInputStream
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The whole app without a window. */
@OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)
class AppTest {
    private val folder = File(System.getProperty("historyline.game.dir"))
    private val captures = File(System.getProperty("historyline.captures.dir"))
    private val window = object : WindowInfo {
        override var isWindowFocused by mutableStateOf(true)
    }
    private var page by mutableStateOf<Keyboard?>(null)
    private var isShown by mutableStateOf(true)
    private var time = 0L
    private var hasLeft = 0

    private val speakers = mutableListOf<Remembering>()

    private class Remembering : Speaker {
        val given = mutableListOf<SoundOrder>()
        var frames = 0
        var isClosed = false
        override var isOn = false
        override fun give(orders: List<SoundOrder>) { given += orders }
        override fun onFrame() { frames++ }
        override fun close() { isClosed = true }
    }

    private class Kept(override var names: List<String>) : Saves {
        override fun takeIn(onDone: (List<String>) -> Unit) = Unit
        override fun saveToDisk(name: String) = Unit
    }

    private fun start(waits: Boolean = false, kept: Kept? = null, storage: Storage = MemoryStorage()): Start {
        val source = DesktopSource(folder.path, folder, File("unused"), storage, { null }) { work, done -> done(work()) }
        val waiting = object : GameSource by source {
            override val waitsForPlayer = waits
            override val saves = kept
        }
        return Start(waiting, { hasLeft++ }) { Remembering().also { speakers += it } }
    }

    private fun app(width: Int = 960, start: Start = start(), test: ImageComposeScene.(Start) -> Unit) {
        assumeTrue("no $folder", folder.isDirectory && captures.isDirectory)
        ImageComposeScene(width, 720) { CompositionLocalProvider(LocalWindowInfo provides window) { if (isShown) page?.let { App(start, it) } ?: App(start) } }.use { it.test(start) }
    }

    private val Start.machine: Machine get() = assertIs<Start.Page.Playing>(page).machine

    private fun ImageComposeScene.frame(nanos: Long = 1_000_000_000L / 60) {
        time += nanos
        render(time)
    }

    private fun ImageComposeScene.wait(seconds: Double) = repeat((seconds * 60).toInt()) { frame() }

    private fun ImageComposeScene.key(key: Key, isDown: Boolean, letter: Char? = null) =
        sendKeyEvent(KeyEvent(key, if (isDown) KeyEventType.KeyDown else KeyEventType.KeyUp, letter?.code ?: 0))

    private fun ImageComposeScene.press(key: Key, letter: Char? = null) {
        key(key, true, letter)
        wait(0.2)
        key(key, false)
        wait(0.3)
    }

    private fun ImageComposeScene.mouse(type: PointerEventType, x: Int, y: Int, button: PointerButton? = null) = sendPointerEvent(
        type,
        Offset(x * 3f + 1, y * 3.6f + 1),
        timeMillis = time / 1_000_000,
        buttons = PointerButtons(
            isPrimaryPressed = type == PointerEventType.Press && button == PointerButton.Primary,
            isSecondaryPressed = type == PointerEventType.Press && button == PointerButton.Secondary,
        ),
        button = button,
    )

    private fun ImageComposeScene.click(x: Int, y: Int, button: PointerButton = PointerButton.Primary) {
        for (type in listOf(PointerEventType.Press, PointerEventType.Release)) {
            mouse(type, x, y, button)
            wait(0.2)
        }
    }

    private fun ImageComposeScene.skipTheIntro() {
        wait(2.0)
        press(Key.Escape)
    }

    private fun ImageComposeScene.toTheMenu() {
        skipTheIntro()
        wait(2.0)
        press(Key.Spacebar)
        wait(2.0)
        press(Key.Spacebar)
        wait(2.0)
    }

    private fun captured(name: String): ByteArray {
        val file = File(captures, name)
        return if (file.extension == "gz") GZIPInputStream(file.inputStream()).use { it.readBytes() } else file.readBytes()
    }

    /** Every pixel is found in the middle of its place on the screen. */
    private fun ImageComposeScene.assertShows(name: String, machine: Machine, left: Int = 0) {
        assertContentEquals(captured(name), machine.shown.pixels, name)
        val screen = Bitmap.makeFromImage(render(time))
        val expected = List(64000) { machine.colours[machine.shown.pixels[it].toInt() and 0xFF] }
        assertEquals(expected, List(64000) { screen.getColor(left + it % 320 * 3 + 1, (it / 320 * 3.6 + 1.8).toInt()) })
    }

    @Test
    fun fromTheLogoIntoTheMenu() = app {
        skipTheIntro()
        wait(2.0)
        assertShows("boot/logo.idx", it.machine)
        press(Key.Spacebar)
        wait(2.0)
        press(Key.Spacebar)
        wait(2.0)
        assertShows("menu/page-1.idx.gz", it.machine)
        press(Key.DirectionDown)
        assertShows("menu/page-1-line-1.idx.gz", it.machine)
        mouse(PointerEventType.Move, 40, 97)
        wait(0.2)
        click(40, 97)
        assertShows("menu/page-2.idx.gz", it.machine)
        click(40, 97, PointerButton.Secondary)
        assertShows("menu/page-1.idx.gz", it.machine)
    }

    /** The system does not say that the key goes up in another window. */
    @Test
    fun aKeyHeldWhenTheFocusGoesIsLetGo() = app {
        toTheMenu()
        key(Key.DirectionDown, true)
        wait(0.2)
        assertShows("menu/page-1-line-1.idx.gz", it.machine)
        window.isWindowFocused = false
        wait(1.0)
        window.isWindowFocused = true
        wait(1.0)
        assertShows("menu/page-1-line-1.idx.gz", it.machine)
        key(Key.DirectionDown, true)
        wait(0.2)
        assertShows("menu/page-1-line-2.idx.gz", it.machine)
    }

    /** A page in the background draws no frames. */
    @Test
    fun aKeyHeldWhenTheFocusGoesIsLetGoWithoutAFrame() = app {
        page = Keyboard(isHere = true)
        toTheMenu()
        key(Key.DirectionDown, true)
        wait(0.2)
        page = page!!.lost().gained()
        wait(1.0)
        key(Key.DirectionDown, true)
        wait(0.2)
        assertShows("menu/page-1-line-2.idx.gz", it.machine)
    }

    /** The click that activates the window does nothing, the next one acts where the mouse is. */
    @Test
    fun aClickAfterTheFocusCameBack() = app {
        toTheMenu()
        mouse(PointerEventType.Move, 40, 97)
        wait(0.2)
        press(Key.DirectionUp)
        window.isWindowFocused = false
        wait(0.2)
        click(40, 97)
        window.isWindowFocused = true
        wait(0.2)
        assertShows("menu/page-1-line-1.idx.gz", it.machine)
        click(40, 97)
        assertShows("menu/page-2.idx.gz", it.machine)
    }

    @Test
    fun aHeldKeyIsOnePressForTheApp() = app {
        toTheMenu()
        repeat(20) {
            key(Key.DirectionDown, true)
            frame()
        }
        key(Key.DirectionDown, false)
        wait(0.2)
        assertShows("menu/page-1-line-1.idx.gz", it.machine)
    }

    /** The film shows another picture at each step. */
    @Test
    fun aStallIsNotCaughtUpWith() = app {
        val film = game(readGame(folder)).let { machine -> List(60) { machine.step(emptyList()); machine.shown.pixels.contentHashCode() } }
        fun step() = film.indexOf(it.machine.shown.pixels.contentHashCode())
        wait(1.0)
        key(Key.Escape, true)
        wait(0.1)
        key(Key.Escape, false)
        while (step() < 10) frame()
        val before = step()
        assertTrue(before in 10..20, "$before")
        frame(10_000_000_000)
        assertEquals(before + 8, step())
        window.isWindowFocused = false
        wait(1.0)
        val still = step()
        window.isWindowFocused = true
        wait(0.1)
        assertTrue(step() - still in 1..8, "$still ${step()}")
    }

    private fun ImageComposeScene.toDos() {
        toTheMenu()
        press(Key.Escape)
        press(Key.Spacebar)
        wait(2.0)
    }

    @Test
    fun toDosLeavesTheApp() = app {
        toDos()
        assertEquals(1, hasLeft)
    }

    @Test
    fun toDosLeadsBackToTheStartPage() = app(start = start(waits = true)) {
        frame()
        assertIs<Start.Page.Ready>(it.page)
        it.play()
        val first = it.machine
        toDos()
        assertIs<Start.Page.Ready>(it.page)
        it.play()
        assertNotSame(first, it.machine)
        skipTheIntro()
        wait(2.0)
        assertShows("boot/logo.idx", it.machine)
        assertEquals(0, hasLeft)
    }

    /** The seconds of the music that the intro waits for do not pass meanwhile. */
    @Test
    fun theFocusGoesInTheIntro() {
        fun framesOfTheMusic(losses: Int): Pair<Int, List<Int>> {
            var frames = 0
            val pages = mutableListOf<Int>()
            app {
                val speaker = speakers.last()
                while (speaker.given.none { it is SoundOrder.PlayMusic }) frame()
                while (pages.size < 63) {
                    if (frames++ % 150 == 100 && frames / 150 < losses) {
                        window.isWindowFocused = false
                        wait(2.0)
                        window.isWindowFocused = true
                    }
                    frame()
                    val page = it.machine.shown.pixels.contentHashCode()
                    if (page != pages.lastOrNull()) pages += page
                }
                assertEquals(1, speaker.given.count { order -> order is SoundOrder.PlayMusic })
            }
            return frames to pages
        }
        val (frames, pages) = framesOfTheMusic(0)
        val (more, same) = framesOfTheMusic(3)
        assertEquals(pages, same)
        assertTrue(more - frames in 0..6, "$frames $more")
    }

    @Test
    fun aSecondGameBeginsWithTheIntro() = app(start = start(waits = true)) {
        frame()
        it.play()
        toDos()
        it.play()
        wait(20.0)
        val (first, second) = speakers
        assertTrue(first.isClosed && !second.isClosed)
        assertIs<SoundOrder.Play>(second.given.first())
        assertEquals(1, second.given.count { order -> order is SoundOrder.PlayMusic })
    }

    @Test
    fun soundStopsWithoutFocusAndGoesOn() = app {
        toTheMenu()
        val speaker = speakers.single()
        assertIs<SoundOrder.PlayMusic>(speaker.given.last())
        press(Key.DirectionDown)
        assertEquals(SoundOrder.Start, speaker.given.last())
        repeat(3) {
            window.isWindowFocused = false
            wait(0.2)
            assertFalse(speaker.isOn)
            val frames = speaker.frames
            wait(0.5)
            assertEquals(frames, speaker.frames)
            window.isWindowFocused = true
            wait(0.2)
            assertTrue(speaker.isOn && speaker.frames > frames)
        }
        assertEquals(1, speaker.given.count { it is SoundOrder.PlayMusic })
    }

    @Test
    fun soundStopsWithoutTheScreen() = app {
        toTheMenu()
        isShown = false
        wait(0.1)
        assertFalse(speakers.single().isOn)
        assertFalse(speakers.single().isClosed)
        isShown = true
        wait(0.1)
        assertTrue(speakers.single().isOn)
    }

    @Test
    fun leavingClosesItAndASecondGameGetsANewOne() = app(start = start(waits = true)) {
        frame()
        it.play()
        toDos()
        assertTrue(speakers.single().isClosed)
        it.play()
        wait(0.2)
        assertEquals(listOf(false, true), speakers.map { speaker -> speaker.isOn && !speaker.isClosed })
        it.close()
        assertTrue(speakers.last().isClosed)
    }

    @Test
    fun whatTheGameSavedIsOnTheStartPage() {
        val kept = Kept(emptyList())
        app(start = start(waits = true, kept)) {
            frame()
            assertEquals(emptyList(), it.kept)
            it.play()
            kept.names = listOf("05.DAT")
            toDos()
            assertEquals(listOf("05.DAT"), it.kept)
        }
    }

    @Test
    fun aBattleIsLoadedAndSavedInTheOwnFolder() {
        val own = File(Files.createTempDirectory("historyline").toFile(), "new")
        val save = File(captures, "battle/save-00.dat")
        app(start = start(storage = DesktopStorage(own))) {
            own.mkdir()
            save.copyTo(File(own, "05.dat"))
            toTheMenu()
            for (key in listOf(Key.DirectionUp, Key.DirectionUp, Key.Spacebar, Key.DirectionDown, Key.Spacebar)) press(key)
            press(Key.Five, '5')
            wait(3.0)
            press(Key.D)
            press(Key.Six, '6')
            wait(0.5)
            assertEquals(setOf("05.dat", "06.DAT"), own.list()!!.toSet())
            assertEquals(save.length(), File(own, "06.DAT").length())
        }
        own.parentFile.deleteRecursively()
    }

    @Test
    fun theDesktopShowsNoSavedGames() = assertNull(DesktopSource(null, folder, File("unused"), MemoryStorage(), { null }).saves)

    @Test
    fun aWideWindowHasBlackBorders() = app(1160) {
        skipTheIntro()
        wait(2.0)
        assertShows("boot/logo.idx", it.machine, left = 100)
        val screen = Bitmap.makeFromImage(render(time))
        for (x in listOf(0, 99, 1060, 1159)) assertEquals(0xFF shl 24, screen.getColor(x, 300))
    }
}
