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

    /** Null where no files are kept. */
    val forget: (() -> Unit)?

    /** The start page is shown even when the files are there. */
    val waitsForPlayer: Boolean

    /** What the game has written before is there once [find] has called back. */
    val storage: Storage

    /** Null where the player reaches them without the game's help. */
    val saves: Saves?

    /** As the player left it; German at first. */
    var language: Language
}

/** Saved games and lists of the best, to be exchanged with the DOS game. */
interface Saves {
    val names: List<String>

    /** Asks for files; [onDone] gets the names of those that were refused. It does not call back when the player cancels. */
    fun takeIn(onDone: (refused: List<String>) -> Unit)

    fun saveToDisk(name: String)
}
