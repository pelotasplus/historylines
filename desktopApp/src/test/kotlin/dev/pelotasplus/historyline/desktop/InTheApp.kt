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
import dev.pelotasplus.historyline.flow.MemoryStorage
import dev.pelotasplus.historyline.flow.Storage
import dev.pelotasplus.historyline.flow.game
import dev.pelotasplus.historyline.ui.App
import dev.pelotasplus.historyline.ui.GameSource
import dev.pelotasplus.historyline.ui.Keyboard
import dev.pelotasplus.historyline.ui.Saves
import dev.pelotasplus.historyline.ui.Speaker
import dev.pelotasplus.historyline.ui.Start
import java.io.File
import java.util.zip.GZIPInputStream
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertIs
import org.jetbrains.skia.Bitmap
import org.junit.Assume.assumeTrue

/** The whole app without a window, 960 by 720. */
@OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)
abstract class InTheApp {
    internal val folder = File(System.getProperty("historyline.game.dir"))
    internal val captures = File(System.getProperty("historyline.captures.dir"))
    internal val window = Window()

    internal class Window : WindowInfo {
        override var isWindowFocused by mutableStateOf(true)
    }
    internal var page by mutableStateOf<Keyboard?>(null)
    internal var isShown by mutableStateOf(true)
    internal var time = 0L
    internal var hasLeft = 0

    internal val speakers = mutableListOf<Remembering>()

    internal class Remembering : Speaker {
        val given = mutableListOf<SoundOrder>()
        var frames = 0
        var isClosed = false
        override var isOn = false
        override fun give(orders: List<SoundOrder>) { given += orders }
        override fun onFrame() { frames++ }
        override fun close() { isClosed = true }
    }

    internal class Kept(override var names: List<String>) : Saves {
        override fun takeIn(onDone: (List<String>) -> Unit) = Unit
        override fun saveToDisk(name: String) = Unit
    }

    internal fun start(waits: Boolean = false, kept: Kept? = null, storage: Storage = MemoryStorage(), language: File = File.createTempFile("language", null).apply { deleteOnExit() }): Start {
        val source = DesktopSource(folder.path, folder, File("unused"), language, storage, { null }) { work, done -> done(work()) }
        val waiting = object : GameSource by source {
            override val waitsForPlayer = waits
            override val saves = kept
        }
        return Start(waiting, { hasLeft++ }) { Remembering().also { speakers += it } }
    }

    internal fun app(width: Int = 960, start: Start = start(), test: ImageComposeScene.(Start) -> Unit) {
        assumeTrue("no $folder", folder.isDirectory && captures.isDirectory)
        ImageComposeScene(width, 720) { CompositionLocalProvider(LocalWindowInfo provides window) { if (isShown) page?.let { App(start, it) } ?: App(start) } }.use { it.test(start) }
    }

    internal val Start.machine: Machine get() = assertIs<Start.Page.Playing>(page).machine

    internal fun ImageComposeScene.frame(nanos: Long = 1_000_000_000L / 60) {
        time += nanos
        render(time)
    }

    internal fun ImageComposeScene.wait(seconds: Double) = repeat((seconds * 60).toInt()) { frame() }

    internal fun ImageComposeScene.key(key: Key, isDown: Boolean, letter: Char? = null) =
        sendKeyEvent(KeyEvent(key, if (isDown) KeyEventType.KeyDown else KeyEventType.KeyUp, letter?.code ?: 0))

    internal fun ImageComposeScene.press(key: Key, letter: Char? = null) {
        key(key, true, letter)
        wait(0.2)
        key(key, false)
        wait(0.3)
    }

    internal fun ImageComposeScene.mouse(type: PointerEventType, x: Int, y: Int, button: PointerButton? = null) = sendPointerEvent(
        type,
        Offset(x * 3f + 1, y * 3.6f + 1),
        timeMillis = time / 1_000_000,
        buttons = PointerButtons(
            isPrimaryPressed = type == PointerEventType.Press && button == PointerButton.Primary,
            isSecondaryPressed = type == PointerEventType.Press && button == PointerButton.Secondary,
        ),
        button = button,
    )

    internal fun ImageComposeScene.click(x: Int, y: Int, button: PointerButton = PointerButton.Primary) {
        for (type in listOf(PointerEventType.Press, PointerEventType.Release)) {
            mouse(type, x, y, button)
            wait(0.2)
        }
    }

    internal fun ImageComposeScene.skipTheIntro() {
        wait(2.0)
        press(Key.Escape)
    }

    internal fun ImageComposeScene.toTheMenu() {
        skipTheIntro()
        wait(2.0)
        press(Key.Spacebar)
        wait(2.0)
        press(Key.Spacebar)
        wait(2.0)
    }

    internal fun captured(name: String): ByteArray {
        val file = File(captures, name)
        return if (file.extension == "gz") GZIPInputStream(file.inputStream()).use { it.readBytes() } else file.readBytes()
    }

    /** Every pixel is found in the middle of its place on the screen, but for those under the Debug button. */
    internal fun ImageComposeScene.assertShows(name: String, machine: Machine, left: Int = 0) {
        assertContentEquals(captured(name), machine.shown.pixels, name)
        val screen = Bitmap.makeFromImage(render(time))
        val expected = List(64000) { machine.colours[machine.shown.pixels[it].toInt() and 0xFF] }
        fun isUnderTheButton(x: Int, y: Int) = x >= screen.width - BUTTON_LEFT && y < BUTTON_BOTTOM
        val wrong = (0 until 64000).count {
            val (x, y) = left + it % 320 * 3 + 1 to (it / 320 * 3.6 + 1.8).toInt()
            screen.getColor(x, y) != expected[it] && !isUnderTheButton(x, y)
        }
        assertEquals(0, wrong, name)
    }

    internal companion object {
        /** From the right and the upper edge, with the space around it. */
        const val BUTTON_LEFT = 72
        const val BUTTON_BOTTOM = 36
    }
}
