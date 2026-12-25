package dev.pelotasplus.historyline.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.pelotasplus.historyline.data.GameFiles

/** The way from the start page to the game. */
class Start(private val source: GameSource) {
    sealed interface Page {
        data object Looking : Page
        class Ask(val problem: String?) : Page
        class Ready(val files: GameFiles) : Page
        class Playing(val files: GameFiles) : Page
    }

    var page: Page by mutableStateOf(Page.Looking)
        private set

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
        (page as? Page.Ready)?.let { page = Page.Playing(it.files) }
    }

    fun forget() {
        source.forget?.invoke()
        page = Page.Ask(null)
    }

    fun fail(message: String) {
        page = Page.Ask(message)
    }

    private fun show(found: Found) {
        page = when (found) {
            Found.Nothing -> Page.Ask(null)
            is Found.Problem -> Page.Ask(found.message)
            is Found.Game -> if (source.waitsForPlayer) Page.Ready(found.files) else Page.Playing(found.files)
        }
    }
}
