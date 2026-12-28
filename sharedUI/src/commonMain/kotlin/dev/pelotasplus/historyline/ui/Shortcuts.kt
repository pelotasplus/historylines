package dev.pelotasplus.historyline.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

internal val SHORTCUTS = listOf(
    "Menu" to listOf(
        "Up, Down" to "Choose; player 2: D or F, C",
        "Space, Enter" to "Fire; player 2: Ctrl, Alt",
        "Left, Right" to "Country",
        "Esc" to "Back",
    ),
    "Battle, player 1" to listOf(
        "Arrows" to "Move the cursor",
        "Space, Enter" to "Fire",
    ),
    "Battle, player 2" to listOf(
        "D or F, C, X, V" to "Move the cursor up, down, left, right",
        "Ctrl, Alt" to "Fire",
    ),
    "Hold fire, press a direction, let fire go" to listOf(
        "Up" to "Move or attack",
        "Down" to "About the unit",
        "Left" to "Enter; on empty ground: end your phase",
        "Right" to "Overview",
    ),
    "The same in a building or transport" to listOf(
        "Up" to "Take the unit out",
        "Down" to "Repair it",
        "Left" to "Choose what to build, in a factory",
        "Right" to "Leave",
    ),
    "Battle, both players" to listOf(
        "F1" to "End the turn, after both phases",
        "D, then 0-9" to "Save, after both phases; Esc gives up",
        "F2, F3" to "Music, effects on or off",
        "F4" to "Numbers of the headquarters' radio",
        "F7, F8" to "Mouse on or off, its speed",
        "F9" to "Fights: all steps, every second, none",
        "Esc, then Y" to "Back to the menu",
    ),
    "Mouse: point and click" to listOf(
        "Click a unit" to "Show where it can go, or what it can hit",
        "Click a marked hex" to "Attack, or show the way; again: go",
        "Click a building" to "Enter; click a unit in it, or a free place",
        "Click twice" to "Build a unit of the list",
        "Right click" to "More signs around the hex; back; give up",
        "Edge of the map" to "Scroll",
        "Phases have ended" to "Click: go on; right click: take it back",
    ),
    "Intro and newspapers" to listOf(
        "Esc" to "Skip",
        "Space" to "Hold to stop a newspaper",
    ),
)

@Composable
internal fun Shortcuts() = Column(Modifier.verticalScroll(rememberScrollState())) {
    for ((title, keys) in SHORTCUTS) {
        Text(title, Modifier.padding(top = 6.dp), MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium)
        for ((key, meaning) in keys) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(key, Modifier.width(110.dp), MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            Text(meaning, Modifier.weight(1f), MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
    }
}
