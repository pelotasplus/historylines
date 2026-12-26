package dev.pelotasplus.historyline

import dev.pelotasplus.historyline.computer.Chance
import dev.pelotasplus.historyline.flow.Battle
import dev.pelotasplus.historyline.flow.Films
import dev.pelotasplus.historyline.flow.Machine
import dev.pelotasplus.historyline.flow.play
import dev.pelotasplus.historyline.flow.MemoryStorage
import dev.pelotasplus.historyline.flow.Menu
import dev.pelotasplus.historyline.flow.Outcome
import dev.pelotasplus.historyline.flow.Papers
import dev.pelotasplus.historyline.flow.Record
import dev.pelotasplus.historyline.flow.afterBattle
import dev.pelotasplus.historyline.flow.game
import dev.pelotasplus.historyline.flow.newUnits
import dev.pelotasplus.historyline.render.MenuPainter
import kotlin.test.Test

/** From battle to battle as in the original. */
class WayTest {
    private val painter = MenuPainter(Original.files)

    @Test
    fun name() = Recording("way-name").assertSameOn(
        Machine(Original.files) { with(Menu(painter, MemoryStorage())) { choose(Record(4, 1000)) } },
    )

    /** From the end of a battle, as the memory of the original has it. */
    private fun assertGoesOn(name: String, random: Int = 0, computers: List<Boolean>? = null) {
        val memory = Memory("way-$name-first", "flow")
        val settings = memory.settings
        val outcome = Outcome(settings.level, memory.facts[0].round, memory.score, computers ?: settings.isComputer, memory.results)
        val storage = MemoryStorage()
        val films = Films(Original.files)
        Recording("way-$name").assertSameOn(
            Machine(Original.files) {
                val after = afterBattle(films, Papers(Original.files, films), painter.levels, outcome, storage, random)
                if (!after.isEnd) with(Menu(painter, storage).also { it.level = after.level }) { choose(after.record) }
            },
        )
    }

    @Test
    fun won() = assertGoesOn("won", random = 1)

    /** The level was put in after the sides had been chosen, so the memory still has them the other way round. */
    @Test
    fun destroyed() = assertGoesOn("destroyed", random = 1, computers = listOf(true, false))

    @Test
    fun lost() = assertGoesOn("lost")

    @Test
    fun quit() = assertGoesOn("quit")

    @Test
    fun twoPeople() = assertGoesOn("two", random = 2)

    @Test
    fun endOfTheCampaign() = assertGoesOn("end", random = 1)

    @Test
    fun ship() = assertGoesOn("paper-21")

    @Test
    fun trench() = assertGoesOn("paper-44")

    private fun assertBegins(level: Int) = Recording("way-new-%02d".format(level)).untilTheBattle().assertSameOn(
        Machine(Original.files) {
            newUnits(Original.files, painter, level)
            play(Original.files, Battle(Original.files, settings(level, listOf(false, true), isWinter = level == 14), Chance(1, 281)))
        },
        sounds = 5,
    )

    @Test
    fun load() {
        val save = Original.capture("battle/save-00.dat")
        Recording("way-load").assertSameOn(game(Original.files, storage = MemoryStorage().apply { write("05.DAT", save) {} }))
    }

    @Test
    fun newUnitsOnLevel3() = assertBegins(3)

    @Test
    fun newUnitsOnLevel14() = assertBegins(14)

    @Test
    fun newUnitsOnLevel27() = assertBegins(27)
}
