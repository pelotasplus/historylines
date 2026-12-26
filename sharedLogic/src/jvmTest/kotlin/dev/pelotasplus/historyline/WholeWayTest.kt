package dev.pelotasplus.historyline

import dev.pelotasplus.historyline.Scan.ESCAPE
import dev.pelotasplus.historyline.Scan.F1
import dev.pelotasplus.historyline.Scan.SPACE
import dev.pelotasplus.historyline.data.bestList
import dev.pelotasplus.historyline.flow.Input
import dev.pelotasplus.historyline.flow.Sound
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The whole program with real keys, from a battle whose next turn decides it. */
class WholeWayTest {
    @Test
    fun theLastFightIsShownBeforeTheVictory() = with(Player(0, loser = 1, hasLastFight = true)) {
        load()
        heard.clear()
        press(F1)
        until("the sequence") { heard.any { it is Sound.InFight } }
        until("the end of the sequence") { Sound.StopChannel(7) in heard }
        until("the notice of the victory") { machine.brightness == 0xFC && music?.startsWith("ongame") == true }
        decide()
        readThePapers("txt/zwtxt1.adl")
        enterAName()
        isMenuOf(1)
    }

    @Test
    fun aVictoryLeadsToTheNextLevel() {
        for ((level, music) in listOf(0 to "txt/zwtxt1.adl", 24 to "txt/zwtxt1.adl")) {
            val player = Player(level, loser = if (level < 24) 1 else 0)
            with(player) {
                load()
                decide()
                readThePapers(music)
                enterAName()
                isMenuOf(level + 1)
                assertTrue(bestList(storage.read("%02d.HI".format(level))).any { it.score > 500 })
                start(level + 1)
            }
        }
    }

    @Test
    fun aDefeatDoesNot() = with(Player(2, loser = 0)) {
        load()
        decide()
        readThePapers("txt/zwtxt1.adl")
        isMenuOf(2)
        assertNull(storage.read("02.HI"))
        assertFalse("mnuhi.adl" in played)
        start(2)
    }

    @Test
    fun theLastVictoryEndsTheGame() {
        for (level in listOf(23, 47)) with(Player(level, loser = if (level < 24) 1 else 0)) {
            load()
            decide()
            readThePapers("txt/zwtxt1.adl")
            until("the end") { machine.isOver }
        }
    }

    @Test
    fun keysPressedDuringAFilmDoNotReachThePaperOrTheMenu() = with(Player(0, loser = 1)) {
        load()
        decide()
        until("the paper") {
            if (music?.startsWith("txt/") != true) press(ESCAPE, SPACE, wait = 12)
            music?.startsWith("txt/") == true
        }
        val before = machine.flips
        wait(200)
        assertTrue(machine.flips - before > 20, "The paper stands still")
        assertEquals("txt/zwtxt1.adl", music)
    }

    @Test
    fun escInThePaperDoesNotLeaveTheMenu() = with(Player(2, loser = 0)) {
        load()
        decide()
        untilMusic("txt/zwtxt1.adl")
        press(ESCAPE)
        until("the next paper") { music == null }
        untilMusic("txt/zwtxt1.adl")
        wait(150, Input.KeyDown(ESCAPE))
        wait(1, Input.KeyUp(ESCAPE))
        isMenuOf(2)
        wait(800, Input.KeyDown(ESCAPE))
        assertFalse(machine.isOver)
    }

    @Test
    fun aBattleLeavesNoScoreBehind() = with(Player(0, loser = 1)) {
        load()
        decide()
        readThePapers("txt/zwtxt1.adl")
        enterAName()
        isMenuOf(1)
        start(1)
        played.clear()
        wait(60)
        press(ESCAPE)
        press(0x2C, letter = 'y')
        readThePapers("txt/zwtxt1.adl")
        isMenuOf(1)
        assertFalse("mnuhi.adl" in played)
        assertNull(storage.read("01.HI"))
    }
}
