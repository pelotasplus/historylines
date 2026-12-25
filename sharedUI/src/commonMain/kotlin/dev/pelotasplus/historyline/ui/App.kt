package dev.pelotasplus.historyline.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.pelotasplus.historyline.data.GameFiles
import dev.pelotasplus.historyline.data.ImportException
import dev.pelotasplus.historyline.render.FirstPictures

/** The caller keeps [start], so that a new App goes on where the old one was. */
@Composable
fun App(start: Start) {
    LaunchedEffect(start) { start.begin() }
    MaterialTheme(darkColorScheme()) {
        Box(Modifier.fillMaxSize().background(Color.Black), Alignment.Center) {
            when (val page = start.page) {
                Start.Page.Looking -> Message("Reading the game's files...")
                is Start.Page.Ask -> Ask(page.problem, start::choose)
                is Start.Page.Ready -> Ready(start::play, if (start.canForget) start::forget else null)
                is Start.Page.Playing -> Pictures(page.files, start::fail)
            }
        }
    }
}

@Composable
private fun Ask(problem: String?, onChoose: () -> Unit) = StartPage {
    Message("You need your own copy of Historyline 1914-1918 (Blue Byte, 1992), the German DOS release.")
    Button(onChoose) { Text("Choose the game's folder") }
    problem?.let { Message(it, MaterialTheme.colorScheme.error) }
}

@Composable
private fun Ready(onPlay: () -> Unit, onForget: (() -> Unit)?) = StartPage {
    Button(onPlay) { Text("Play") }
    onForget?.let { OutlinedButton(it) { Text("Forget the game's files") } }
}

@Composable
private fun StartPage(content: @Composable () -> Unit) =
    Column(Modifier.padding(24.dp), Arrangement.spacedBy(16.dp), Alignment.CenterHorizontally) { content() }

@Composable
private fun Message(text: String, color: Color = Color.White) = Text(text, color = color, textAlign = TextAlign.Center)

@Composable
private fun Pictures(files: GameFiles, onFail: (String) -> Unit) {
    val made = remember(files) {
        try {
            Result.success(FirstPictures(files))
        } catch (e: ImportException) {
            Result.failure(e)
        }
    }
    val pictures = made.getOrElse {
        LaunchedEffect(files) { onFail(it.message.orEmpty()) }
        return
    }
    var isBattle by remember { mutableStateOf(false) }
    val held = remember { mutableSetOf<Key>() }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    GameCanvas(
        if (isBattle) pictures.battle else pictures.title,
        Modifier.fillMaxSize()
            .pointerInput(Unit) {
                detectTapGestures {
                    isBattle = !isBattle
                    focus.requestFocus()
                }
            }
            .onKeyEvent {
                // A held key comes again and again.
                val isForGame = it.isForGame()
                if (it.type != KeyEventType.KeyDown) held.remove(it.key) else if (isForGame && held.add(it.key)) isBattle = !isBattle
                isForGame
            }
            .focusRequester(focus).focusable(),
    )
}
