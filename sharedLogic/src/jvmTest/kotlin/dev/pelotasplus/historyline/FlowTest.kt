package dev.pelotasplus.historyline

import dev.pelotasplus.historyline.flow.Machine
import dev.pelotasplus.historyline.flow.MemoryStorage
import dev.pelotasplus.historyline.flow.Menu
import dev.pelotasplus.historyline.flow.titles
import dev.pelotasplus.historyline.render.MenuPainter
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** The app does what the original did when it was recorded. */
class FlowTest {
    private fun titlesAndMenu() = Machine(Original.files) {
        titles(Original.files)
        with(Menu(MenuPainter(Original.files), MemoryStorage())) { choose() }
    }

    @Test
    fun titles() = Recording("menu").until("stop").assertSameOn(Machine(Original.files) { titles(Original.files) })

    @Test
    fun menu() = Recording("menu").assertSameOn(titlesAndMenu())

    @Test
    fun code() = Recording("flow-code").assertSameOn(titlesAndMenu())

    @Test
    fun country() = Recording("flow-country").withoutTheBattle().assertSameOn(titlesAndMenu())

    @Test
    fun mouse() = Recording("flow-mouse").withoutTheBattle().assertSameOn(titlesAndMenu())

    @Test
    fun quirks() = Recording("flow-quirks").assertSameOn(titlesAndMenu())

    @Test
    fun notices() {
        val recording = Recording("menu")
        val ours = recording.playedOn(titlesAndMenu())
        assertNull(recording.difference(ours))
        assertNotNull(recording.with(recording.rowOf("page", 90), "0").difference(ours))
        assertNotNull(recording.without(recording.rowOf("effect", 3)).difference(ours))
        val effect = recording.rowOf("effect", 3)
        assertNotNull(recording.exchanged(effect - 1).difference(ours))
    }
}
