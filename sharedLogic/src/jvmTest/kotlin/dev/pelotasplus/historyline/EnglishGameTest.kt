package dev.pelotasplus.historyline

import dev.pelotasplus.historyline.computer.Chance
import dev.pelotasplus.historyline.data.GameFiles
import dev.pelotasplus.historyline.data.Language
import dev.pelotasplus.historyline.data.SavedGame
import dev.pelotasplus.historyline.data.Speech
import dev.pelotasplus.historyline.flow.Battle
import dev.pelotasplus.historyline.flow.Loaded
import dev.pelotasplus.historyline.flow.View
import dev.pelotasplus.historyline.flow.loaded
import dev.pelotasplus.historyline.flow.saved
import dev.pelotasplus.historyline.render.Marks
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The language changes nothing but what is written on the screen. */
class EnglishGameTest {
    /** But for those of the computer, whose moves are compared in ComputerHandTest. */
    private val battles by lazy {
        Original.captured("frames").filter { it.endsWith(".jsonl.gz") }.map { it.removeSuffix(".jsonl.gz") }
            .filter { it !in setOf("battle-computers", "battle-fight-computer", "battle-one", "battle-france") }
    }

    @Test
    fun theSameKeysGiveTheSameBattle() {
        assertTrue(battles.size > 20, "$battles")
        assertNone("battles", battles.mapNotNull { Frames(it, english).difference() })
    }

    @Test
    fun soTheyDoIfTheLanguageChangesAtEveryPage() {
        for (name in listOf("battle-factory", "battle-transport", "battle-fight", "battle-save", "battle-limit")) {
            val speech = Speech()
            var pages = 0
            val frames = Frames(name, Original.files.speaking(speech)) { speech.language = Language.entries[pages++ % 2] }
            assertNull(frames.difference())
            assertTrue(pages > 20, "$name: $pages pages")
        }
    }

    private fun save(files: GameFiles, battle: Battle): ByteArray {
        val hexes = battle.state.hexes
        val views = List(2) { side -> View(side).apply { center(hexes, battle.state.headquarters[side].cell) } }
        return with(Loaded(battle, views.map { it.place }, views.map { it.sign }, Marks(hexes.size), hasMusic = true, hasEffects = true)) {
            saved(files, battle, places, signs, marks, hasMusic, hasEffects).bytes
        }
    }

    private fun Battle.phase() = apply {
        for (side in listOf(attacker, 1 - attacker)) think(side).forEach { _ -> }
        endTurn()
    }

    @Test
    fun savedGamesAreTheSame() {
        val settings = twoComputers(6)
        val german = Battle(Original.files, settings, Chance(1, 281))
        var chance = Chance(1, 281)
        var other = Battle(english, settings, chance)
        repeat(6) { phase ->
            german.phase()
            other.phase()
            val save = save(Original.files, german)
            assertContentEquals(save, save(english, other), "phase $phase")
            val next = if (phase % 2 == 0) Original.files else english
            other = assertNotNull(loaded(next, SavedGame.from(save)!!, settings, chance)).battle
        }
    }

    private fun aCampaign(files: GameFiles, level: Int, music: String) = Player(level, loser = if (level < 24) 1 else 0, files = files).apply {
        load()
        decide()
        readThePapers(music)
        enterAName()
        isMenuOf(level + 1)
        start(level + 1)
    }

    @Test
    fun aCampaignInEnglish() {
        for ((level, music) in listOf(0 to "txt/zwtxt1.adl", 2 to "txt/zwtxt2.adl", 24 to "txt/zwtxt1.adl")) {
            val list = "%02d.HI".format(level)
            val (theirs, ours) = aCampaign(Original.files, level, music) to aCampaign(english, level, music)
            assertContentEquals(assertNotNull(theirs.storage.read(list)), ours.storage.read(list))
            assertEquals(theirs.played, ours.played)
        }
    }

    @Test
    fun theLastVictoryInEnglish() = with(Player(23, loser = 1, files = english)) {
        load()
        decide()
        readThePapers("txt/zwtxt1.adl")
        until("the end") { machine.isOver }
    }
}
