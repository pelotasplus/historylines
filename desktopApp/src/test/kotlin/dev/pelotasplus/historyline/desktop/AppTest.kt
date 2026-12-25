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
import dev.pelotasplus.historyline.flow.Machine
import dev.pelotasplus.historyline.flow.game
import dev.pelotasplus.historyline.ui.App
import dev.pelotasplus.historyline.ui.GameSource
import dev.pelotasplus.historyline.ui.Keyboard
import dev.pelotasplus.historyline.ui.Start
import org.jetbrains.skia.Bitmap
import org.junit.Assume.assumeTrue
import java.io.File
import java.util.zip.GZIPInputStream
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotSame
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
    private var time = 0L
    private var hasLeft = 0

    private fun start(waits: Boolean = false): Start {
        val source = DesktopSource(folder.path, folder, File("unused"), { null }) { work, done -> done(work()) }
        val waiting = object : GameSource by source {
            override val waitsForPlayer = waits
        }
        return Start(waiting) { hasLeft++ }
    }

    private fun app(width: Int = 960, start: Start = start(), test: ImageComposeScene.(Start) -> Unit) {
        assumeTrue("no $folder", folder.isDirectory && captures.isDirectory)
        ImageComposeScene(width, 720) { CompositionLocalProvider(LocalWindowInfo provides window) { page?.let { App(start, it) } ?: App(start) } }.use { it.test(start) }
    }

    private val Start.machine: Machine get() = assertIs<Start.Page.Playing>(page).machine

    private fun ImageComposeScene.frame(nanos: Long = 1_000_000_000L / 60) {
        time += nanos
        render(time)
    }

    private fun ImageComposeScene.wait(seconds: Double) = repeat((seconds * 60).toInt()) { frame() }

    private fun ImageComposeScene.key(key: Key, isDown: Boolean) =
        sendKeyEvent(KeyEvent(key, if (isDown) KeyEventType.KeyDown else KeyEventType.KeyUp))

    private fun ImageComposeScene.press(key: Key) {
        key(key, true)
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

    private fun ImageComposeScene.toTheMenu() {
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
        wait(0.25)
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
        wait(2.0)
        assertShows("boot/logo.idx", it.machine)
        assertEquals(0, hasLeft)
    }

    @Test
    fun aWideWindowHasBlackBorders() = app(1160) {
        wait(2.0)
        assertShows("boot/logo.idx", it.machine, left = 100)
        val screen = Bitmap.makeFromImage(render(time))
        for (x in listOf(0, 99, 1060, 1159)) assertEquals(0xFF shl 24, screen.getColor(x, 300))
    }
}
