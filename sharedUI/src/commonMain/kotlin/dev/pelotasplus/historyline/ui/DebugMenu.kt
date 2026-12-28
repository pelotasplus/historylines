package dev.pelotasplus.historyline.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.unit.dp
import dev.pelotasplus.historyline.data.Language

/** Always on top. No popup: in a Wasm build its items get no clicks. */
@Composable
internal fun DebugMenu(
    isOpen: Boolean, onOpen: (Boolean) -> Unit, language: Language, onLanguage: (Language) -> Unit,
    isPointing: Boolean, onPointing: (Boolean) -> Unit, isOverGame: Boolean,
) {
    Box(Modifier.fillMaxSize(), Alignment.TopEnd) {
        if (isOpen) return@Box Panel({ onOpen(false) }, language, onLanguage, isPointing, onPointing)
        Button(
            { onOpen(true) },
            // Tab is a key of the game and must not lead here.
            Modifier.padding(8.dp).size(64.dp, 28.dp).focusProperties { canFocus = !isOverGame },
            contentPadding = PaddingValues(0.dp),
        ) { Text("Debug", style = MaterialTheme.typography.labelMedium) }
    }
}

@Composable
private fun Panel(
    onClose: () -> Unit, language: Language, onLanguage: (Language) -> Unit, isPointing: Boolean, onPointing: (Boolean) -> Unit,
) {
    val focus = remember { FocusRequester() }
    var hasShortcuts by remember { mutableStateOf(false) }
    val inputMode = LocalInputModeManager.current
    LaunchedEffect(Unit) {
        // After a click a button takes no focus otherwise.
        inputMode.requestInputMode(InputMode.Keyboard)
        focus.requestFocus()
    }
    Column(
        Modifier.padding(8.dp).width(if (hasShortcuts) 400.dp else 180.dp).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
            // Else clicks between the buttons reach the start page.
            .pointerInput(Unit) {}
            .padding(8.dp),
        Arrangement.spacedBy(4.dp),
    ) {
        Line("Close", onClose, Modifier.focusRequester(focus))
        when (language) {
            Language.GERMAN -> Line("Language: German", { onLanguage(Language.ENGLISH) })
            Language.ENGLISH -> Line("Language: English", { onLanguage(Language.GERMAN) })
        }
        Line(if (isPointing) "Mouse: point and click" else "Mouse: as in 1992", { onPointing(!isPointing) })
        Line("Keyboard shortcuts", { hasShortcuts = !hasShortcuts })
        if (hasShortcuts) Shortcuts()
    }
}

@Composable
private fun Line(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) =
    Button(onClick, modifier.fillMaxWidth().height(40.dp), contentPadding = PaddingValues(0.dp)) { Text(text) }
