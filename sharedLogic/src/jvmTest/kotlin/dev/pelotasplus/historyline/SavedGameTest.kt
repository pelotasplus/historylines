package dev.pelotasplus.historyline

import dev.pelotasplus.historyline.computer.Chance
import dev.pelotasplus.historyline.computer.Job
import dev.pelotasplus.historyline.data.Block
import dev.pelotasplus.historyline.data.SavedGame
import dev.pelotasplus.historyline.flow.Battle
import dev.pelotasplus.historyline.flow.Loaded
import dev.pelotasplus.historyline.flow.View
import dev.pelotasplus.historyline.flow.loaded
import dev.pelotasplus.historyline.flow.saved
import dev.pelotasplus.historyline.render.Marks
import dev.pelotasplus.historyline.rules.isSound
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SavedGameTest {
    private val original = Original.capture("battle/save-00.dat")
    private val menu = settings(5, listOf(true, true))

    private fun load(bytes: ByteArray, chance: Chance = Chance(1, 281)): Loaded? =
        SavedGame.from(bytes)?.let { loaded(Original.files, it, menu, chance) }

    private fun save(from: Loaded) = with(from) { saved(Original.files, battle, places, signs, marks, hasMusic, hasEffects) }

    /** Where two files differ, by block. */
    private fun differences(theirs: ByteArray, ours: ByteArray): Map<Block?, List<Int>> {
        assertEquals(theirs.size, ours.size)
        return theirs.indices.filter { theirs[it] != ours[it] }
            .groupBy { at -> Block.entries.lastOrNull { it.start <= at } }
            .mapValues { (block, places) -> places.map { it - (block?.start ?: 0) } }
    }

    @Test
    fun theSaveOfTheOriginalIsRead() {
        val memory = Memory("save-00")
        val game = assertNotNull(load(original))
        assertSame(memory.state, game.battle.state, "save-00")
        assertEquals(memory.attacker, game.battle.attacker)
        assertEquals(memory.score, game.battle.score)
        assertEquals(memory.facts[0].round, game.battle.round)
        assertEquals(listOf(false, true), game.battle.settings.isComputer)
        assertNull(game.battle.settings.moveLimit)
        assertEquals(memory.views.map { it.cell }, game.places.map { it.corner + it.row * memory.state.hexes.width + it.column })
        assertTrue(game.hasMusic && game.hasEffects)
    }

    @Test
    fun whatIsReadIsWrittenAgain() {
        val wrong = differences(original, save(load(original)!!).bytes)
        val isKnown: (Map.Entry<Block?, List<Int>>) -> Boolean = { (block, places) ->
            when (block) {
                Block.MAP_0, Block.MAP_1 -> places.all { it >= 2 * 16 * 24 }
                Block.ORDERS_0, Block.ORDERS_1, Block.WORK_0, Block.WORK_1 -> true
                Block.PALETTE -> places.all { it >= 0x300 }
                Block.FLAGS -> places.all { it == 0 || it in 0x13..0x16 || it in 0x19..0x86 }
                Block.VIEW_0, Block.VIEW_1 -> places.all { it in 4..0x0B || it in 0x14..0x15 || it in 0x1C..0x1F || it >= 0x2B }
                Block.THOUGHTS, Block.COMMANDS, Block.BUTTONS -> true
                else -> false
            }
        }
        assertEquals(emptyMap(), wrong.filterNot(isKnown))
    }

    /** From a memory of the original at the end of a phase, saved and loaded: nothing of the battle is lost. */
    @Test
    fun allKindsOfBattles() {
        val names = listOf("turns-02/turn6", "turns-22/turn6", "turns-47/turn5", "turns-54/turn6", "turns-15/turn8", "turns-depot/turn5")
            .map { "$it-before" to "battle" } +
            listOf("one", "transport", "dig", "france", "limit", "turn", "load").map { "battle-$it-last" to "frames" }
        for ((name, folder) in names) {
            val memory = Memory(name, folder)
            val state = memory.state
            assertTrue(state.isSound(), name)
            val battle = Battle(Original.files, memory.settings, Chance(1, 281), state = state, attacker = memory.attacker, round = memory.facts[0].round, score = memory.score)
            battle.memories.moves[3].set(Job.HOME, 77, -5)
            battle.memories.attacks[240].set(Job.SHELL, 0x1234, 400)
            val before = Loaded(battle, memory.views.map { it.place }, List(2) { View.Sign.END }, memory.marks, hasMusic = false, hasEffects = true)
            val after = assertNotNull(load(save(before).bytes), name)
            assertSame(state, after.battle.state, name)
            assertEquals(state.attackers, after.battle.state.attackers, name)
            assertEquals(listOf(battle.round, battle.score, battle.attacker), with(after.battle) { listOf(round, score, attacker) }, name)
            assertEquals(memory.settings.isComputer, after.battle.settings.isComputer, name)
            assertEquals(memory.settings.moveLimit, after.battle.settings.moveLimit, name)
            assertEquals(memory.settings.showsOwnDepotsOnly, after.battle.settings.showsOwnDepotsOnly, name)
            for (cell in 0 until state.hexes.size) for (side in 0..1) assertEquals(memory.marks.of(cell, side), after.marks.of(cell, side), name)
            for (tables in listOf(battle.memories to after.battle.memories)) {
                assertEquals(tables.first.moves.map(::text), tables.second.moves.map(::text), name)
                assertEquals(tables.first.attacks.map(::text), tables.second.attacks.map(::text), name)
            }
            assertEquals(false to true, after.hasMusic to after.hasEffects)
        }
    }

    private fun text(job: Job) = with(job) { "$goal $reach $value $threat $kind" }

    @Test
    fun aLoadedBattleGoesOnLikeTheOneThatWasSaved() {
        for (level in listOf(2, 6, 45)) {
            fun battle(chance: Chance) = Battle(Original.files, twoComputers(level), chance)
            var chance = Chance(1, 281)
            val straight = battle(chance)
            var loaded = battle(Chance(1, 281).also { chance = it })
            repeat(6) { phase ->
                for (battle in listOf(straight, loaded)) {
                    for (side in listOf(battle.attacker, 1 - battle.attacker)) battle.think(side).forEach { _ -> }
                }
                val hexes = loaded.state.hexes
                val views = List(2) { side -> View(side).apply { center(hexes, loaded.state.headquarters[side].cell) } }
                val before = Loaded(loaded, views.map { it.place }, views.map { it.sign }, Marks(hexes.size), hasMusic = true, hasEffects = true)
                loaded = load(save(before).bytes, chance)!!.battle
                assertEquals(straight.endTurn().results, loaded.endTurn().results)
                assertSame(straight.state, loaded.state, "level $level, phase $phase")
                assertEquals(straight.memories.moves.map(::text), loaded.memories.moves.map(::text))
            }
        }
    }

    @Test
    fun aDamagedFileIsNoGame() {
        fun changed(at: Int, vararg values: Int) = original.copyOf().also { for ((n, value) in values.withIndex()) it[at + n] = value.toByte() }
        assertNull(load(ByteArray(0)))
        assertNull(load(original.copyOf(original.size - 1)))
        assertNull(load(changed(0, 1)))
        assertNull(load(changed(4, 'X'.code)), "a code that is not there")
        assertNull(load(changed(Block.FLAGS.start + 0x17, 72)), "a level that is not there")
        assertNull(load(changed(Block.MAP_0.start + 2 * 40 + 1, 250)), "unit 250 on the map")
        assertNull(load(changed(Block.MAP_1.start + 2 * 40, 200)), "ground 200")
        assertNull(load(changed(Block.UNITS.start + 8, 60)), "type 60")
        assertNull(load(changed(Block.UNITS.start + 12, 0x40)), "a unit beside the map")
        assertNull(load(changed(Block.VIEW_1.start + 3, 0x40)), "a window beside the map")
        assertNull(load(changed(Block.CARGOS.start, 242)), "unit 242 in a transport")
        assertNull(load(ByteArray(original.size) { if (it == 1) 7 else -1 }))
        assertNotNull(load(original))
    }

    /** Whether [bytes] are loaded; then three phases are played. */
    private fun plays(bytes: ByteArray, what: String): Boolean {
        try {
            val battle = load(bytes)?.battle ?: return false
            repeat(3) {
                if (battle.endTurn().results != null) return true
                for (side in listOf(battle.attacker, 1 - battle.attacker)) if (battle.settings.isComputer[side]) battle.think(side).forEach { _ -> }
            }
            return true
        } catch (e: RuntimeException) {
            throw AssertionError("$what: $e", e)
        }
    }

    @Test
    fun aDamagedGameIsRefusedOrCanBePlayed() {
        val random = Random(1)
        for (name in listOf("save-00", "app-one", "app-two")) {
            val whole = Original.capture("battle/$name.dat")
            for (fill in listOf(0x00, 0xFF, 0xF6)) for (at in 2 until whole.size step 512) {
                plays(whole.copyOf().also { it.fill(fill.toByte(), at, minOf(at + 512, it.size)) }, "$name, $fill from $at")
            }
            for (block in Block.entries) repeat(minOf(block.length, 100)) {
                val at = block.start + random.nextInt(block.length)
                val value = random.nextInt(256)
                plays(whole.copyOf().also { it[at] = value.toByte() }, "$name, $value at $at in $block")
            }
        }
    }

    @Test
    fun noWholeGameIsRefused() {
        for (level in 0..71) {
            val battle = Battle(Original.files, twoComputers(level), Chance(1, 281))
            for (phase in 0..12) {
                assertTrue(battle.state.isSound(), "level $level, phase $phase")
                for (side in listOf(battle.attacker, 1 - battle.attacker)) battle.think(side).forEach { _ -> }
                assertTrue(battle.state.isSound(), "level $level, phase $phase, after the orders")
                if (battle.endTurn().results != null) break
            }
        }
    }
}
