package dev.pelotasplus.historyline.flow

import dev.pelotasplus.historyline.data.GameFiles

/** hl14-18.exe: the intro, the game and, when a campaign has ended, the extro. [clock]: see [game]. */
fun launcher(files: GameFiles, clock: () -> Int = { 0 }, storage: Storage = MemoryStorage(), mouse: MouseStyle = MouseStyle()): Machine = Machine(files) {
    intro(files)
    if (mainProgram(files, clock, storage, mouse)) extro(files)
}
