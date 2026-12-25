package dev.pelotasplus.historyline

import dev.pelotasplus.historyline.data.Bytes
import dev.pelotasplus.historyline.data.Ground
import dev.pelotasplus.historyline.data.unitTypes
import dev.pelotasplus.historyline.rules.BattleState
import dev.pelotasplus.historyline.rules.BattleUnit
import dev.pelotasplus.historyline.rules.GroundFlag
import dev.pelotasplus.historyline.rules.Hexes
import dev.pelotasplus.historyline.rules.Movement
import dev.pelotasplus.historyline.rules.NO_UNIT
import dev.pelotasplus.historyline.rules.SideMap
import dev.pelotasplus.historyline.rules.battleState
import java.io.ByteArrayInputStream
import java.util.zip.GZIPInputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val MARKS = 32
private const val COLUMNS = 64
private const val WAYS = MARKS + 4096 + 260

class MovementTest {
    private val state = Memory("reach-06").state
    private val movement = Movement(state)

    private class Call(val at: String, val memory: Bytes) {
        fun marks(bits: Int) = (0 until COLUMNS * 68).filter { memory.u8(MARKS + it) and bits != 0 }.toSet()
        fun word(n: Int) = memory.u16(4 + 2 * n)
        fun byte(n: Int) = word(n) and 0xFF
    }

    private fun calls(): List<Call> {
        val text = GZIPInputStream(ByteArrayInputStream(Original.capture("battle/reach-06.trace.json.gz"))).readBytes().decodeToString()
        fun values(key: String) = Regex("\"$key\": \"([^\"]*)\"").findAll(text).map { it.groupValues[1] }.toList()
        return values("at").zip(values("mem")) { at, memory ->
            Call(at, Bytes(ByteArray(memory.length / 2) { memory.substring(2 * it, 2 * it + 2).toInt(16).toByte() }))
        }
    }

    private fun mark(cell: Int) = state.hexes.row(cell) * COLUMNS + state.hexes.column(cell)
    private fun cell(mark: Int) = mark / COLUMNS * state.hexes.width + mark % COLUMNS

    @Test
    fun asTheGame() {
        val open = ArrayDeque<Call>()
        val seen = mutableMapOf<String, Int>()
        for (call in calls()) {
            if (call.at in setOf("0c82:0366", "0c82:0624", "0c82:0e47")) {
                open.addLast(call)
                continue
            }
            val from = open.removeLastOrNull() ?: continue
            seen[call.at] = (seen[call.at] ?: 0) + 1
            when (call.at) {
                "0c82:061c" -> {
                    val side = from.word(5)
                    val avoid = from.word(6).takeIf { it != 0xFFFF } ?: 0
                    val reach = movement.reach(from.byte(3), from.word(0) / 2, from.byte(4), side, avoid)
                    assertEquals(call.marks(1 shl side), reach.cells.map(::mark).toSet())
                }
                "0c82:09ee" -> {
                    val side = from.word(4)
                    val targets = movement.targets(from.byte(5), from.word(2) / 2, side, from.byte(3), from.word(6)).map(::mark).toSet()
                    val changed = (0 until COLUMNS * 68).filter { call.memory.u8(MARKS + it) != from.memory.u8(MARKS + it) }
                    assertTrue(targets.containsAll(changed))
                    assertTrue(call.marks(4 shl side).containsAll(targets))
                }
                else -> {
                    val side = from.word(5)
                    val marked = from.marks(1 shl side).map(::cell).toSet()
                    val way = movement.way(from.byte(2), from.word(3) / 2, from.word(4) / 2, side) { it in marked }.orEmpty()
                    val length = call.memory.u16(WAYS)
                    assertEquals(List(length) { call.memory.u16(WAYS + 2 + 200 * side + 2 * it) / 2 }, way)
                }
            }
        }
        assertEquals(setOf("0c82:061c", "0c82:09ee", "0c82:13d9"), seen.keys)
    }

    @Test
    fun placesForADepotInTheTablesOfTheGame() {
        val hexes = Hexes(9, 9)
        val types = unitTypes(Original.loaded("unit.dat"))
        val maps = List(2) { SideMap(ByteArray(81), ByteArray(81) { NO_UNIT.toByte() }) }
        val state = BattleState(hexes, types, types.map { true }, listOf(Ground(GroundFlag.FREE, 1, 1, 1, 0)), ruleTables, maps)
        val sameInBoth = listOf(0 to -2, 2 to -1, 2 to 0, 0 to 1, -2 to 0, -2 to -1)
        val even = listOf(1 to -2, 1 to 0, -1 to 0, -1 to -2)
        val odd = listOf(1 to -1, 1 to 1, -1 to 1, -1 to -1)
        for ((column, steps) in listOf(4 to even, 5 to odd)) {
            state.units[0] = BattleUnit(flags = 0, pos = IntArray(2) { 2 * (4 * 9 + column) + 1 })
            val expected = (sameInBoth + steps).map { (x, y) -> (4 + y) * 9 + column + x }.toSet()
            assertEquals(expected, Movement(state).depotPlaces(0, 0).toSet())
        }
    }

    @Test
    fun atTheEdgesOfEveryMap() {
        val types = unitTypes(Original.loaded("unit.dat"))
        for (level in 0..71) {
            val state = battleState(Original.files, level)
            val movement = Movement(state)
            val (width, height) = state.hexes.width to state.hexes.height
            val cells = listOf(0, 1, width / 2, width - 2, width - 1).flatMap { x -> listOf(0, height / 2, height - 1).map { it * width + x } }
            for (cell in cells) for (type in types) {
                val side = type.number and 1
                state.units[240] = BattleUnit(
                    flags = type.flags or side, flags2 = type.flags2, type = type.number, pos = IntArray(2) { 2 * cell + 1 },
                )
                val found = movement.reach(240, cell, type.moves, side, 0).cells + movement.targets(240, cell, side) +
                    movement.depotPlaces(240, side) + movement.trenchPlaces(240, side)
                assertTrue(found.all { it in 0 until width * height }, "level $level, cell $cell, type ${type.number}")
            }
        }
    }
}
