package dev.pelotasplus.historyline

import dev.pelotasplus.historyline.computer.Chance
import dev.pelotasplus.historyline.computer.Command
import dev.pelotasplus.historyline.computer.roles
import dev.pelotasplus.historyline.flow.Battle
import dev.pelotasplus.historyline.flow.BattleSettings
import kotlin.test.Test
import kotlin.test.assertEquals

internal fun settings(level: Int, computers: List<Boolean>, moveLimit: Int? = null, showsOwnDepotsOnly: Boolean = false, isWinter: Boolean = false, hasBattleScenes: Boolean = false) = BattleSettings(
    level, isWinter = isWinter, isComputer = computers, moveLimit = moveLimit, showsOwnDepotsOnly = showsOwnDepotsOnly,
    palette = 0, hasBattleScenes = hasBattleScenes, mouseSide = 0, mouseSpeed = 0,
)

internal fun twoComputers(level: Int) = settings(level, listOf(true, true))

/** Whole battles as ../tools/plays.py plays them. */
class PlaysTest {
    private val rolesOfTheFirstMap = roles(Original.loaded("map/00.com"))

    private fun Command.pack(): ByteArray {
        fun of(code: Int, first: Int, second: Int) = byteArrayOf(code.toByte(), first.toByte(), second.toByte(), (second shr 8).toByte())
        return when (this) {
            is Command.Move -> of(1, unit, 2 * to)
            is Command.Attack -> of(2, unit, target)
            Command.End -> of(3, 0, 0)
            is Command.Leave -> of(4, unit, 0)
            is Command.Repair -> of(6, unit, 0)
            is Command.Build -> of(7, type, factory)
        }
    }

    private class Thought(val nanos: Long, val where: String)

    private fun play(level: Int): List<Thought> {
        val thoughts = mutableListOf<Thought>()
        val battle = Battle(Original.files, twoComputers(level), Chance(1, 281), rolesOfTheFirstMap)
        var commands = listOf(emptyList<Command>(), emptyList())
        for (row in plays.getValue(level)) {
            val more: List<Pair<String, ByteArray>> = when (row.moment) {
                "orders" -> {
                    val given = listOf(battle.attacker, 1 - battle.attacker).associateWith { side ->
                        val commands = battle.think(side).iterator()
                        var step = 0
                        buildList {
                            while (true) {
                                val start = System.nanoTime()
                                val hasNext = commands.hasNext()
                                thoughts += Thought(System.nanoTime() - start, "map $level, phase ${row.phase}, side $side, step ${step++}, command $size")
                                if (!hasNext) break
                                commands.next()?.let { add(it) }
                            }
                        }
                    }
                    commands = listOf(given.getValue(0), given.getValue(1))
                    commands.flatten().map { "command" to it.pack() }
                }
                "end" -> {
                    val results = battle.endTurn().results
                    listOf("results" to ByteArray(2) { results?.get(it)?.code?.toByte() ?: 0 })
                }
                else -> emptyList()
            }
            val where = "python3 ../tools/plays.py show ${row.level} ${row.phase}, ${row.moment}"
            if (row.moment == "orders") assertEquals(row.commands, commands.sumOf { it.size }, "Commands differ: $where")
            assertEquals(row.sha1, sha1Of(battle.state.parts() + battle.memories.parts(battle.state) + more), "The state differs: $where")
        }
        return thoughts
    }

    @Test
    fun all() {
        (0..71).toList().parallelStream().forEach(::play)
        // the shortest of three, for now and then the machine does something else
        val runs = List(3) { SLOWEST.flatMap(::play) }
        val longest = runs[0].indices.map { n -> runs.map { it[n] }.minBy { it.nanos } }.sortedByDescending { it.nanos }.take(5)
        for (it in longest) println("Thinks ${it.nanos / 1000} us: ${it.where}")
    }

    private companion object {
        val SLOWEST = listOf(6, 14, 22, 31, 32, 45)
    }
}
