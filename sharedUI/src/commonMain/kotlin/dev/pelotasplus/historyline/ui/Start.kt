package dev.pelotasplus.historyline.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.pelotasplus.historyline.audio.SoundBoard
import dev.pelotasplus.historyline.data.GameFiles
import dev.pelotasplus.historyline.data.ImportException
import dev.pelotasplus.historyline.data.Language
import dev.pelotasplus.historyline.data.Speech
import dev.pelotasplus.historyline.flow.Input
import dev.pelotasplus.historyline.flow.Machine
import dev.pelotasplus.historyline.flow.launcher
import kotlin.time.Clock

private const val DAY = 86_400_000L

/** 18.2 a second since midnight. */
private fun biosClock(): Int = (Clock.System.now().toEpochMilliseconds() % DAY * 182 / 10_000).toInt()

/** The way from the start page to the game. */
class Start(
    private val source: GameSource,
    private val onLeave: () -> Unit = {},
    private val makeSpeaker: () -> Speaker = ::Speaker,
) {
    sealed interface Page {
        data object Looking : Page
        class Ask(val problem: String?) : Page
        class Ready(val files: GameFiles) : Page
        class Playing(val files: GameFiles, val machine: Machine, internal val speaker: Speaker) : Page {
            private val board = SoundBoard(files)

            internal fun step(inputs: List<Input>) {
                val sounds = machine.step(inputs)
                if (sounds.isNotEmpty()) speaker.give(board.orders(sounds))
            }
        }
    }

    var page: Page by mutableStateOf(Page.Looking)
        private set

    /** Names of saved games and lists of the best; null if they are not shown. */
    var kept: List<String>? by mutableStateOf(null)
        private set

    var refused: List<String> by mutableStateOf(emptyList())
        private set

    var isMenuOpen: Boolean by mutableStateOf(false)

    private val speech = Speech(source.language)
    private var spoken: Language by mutableStateOf(speech.language)

    /** A game that is running speaks it at once. */
    var language: Language
        get() = spoken
        set(value) {
            spoken = value
            speech.language = value
            source.language = value
        }

    val canForget: Boolean get() = source.forget != null
    private var hasBegun = false

    /** Only the first call counts: a platform may have to build its screen again. */
    fun begin() {
        if (hasBegun) return
        hasBegun = true
        source.find(::show)
    }

    fun choose() = source.choose(::show)

    fun play() {
        refused = emptyList()
        (page as? Page.Ready)?.let { page = playing(it.files) }
    }

    fun forget() {
        source.forget?.invoke()
        page = Page.Ask(null)
    }

    fun takeIn() {
        source.saves?.takeIn {
            refused = it
            lookForSaves()
        }
    }

    fun saveToDisk(name: String) {
        source.saves?.saveToDisk(name)
    }

    private fun lookForSaves() {
        kept = source.saves?.names
    }

    /** Before the app ends. */
    fun close() {
        (page as? Page.Playing)?.speaker?.close()
    }

    /** After the game has ended. */
    fun leave() {
        close()
        lookForSaves()
        val files = (page as? Page.Playing)?.files ?: return
        if (source.waitsForPlayer) page = Page.Ready(files) else onLeave()
    }

    private fun playing(files: GameFiles): Page = try {
        Page.Playing(files, launcher(files.speaking(speech), ::biosClock, source.storage), makeSpeaker())
    } catch (e: ImportException) {
        Page.Ask(e.message)
    }

    private fun show(found: Found) {
        lookForSaves()
        page = when (found) {
            Found.Nothing -> Page.Ask(null)
            is Found.Problem -> Page.Ask(found.message)
            is Found.Game -> if (source.waitsForPlayer) Page.Ready(found.files) else playing(found.files)
        }
    }
}
