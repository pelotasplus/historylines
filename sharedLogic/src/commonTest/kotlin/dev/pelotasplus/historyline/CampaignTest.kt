package dev.pelotasplus.historyline

import dev.pelotasplus.historyline.data.Best
import dev.pelotasplus.historyline.data.Level
import dev.pelotasplus.historyline.flow.After
import dev.pelotasplus.historyline.flow.Film
import dev.pelotasplus.historyline.flow.Outcome
import dev.pelotasplus.historyline.flow.after
import dev.pelotasplus.historyline.flow.orderAfter
import dev.pelotasplus.historyline.rules.Result
import dev.pelotasplus.historyline.rules.Result.BOTH_GONE
import dev.pelotasplus.historyline.rules.Result.HEADQUARTERS_LOST
import dev.pelotasplus.historyline.rules.Result.HEADQUARTERS_TAKEN
import dev.pelotasplus.historyline.rules.Result.LOST
import dev.pelotasplus.historyline.rules.Result.WON
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CampaignTest {
    private val levels = List(72) { Level("", if (it < 48) 1 else 2, if (it in listOf(23, 47, 71)) 0 else 1, it == 23 || it == 47, false) }
    private val german = listOf(false, true)
    private val french = listOf(true, false)
    private val people = listOf(false, false)
    private val computers = listOf(true, true)

    private fun play(level: Int, isComputer: List<Boolean>, vararg results: Result, round: Int = 1, score: Int = 1000): After =
        after(Outcome(level, round, score, isComputer, results.toList().ifEmpty { null }), levels)

    @Test
    fun aVictoryLeadsToTheNextLevel() {
        with(play(0, german, HEADQUARTERS_TAKEN, HEADQUARTERS_LOST)) {
            assertEquals(1, level)
            assertEquals(0 to 1000, record!!.level to record.score)
            assertEquals(Film.HEADQUARTERS to 0, film to filmSide)
            assertTrue(canGetOrder)
            assertEquals(Film.ORDER_GERMAN, orderFilm)
            assertEquals(0, firstPaper)
            assertFalse(isEnd)
        }
    }

    @Test
    fun destroyedEnemiesGive500Points() {
        with(play(24, french, LOST, WON)) {
            assertEquals(25, level)
            assertEquals(24 to 1500, record!!.level to record.score)
            assertEquals(Film.DESTROYED to 1, film to filmSide)
            assertEquals(Film.ORDER_FRENCH, orderFilm)
            assertEquals(0, firstPaper)
        }
    }

    /** The papers are those of the level before the one that was lost, a bug of the original. */
    @Test
    fun aLostBattle() {
        with(play(2, german, HEADQUARTERS_LOST, HEADQUARTERS_TAKEN)) {
            assertEquals(2, level)
            assertNull(record)
            assertNull(film)
            assertFalse(canGetOrder)
            assertEquals(2, firstPaper)
        }
        assertNull(play(0, german, LOST, WON).firstPaper)
        assertEquals(46, play(24, french, WON, LOST).firstPaper)
        assertEquals(44, play(23, german, LOST, WON).firstPaper)
    }

    @Test
    fun givenUp() {
        with(play(7, german, round = 0)) {
            assertEquals(7, level)
            assertNull(record)
            assertNull(film)
            assertEquals(14, firstPaper)
        }
        assertEquals(0, play(24, french).firstPaper)
        assertNull(play(48, people).firstPaper)
    }

    @Test
    fun theEndOfACampaign() {
        for ((level, players) in listOf(23 to german, 47 to french)) {
            val won = if (players == german) listOf(WON, LOST) else listOf(LOST, WON)
            with(play(level, players, *won.toTypedArray())) {
                assertTrue(isEnd)
                assertEquals(level, this.level)
                assertEquals(46, firstPaper)
            }
            assertFalse(play(level, players, *won.reversed().toTypedArray()).isEnd)
        }
    }

    @Test
    fun twoPeopleWinWheneverItIsDecided() {
        with(play(48, people, HEADQUARTERS_LOST, HEADQUARTERS_TAKEN)) {
            assertEquals(49, level)
            assertEquals(Film.HEADQUARTERS to 1, film to filmSide)
            assertEquals(Film.ORDER_FRENCH, orderFilm)
            assertNull(firstPaper)
        }
        assertEquals(71, play(71, people, WON, LOST).level)
        assertNull(play(3, people, WON, LOST).firstPaper)
    }

    @Test
    fun onlyTheSideOfTheCampaignCanWin() {
        assertEquals(3, play(3, french, LOST, WON).level)
        assertNull(play(3, french, LOST, WON).film)
        assertEquals(30, play(30, german, WON, LOST).level)
        assertEquals(5, play(5, computers, WON, LOST).level)
        assertEquals(8, play(5, computers, WON, LOST).firstPaper)
    }

    @Test
    fun nobodyIsLeft() {
        for (players in listOf(german, people)) {
            with(play(5, players, BOTH_GONE, BOTH_GONE)) {
                assertEquals(5, level)
                assertNull(film)
                assertNull(record)
            }
        }
        assertEquals(10, play(5, german, BOTH_GONE, BOTH_GONE).firstPaper)
    }

    /** The original leaves before it has counted anything, and takes the ticks of a frame for the number of the list. */
    @Test
    fun wonInTheFirstRound() {
        with(play(7, german, WON, LOST, round = 0)) {
            assertEquals(7, level)
            assertEquals(4 to 1000, record!!.level to record.score)
            assertEquals(Film.DESTROYED, film)
            assertFalse(canGetOrder)
            assertEquals(12, firstPaper)
        }
        assertFalse(play(23, german, WON, LOST, round = 0).isEnd)
    }

    @Test
    fun everyLevelLeadsToOneThatExists() {
        for (level in levels.indices) {
            val players = if (level < 24) german else if (level < 48) french else people
            val won = if (players == french) arrayOf(LOST, WON) else arrayOf(WON, LOST)
            with(play(level, players, *won)) { assertTrue(this.level in levels.indices, "$level") }
        }
    }

    @Test
    fun anOrderByChance() {
        val best = listOf(50, 20, 70, 90).map { Best(it, ByteArray(6)) }
        assertNull(orderAfter(20, best, 0))
        assertEquals(listOf(0, 1, 2) + List(5) { null }, List(8) { orderAfter(21, best, it) })
        assertEquals(1, orderAfter(21, best, 0x7FF9))
    }
}
