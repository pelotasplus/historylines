package dev.pelotasplus.historyline.ui

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntSize
import dev.pelotasplus.historyline.flow.Input

/** The game draws a pointer of its own. */
internal expect val hiddenPointer: PointerIcon

/** What the player did since the last step. */
private class Inputs {
    private val waiting = mutableListOf<Input>()
    private val held = mutableSetOf<Int>()
    private var isListening = false
    private var at: Pair<Int, Int>? = null
    private var isLeftDown = false
    private var isRightDown = false

    /** Nothing was heard of the mouse since the game got the keyboard. */
    private var isBack = false

    /** Where the mouse was then, perhaps at "Close": no movement until it leaves. */
    private var resting: Pair<Int, Int>? = null

    fun key(event: KeyEvent) {
        when (val input = inputOf(event)) {
            // A held key comes again and again; the game repeats it itself.
            is Input.KeyDown -> if (held.add(input.scan)) add(input)
            is Input.KeyUp -> if (held.remove(input.scan)) add(input)
            // On a Mac keys that go up while Command is held are not reported.
            else -> if (event.isMetaPressed || event.key == Key.MetaLeft || event.key == Key.MetaRight) letGo()
        }
    }

    fun pointer(event: PointerEvent, size: IntSize) {
        val change = event.changes.first()
        val pixel = CanvasMapping.pixelAt(change.position.x, change.position.y, size.width.toFloat(), size.height.toFloat())
        if (isBack) resting = pixel
        isBack = false
        // The game moves its pointer, too, and a click without a movement is where the game's is.
        if (pixel != resting || event.type == PointerEventType.Press) {
            resting = null
            if (pixel != at) add(Input.Pointer(pixel.first, pixel.second))
            at = pixel
        }
        val isLeft = if (change.type == PointerType.Mouse) event.buttons.isPrimaryPressed else change.pressed
        if (isLeft != isLeftDown) add(Input.Button(isRight = false, isLeft))
        isLeftDown = isLeft
        val isRight = event.buttons.isSecondaryPressed
        if (isRight != isRightDown) add(Input.Button(isRight = true, isRight))
        isRightDown = isRight
    }

    private fun add(input: Input) {
        if (isListening) waiting += input
    }

    fun listen(isListening: Boolean) {
        this.isListening = isListening
        isBack = isListening
        letGo()
    }

    private fun letGo() {
        waiting.clear()
        held.clear()
        at = null
        waiting += Input.LetGo
    }

    fun take(): List<Input> = waiting.toList().also { waiting.clear() }
}

/** Whether the game has the keyboard. [times] it has got it tells of a loss between two frames, as in a hidden page. */
data class Keyboard(val isHere: Boolean, val times: Int = 0) {
    fun gained() = Keyboard(isHere = true, times + 1)
    fun lost() = copy(isHere = false)
}

/** Runs the [game] as long as it has the keyboard. */
@Composable
internal fun GameScreen(game: Start.Page.Playing, keyboard: Keyboard, onOver: () -> Unit) {
    val machine = game.machine
    val inputs = remember(machine) { Inputs() }
    val focus = remember { FocusRequester() }
    var steps by remember { mutableIntStateOf(0) }
    val hasKeyboard by rememberUpdatedState(keyboard.isHere)
    LaunchedEffect(keyboard.isHere) { if (keyboard.isHere) focus.requestFocus() }
    DisposableEffect(game) { onDispose { game.speaker.isOn = false } }
    LaunchedEffect(machine, keyboard) {
        inputs.listen(keyboard.isHere)
        game.speaker.isOn = keyboard.isHere
        if (!keyboard.isHere) return@LaunchedEffect
        val clock = RetraceClock()
        while (!machine.isOver) {
            withFrameNanos { nanos ->
                repeat(clock.advance(nanos)) {
                    game.step(inputs.take())
                    steps++
                }
                game.speaker.onFrame()
            }
        }
        onOver()
    }
    GameCanvas(
        machine,
        { steps },
        Modifier.fillMaxSize()
            .pointerHoverIcon(if (keyboard.isHere) hiddenPointer else PointerIcon.Default)
            .pointerInput(machine) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.type == PointerEventType.Press && hasKeyboard) focus.requestFocus()
                        inputs.pointer(event, size)
                    }
                }
            }
            .onKeyEvent {
                if (!hasKeyboard) return@onKeyEvent false
                inputs.key(it)
                it.isKeptFromBrowser()
            }
            .focusRequester(focus).focusable(enabled = keyboard.isHere),
    )
}
