package dev.pelotasplus.historyline.computer

import dev.pelotasplus.historyline.data.Bytes
import dev.pelotasplus.historyline.data.UNIT_TYPES
import dev.pelotasplus.historyline.rules.BattleState
import dev.pelotasplus.historyline.rules.Orders

/** What a type of unit is for, in one campaign. */
internal class Role(val value: Int, val flags: Int, val escorts: Int) {
    companion object {
        const val CAPTURES = 1
        const val ARTILLERY = 2
        const val ESCORTS = 0x1C
        const val WANTS_ESCORT = 0x20
        const val GUARD = 0x40
        const val CARRIES_BUILT = 0x280
        const val TRANSPORT = 0x380
        const val MAY_BE_BUILT = 0x400
    }
}

/** A file such as map/00.com; the maps for two players have none. */
internal fun roles(data: ByteArray): List<Role> = List(UNIT_TYPES) { n ->
    val b = Bytes(data, 6 * n)
    Role(b.s8(0), b.u16(2), b.u8(4))
}

/** [goal] is the number of a unit or, on the map, cell * 2. [reach] is for passing use: a distance, weak spots, done or not. */
internal class Job(var goal: Int = 0, var reach: Int = 0, var value: Int = -1, var threat: Int = 0, var kind: Int = 0) {
    fun set(kind: Int, goal: Int, value: Int) {
        this.kind = kind
        this.goal = goal
        this.value = value
    }

    companion object {
        const val NONE = 0
        const val GO = 1
        const val ATTACK = 2
        const val GANG = 3
        const val STAY = 4
        const val LEAVE = 5
        const val REPAIR = 6
        const val FOLLOW = 7
        const val REPAIR_FAR = 9
        const val RETREAT = 10
        const val HOME = 11
        const val BOARD = 12
        const val FETCH = 13
        const val SHELL = 14
    }
}

internal sealed interface Command {
    class Move(val unit: Int, val to: Int) : Command

    /** To the first cell where it may stop. */
    class Leave(val unit: Int) : Command

    /** [target] is a unit. */
    class Attack(val unit: Int, val target: Int) : Command
    class Repair(val unit: Int) : Command
    class Build(val type: Int, val factory: Int) : Command
    data object End : Command
}

/** What the computers of a battle remember; both use the same tables. Jobs by unit. */
internal class Memories(val roles: List<Role>, val chance: Chance) {
    val moves = MutableList(BattleState.UNITS) { Job() }
    val attacks = MutableList(BattleState.UNITS) { Job() }

    /** For a new unit with a number that another one had. */
    fun forget(unit: Int) {
        moves[unit] = Job()
        attacks[unit] = Job()
    }
}

internal fun Orders.carryOut(command: Command, side: Int, memories: Memories) {
    when (command) {
        is Command.Move -> move(command.unit, command.to, side)
        is Command.Leave -> leave(command.unit, side)
        is Command.Attack -> attack(command.unit, state.units[command.target].cell(side), side)
        is Command.Repair -> repair(command.unit, side)
        is Command.Build -> build(command.type, command.factory, side)?.let(memories::forget)
        Command.End -> Unit
    }
}
