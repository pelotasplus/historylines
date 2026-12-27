package dev.pelotasplus.historyline.ui

import dev.pelotasplus.historyline.data.GameFiles
import dev.pelotasplus.historyline.data.Language
import dev.pelotasplus.historyline.flow.Storage

sealed interface Found {
    data object Nothing : Found
    class Problem(val message: String) : Found
    class Game(val files: GameFiles) : Found
}

/** Where a platform gets the player's files. It calls back on the UI thread. */
interface GameSource {
    /** Without asking the player. */
    fun find(onFound: (Found) -> Unit)

    /** Asks for the folder; does not call back when the player cancels. */
    fun choose(onFound: (Found) -> Unit)

    /** The start page is shown even when the files are there. */
    val waitsForPlayer: Boolean

    /** What the game has written before is there once [find] has called back. */
    val storage: Storage

    /** As the player left it; German at first. */
    var language: Language
}
