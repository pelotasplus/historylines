package dev.pelotasplus.historyline.flow

import dev.pelotasplus.historyline.computer.Chance
import dev.pelotasplus.historyline.computer.Command
import dev.pelotasplus.historyline.computer.ComputerPlayer
import dev.pelotasplus.historyline.computer.Memories
import dev.pelotasplus.historyline.computer.Role
import dev.pelotasplus.historyline.computer.carryOut
import dev.pelotasplus.historyline.computer.roles
import dev.pelotasplus.historyline.data.GameFiles
import dev.pelotasplus.historyline.data.UNIT_TYPES
import dev.pelotasplus.historyline.rules.BattleState
import dev.pelotasplus.historyline.rules.Orders
import dev.pelotasplus.historyline.rules.TurnResult
import dev.pelotasplus.historyline.rules.TypeFlag
import dev.pelotasplus.historyline.rules.battleState
import dev.pelotasplus.historyline.rules.has
import dev.pelotasplus.historyline.rules.mapFile
import dev.pelotasplus.historyline.rules.resolve

/**
 * A battle from its start. The maps for two players have no roles for a computer: there the original goes on
 * with [lastRoles], those of the campaign battle before, or with none at all.
 */
internal class Battle(files: GameFiles, private val settings: BattleSettings, chance: Chance, lastRoles: List<Role>? = null) {
    val roles: List<Role> = mapFile(settings.level, "com").let { name ->
        if (name in GameFiles.fileNames) roles(files.read(name)) else lastRoles ?: List(UNIT_TYPES) { Role(0, 0, 0) }
    }
    val state: BattleState = battleState(files, settings.level)
    val memories = Memories(roles, chance)
    val orders = Orders(state, settings.isComputer.map { if (it) null else settings.moveLimit })
    private val computers = settings.isComputer.mapIndexed { side, isComputer -> if (isComputer) ComputerPlayer(orders, side, memories) else null }
    private var hasAssessed = false

    /** The side that attacks in this phase; the other one moves. */
    var attacker = 1
        private set
    var round = 0
        private set
    var score = worth()
        private set

    /**
     * The orders of a computer for this phase, each carried out as it is given. The attacker has to be asked first:
     * the mover values the enemy before the attacker's first order and plans after its last. Null means that it still thinks.
     */
    fun think(side: Int): Sequence<Command?> = sequence {
        val computer = requireNotNull(computers[side]) { "Side $side is not a computer" }
        assess()
        yield(null)
        if (side != attacker) for (step in computer.plan()) yield(null)
        for (command in computer.commands(attacks = side == attacker)) {
            orders.carryOut(command, side, memories)
            yield(command)
        }
    }

    private fun assess() {
        if (!hasAssessed) computers[1 - attacker]?.assess()
        hasAssessed = true
    }

    /** Both sides have ended their phase. */
    fun endTurn(): TurnResult {
        val result = state.resolve(attacker)
        state.attackers.forEach { it.clear() }
        score = worth()
        attacker = 1 - attacker
        if (attacker == 1) round++
        hasAssessed = false
        state.raw[attacker] = state.raw[attacker] + orders.income(attacker) and 0xFFFF
        return result
    }

    internal fun worth(): Int {
        val armour = state.units.filter { !it.isDead && !it.isRear && !(it.flags2 has TypeFlag.MAN_BUILT) }.sumOf { state.type(it).armour }
        val factor = when (settings.moveLimit) { 4 -> 4; 8 -> 3; 16 -> 2; else -> 1 }
        return minOf((armour + if (settings.showsOwnDepotsOnly) SECRECY else 0) * factor, HIGHEST_SCORE)
    }

    private companion object {
        const val SECRECY = 100
        const val HIGHEST_SCORE = 0x7EF4
    }
}
