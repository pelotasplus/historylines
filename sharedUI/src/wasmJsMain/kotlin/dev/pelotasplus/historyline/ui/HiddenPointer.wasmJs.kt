package dev.pelotasplus.historyline.ui

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.fromKeyword

@OptIn(ExperimentalComposeUiApi::class)
internal actual val hiddenPointer: PointerIcon = PointerIcon.fromKeyword("none")
