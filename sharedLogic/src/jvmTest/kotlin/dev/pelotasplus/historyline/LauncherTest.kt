package dev.pelotasplus.historyline

import dev.pelotasplus.historyline.Scan.ESCAPE
import dev.pelotasplus.historyline.Scan.SPACE
import dev.pelotasplus.historyline.data.screen
import dev.pelotasplus.historyline.flow.Input
import dev.pelotasplus.historyline.flow.Machine
import dev.pelotasplus.historyline.flow.Sound
import dev.pelotasplus.historyline.flow.launcher
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LauncherTest {
    private fun launched() = launcher(Original.files)
    private fun player(level: Int, loser: Int) = Player(level, loser, program = { launcher(Original.files, storage = it) })
    private val logo = screen(Original.loaded("bb.iff")).pixels

    /** During the first fade a key is lost. */
    private fun Player.skipTheIntro() {
        wait(120)
        press(ESCAPE)
        until("the logo") { machine.page.pixels.contentEquals(logo) }
    }

    private fun Player.toDos() {
        skipTheIntro()
        wait(100)
        press(SPACE, wait = 120)
        press(SPACE)
        untilMusic("mnu.adl")
        wait(30)
        press(ESCAPE, SPACE)
        until("the end") { machine.isOver }
    }

    @Test
    fun introGameAndToDos() = with(player(0, loser = 1)) {
        toDos()
        assertFalse(played.any { it.startsWith("extro/") })
    }

    @Test
    fun theLastLevelsLeadToTheExtro() {
        for (level in listOf(23, 47)) with(player(level, loser = if (level < 24) 1 else 0)) {
            skipTheIntro()
            load()
            decide()
            readThePapers("txt/zwtxt1.adl")
            until("the extro") { music == "extro/extro1.adl" }
            wait(200)
            assertFalse(machine.isOver)
            press(ESCAPE)
            until("the end") { machine.isOver }
        }
    }

    @Test
    fun aHeldEscapeSkipsNeitherLogoNorMenu() = with(player(0, loser = 1)) {
        wait(1)
        wait(80, Input.KeyDown(ESCAPE))
        until("the logo") { machine.page.pixels.contentEquals(logo) }
        wait(1000)
        assertFalse("mnu.adl" in played, "the logo is not over")
        untilMusic("mnu.adl")
        wait(500)
        assertFalse(machine.isOver)
    }

    @Test
    fun anEscapeHeldSinceThePapersDoesNotEndTheExtro() = with(player(23, loser = 1)) {
        skipTheIntro()
        load()
        decide()
        until("the papers") { music == "txt/zwtxt1.adl" }
        wait(1, Input.KeyDown(ESCAPE))
        until("the extro", steps = 20_000) { music == "extro/extro1.adl" }
        wait(600)
        assertFalse(machine.isOver)
    }

    @Test
    fun aSecondProgramBeginsAsTheFirst() {
        fun first(machine: Machine) = List(3000) { machine.step(emptyList()) to hash(machine.shown.pixels) }
        val one = first(launched())
        player(0, loser = 1).toDos()
        assertEquals(one, first(launched()))
    }

    @Test
    fun fromTheIntroToTheNextLevel() = with(player(0, loser = 1)) {
        until("the end of the intro", steps = 60_000) { machine.page.pixels.contentEquals(logo) }
        assertEquals(listOf("intro/intro.adl"), played)
        assertTrue(heard.any { it is Sound.LoopMusic })
        load()
        decide()
        readThePapers("txt/zwtxt1.adl")
        enterAName()
        isMenuOf(1)
        start(1)
    }
}
