package dev.pelotasplus.historyline.flow

import dev.pelotasplus.historyline.data.Point

/** Whether clicks in a battle go to the hexes; else the mouse pushes the cursor as in the original. It may change at any time. */
class MouseStyle(var isPointing: Boolean = false)

/** [at]: in pixels of the picture. */
internal class Click(val at: Point, val isRight: Boolean)
