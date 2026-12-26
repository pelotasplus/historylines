package dev.pelotasplus.historyline

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Battles of the original, frame by frame. */
class BattleLoopTest {
    private fun assertShows(name: String) {
        val frames = Frames("battle-$name")
        assertNull(frames.difference()?.also(::println))
        if ("battle-$name" in SoundLog.RECORDED) SoundLog("battle-$name").assertHas(frames.heard)
    }

    @Test
    fun look() = assertShows("look")

    @Test
    fun wide() = assertShows("wide")

    @Test
    fun keys() = assertShows("keys")

    @Test
    fun move() = assertShows("move")

    @Test
    fun long() = assertShows("long")

    @Test
    fun factory() = assertShows("factory")

    @Test
    fun transport() = assertShows("transport")

    @Test
    fun load() = assertShows("load")

    @Test
    fun dig() = assertShows("dig")

    @Test
    fun limit() = assertShows("limit")

    @Test
    fun turn() = assertShows("turn")

    @Test
    fun end() = assertShows("end")

    @Test
    fun depot() = assertShows("depot")

    @Test
    fun depotOnTheRight() = assertShows("depot-right")

    @Test
    fun save() = assertShows("save")

    @Test
    fun fight() = assertShows("fight")

    @Test
    fun fightFast() = assertShows("fight-fast")

    @Test
    fun fightOff() = assertShows("fight-off")

    @Test
    fun fightKeys() = assertShows("fight-keys")

    @Test
    fun fightAtSea() = assertShows("fight-sea")

    @Test
    fun fightInWinter() = assertShows("fight-winter")

    @Test
    fun fightAndDepot() {
        val frames = Frames("battle-fight-depot")
        assertNull(frames.difference())
        val bright = frames.lights.takeLastWhile { it == 0xFC }
        assertTrue(bright.size > 100, "Only ${bright.size} pages of the depot are seen")
    }

    @Test
    fun lastFight() = assertShows("fight-last")

    @Test
    fun noticesInAFight() {
        val frames = Frames("battle-fight")
        assertNotNull(frames.changed(frames.row("light", 20), 1, "84").difference())
        assertNotNull(frames.changed(frames.row("part", 5), 2, "1").difference())
        assertNotNull(frames.changed(frames.row("fight", 2), 15, "0").difference())
        assertNotNull(frames.without(frames.row("silence", 3)).difference())
    }

    /** The waits on the board and of the explosions, in a turn with three fights. The original also takes time to draw. */
    @Test
    fun waits() {
        val frames = Frames("battle-turn")
        assertNull(frames.difference())
        val first = frames.row("turn", 0)
        val pages = (0 until frames.waits.size).filter { frames.row("frame", it) in first..first + 95 }
        assertEquals(54, pages.size)
        val wrong = pages.map { it to frames.waits[it] }.filter { (_, wait) -> wait.first - wait.second !in -5.0..1.0 }
        assertEquals(emptyList(), wrong)
    }

    @Test
    fun notices() {
        val frames = Frames("battle-look")
        val pad = (0..400).first { frames.isPressed(frames.row("pad", it)) }
        assertNotNull(frames.changed(frames.row("pad", pad), 2, "0000000000000000ff").difference())
        assertNotNull(frames.changed(frames.row("frame", 90), 4, "0").difference())
        assertNotNull(frames.without(frames.row("effect", 3)).difference())
    }
}
