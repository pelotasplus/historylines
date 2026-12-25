package dev.pelotasplus.historyline.ui

import androidx.compose.ui.input.pointer.PointerIcon
import java.awt.Point
import java.awt.Toolkit
import java.awt.image.BufferedImage

internal actual val hiddenPointer: PointerIcon by lazy {
    val empty = BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB)
    PointerIcon(Toolkit.getDefaultToolkit().createCustomCursor(empty, Point(0, 0), "none"))
}
