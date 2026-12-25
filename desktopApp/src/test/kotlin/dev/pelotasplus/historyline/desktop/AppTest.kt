package dev.pelotasplus.historyline.desktop

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.use
import dev.pelotasplus.historyline.render.FirstPictures
import dev.pelotasplus.historyline.ui.App
import dev.pelotasplus.historyline.ui.Start
import org.jetbrains.skia.Bitmap
import org.junit.Assume.assumeTrue
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The whole app without a window. */
@OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)
class AppTest {
    private val folder = File(System.getProperty("historyline.game.dir"))
    private var time = 0L

    private fun ImageComposeScene.look(): Bitmap {
        repeat(5) {
            time += 100_000_000
            render(time)
        }
        return Bitmap.makeFromImage(render(time))
    }

    private fun ImageComposeScene.key(type: KeyEventType) = sendKeyEvent(KeyEvent(Key.Spacebar, type))

    private fun ImageComposeScene.click() {
        for (type in listOf(PointerEventType.Press, PointerEventType.Release)) sendPointerEvent(type, Offset(300f, 300f), timeMillis = time / 1_000_000)
    }

    private fun app(width: Int, height: Int, test: ImageComposeScene.() -> Unit) {
        assumeTrue("no $folder", folder.isDirectory)
        val start = Start(DesktopSource(folder.path, folder, File("unused"), { null }) { work, done -> done(work()) })
        ImageComposeScene(width, height) { App(start) }.use(test)
    }

    /** Every pixel of [shown] is found in the middle of its place on the screen. */
    private fun assertShows(shown: FirstPictures.Shown, screen: Bitmap, left: Int = 0) {
        val colours = shown.palette.argb()
        val expected = List(64000) { colours[shown.frame.pixels[it].toInt() and 0xFF] }
        assertEquals(expected, List(64000) { screen.getColor(left + it % 320 * 3 + 1, (it / 320 * 3.6 + 1.8).toInt()) })
    }

    private val pictures by lazy { FirstPictures(readGame(folder)) }

    @Test
    fun keysAndClicksChangeThePicture() = app(960, 720) {
        assertShows(pictures.title, look())
        key(KeyEventType.KeyDown)
        assertShows(pictures.battle, look())
        key(KeyEventType.KeyDown)
        assertShows(pictures.battle, look())
        key(KeyEventType.KeyUp)
        assertShows(pictures.battle, look())
        key(KeyEventType.KeyDown)
        assertShows(pictures.title, look())
        click()
        assertShows(pictures.battle, look())
    }

    @Test
    fun keysOfTheBrowserAreLeftToIt() = app(960, 720) {
        look()
        val left = listOf(
            KeyEvent(Key.R, KeyEventType.KeyDown, isCtrlPressed = true),
            KeyEvent(Key.L, KeyEventType.KeyDown, isMetaPressed = true),
            KeyEvent(Key.C, KeyEventType.KeyDown, isMetaPressed = true),
            KeyEvent(Key.CtrlLeft, KeyEventType.KeyDown, isCtrlPressed = true),
            KeyEvent(Key.MetaLeft, KeyEventType.KeyDown, isMetaPressed = true),
            KeyEvent(Key.F12, KeyEventType.KeyDown),
        )
        for (event in left) assertFalse(sendKeyEvent(event), "$event")
        // Compose takes it to move the focus.
        sendKeyEvent(KeyEvent(Key.Tab, KeyEventType.KeyDown))
        assertShows(pictures.title, look())
    }

    @Test
    fun keysOfTheGameAreTaken() = app(960, 720) {
        look()
        val taken = listOf(
            KeyEvent(Key.F1, KeyEventType.KeyDown),
            KeyEvent(Key.F9, KeyEventType.KeyDown),
            KeyEvent(Key.D, KeyEventType.KeyDown, isCtrlPressed = true),
            KeyEvent(Key.X, KeyEventType.KeyDown, isAltPressed = true),
            KeyEvent(Key.DirectionUp, KeyEventType.KeyDown),
        )
        for (event in taken) assertTrue(sendKeyEvent(event), "$event")
        assertShows(pictures.battle, look())
    }

    @Test
    fun aWideWindowHasBlackBorders() = app(1160, 720) {
        val screen = look()
        assertShows(pictures.title, screen, left = 100)
        for (x in listOf(0, 99, 1060, 1159)) assertEquals(0xFF shl 24, screen.getColor(x, 300))
    }
}
