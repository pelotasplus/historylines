package dev.pelotasplus.historyline.ui

import dev.pelotasplus.historyline.data.Language
import dev.pelotasplus.historyline.flow.MemoryStorage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertSame

/** What needs the game's files is tested in :desktopApp. */
class StartTest {
    private class Prepared(private val found: Found, vararg chosen: Found?) : GameSource {
        private val chosen = chosen.toMutableList()
        var searches = 0

        override fun find(onFound: (Found) -> Unit) {
            searches++
            onFound(found)
        }

        override fun choose(onFound: (Found) -> Unit) {
            chosen.removeAt(0)?.let(onFound)
        }

        override val storage = MemoryStorage()
        override var language = Language.GERMAN
        override var isPointing = false
    }

    private fun Start.problem() = assertIs<Start.Page.Ask>(page).problem

    @Test
    fun theMouseIsKept() {
        val source = Prepared(Found.Nothing)
        assertEquals(false, Start(source).isPointing)
        Start(source).isPointing = true
        assertEquals(true, source.isPointing)
        assertEquals(true, Start(source).isPointing)
    }

    @Test
    fun theShortcutsTellOfTheMouse() {
        assertEquals(1, SHORTCUTS.count { (title, _) -> title == "Mouse: point and click" })
    }

    @Test
    fun looksUntilTheSourceAnswers() {
        assertIs<Start.Page.Looking>(Start(Prepared(Found.Nothing)).page)
    }

    @Test
    fun nothingFound() {
        assertEquals(null, Start(Prepared(Found.Nothing)).apply { begin() }.problem())
    }

    @Test
    fun aProblemIsShown() {
        assertEquals("x", Start(Prepared(Found.Problem("x"))).apply { begin() }.problem())
    }

    @Test
    fun cancellingChangesNothing() {
        val start = Start(Prepared(Found.Problem("x"), null)).apply { begin() }
        val before = start.page
        start.choose()
        assertSame(before, start.page)
    }

    @Test
    fun theNewestProblemIsShown() {
        val start = Start(Prepared(Found.Nothing, Found.Problem("one"), Found.Problem("two"))).apply { begin() }
        start.choose()
        assertEquals("one", start.problem())
        start.choose()
        assertEquals("two", start.problem())
    }

    @Test
    fun searchesOnlyOnce() {
        val source = Prepared(Found.Nothing)
        Start(source).apply { begin(); begin() }
        assertEquals(1, source.searches)
    }

    @Test
    fun theLanguageIsThatOfTheSourceAndGoesBackToIt() {
        val source = Prepared(Found.Nothing).apply { language = Language.ENGLISH }
        val start = Start(source)
        assertEquals(Language.ENGLISH, start.language)
        start.language = Language.GERMAN
        assertEquals(Language.GERMAN to Language.GERMAN, start.language to source.language)
    }

}
