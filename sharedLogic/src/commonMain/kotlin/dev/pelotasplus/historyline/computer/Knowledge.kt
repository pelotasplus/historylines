package dev.pelotasplus.historyline.computer

import dev.pelotasplus.historyline.data.UnitType
import dev.pelotasplus.historyline.rules.BattleState
import dev.pelotasplus.historyline.rules.BattleUnit
import dev.pelotasplus.historyline.rules.Holder
import dev.pelotasplus.historyline.rules.LAST_UNIT
import dev.pelotasplus.historyline.rules.Movement
import dev.pelotasplus.historyline.rules.NO_UNIT
import dev.pelotasplus.historyline.rules.has
import dev.pelotasplus.historyline.rules.sameSide

/** What one computer sees of the battle. */
internal class Knowledge(val state: BattleState, val side: Int, val memories: Memories) {
    val hexes = state.hexes
    val units = state.units
    val moves = memories.moves
    val attacks = memories.attacks
    val movement = Movement(state)
    private val map = state.maps[side]

    fun type(unit: BattleUnit): UnitType = state.type(unit)
    fun role(unit: BattleUnit): Role = memories.roles[unit.type]

    fun isMine(unit: BattleUnit) = sameSide(unit.flags, side)

    /** As [isMine], but side 0 takes neutral units for its own, and side 1 for the enemy's. */
    fun isOurs(unit: BattleUnit) = sameSide(side, unit.flags)
    fun isTheirs(unit: BattleUnit) = sameSide(1 - side, unit.flags)

    fun cell(unit: BattleUnit) = unit.cell(side)
    fun unitAt(cell: Int): Int = if (cell in 0 until hexes.size) map.unit(cell) else NO_UNIT
    fun groundAt(cell: Int): Int = state.ground(side, cell).flags

    fun give(unit: Int, kind: Int, goal: Int, value: Int) {
        moves[unit].set(kind, goal, value)
        attacks[unit].kind = Job.NONE
        attacks[unit].value = -1
    }

    /** From [goal] back to the unit however far it is, or null. */
    fun wayTo(goal: Int, index: Int, overEnemies: Boolean = true, overOwn: Boolean = true): List<Int>? {
        val unit = units[index]
        val classes = type(unit).classes
        return movement.way(index, cell(unit), goal, side) { cell ->
            val there = map.unit(cell)
            state.ground(side, cell).classes has classes && (there > LAST_UNIT || units[there].let { other ->
                (overEnemies || isOurs(other)) && (overOwn || !isMine(other) || unit.pos[side] == 2 * cell)
            })
        }
    }

    /** Its length in cells. */
    fun lengthTo(goal: Int, unit: Int, overEnemies: Boolean = true): Int? = wayTo(goal, unit, overEnemies)?.size

    fun isSurrounded(cell: Int): Boolean {
        val enemies = hexes.neighbours(cell).map { near -> near != null && unitAt(near).let { it <= LAST_UNIT && isTheirs(units[it]) } }
        return enemies.count { it } > 3 || (0..2).any { enemies[it] && enemies[it + 3] }
    }

    /** One's own buildings, headquarters first. */
    fun stores(): List<Holder> =
        (state.headquarters + state.factories + state.depots).filter { !it.isDead && !it.isNeutral && sameSide(it.flags, side) }

    fun repairPlaces(): List<Int> = if (money() >= REPAIR) stores().map { it.cell } else emptyList()
    fun money(): Int = state.raw[side].toShort().toInt()

    companion object {
        const val FAR = 1000
        const val REPAIR = 15
        const val WEAPONLESS = 0xC0
    }
}
