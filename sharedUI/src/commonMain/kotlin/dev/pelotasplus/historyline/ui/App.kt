package dev.pelotasplus.historyline.ui

import androidx.compose.foundation.background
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/** The caller keeps [start], so that a new App goes on where the old one was. */
@Composable
fun App(start: Start, keyboard: Keyboard = Keyboard(LocalWindowInfo.current.isWindowFocused)) {
    LaunchedEffect(start) { start.begin() }
    MaterialTheme(darkColorScheme()) {
        Box(Modifier.fillMaxSize().background(Color.Black), Alignment.Center) {
            when (val page = start.page) {
                Start.Page.Looking -> Message("Reading the game's files...")
                is Start.Page.Ask -> Ask(page.problem, start::choose)
                is Start.Page.Ready -> Ready(start::play, if (start.canForget) start::forget else null)
                is Start.Page.Playing -> GameScreen(page.machine, keyboard, start::leave)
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
