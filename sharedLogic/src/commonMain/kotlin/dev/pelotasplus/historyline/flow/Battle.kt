package dev.pelotasplus.historyline.flow

import dev.pelotasplus.historyline.computer.Chance
import dev.pelotasplus.historyline.computer.Command
import dev.pelotasplus.historyline.computer.ComputerPlayer
import dev.pelotasplus.historyline.computer.Job
import dev.pelotasplus.historyline.computer.Memories
import dev.pelotasplus.historyline.computer.Role
import dev.pelotasplus.historyline.computer.carryOut
import dev.pelotasplus.historyline.computer.roles
import dev.pelotasplus.historyline.data.GameFiles
import dev.pelotasplus.historyline.data.UNIT_TYPES
import dev.pelotasplus.historyline.data.levels
import dev.pelotasplus.historyline.rules.BattleState
import dev.pelotasplus.historyline.rules.Event
import dev.pelotasplus.historyline.rules.Orders
import dev.pelotasplus.historyline.rules.TurnResult
import dev.pelotasplus.historyline.rules.TypeFlag
import dev.pelotasplus.historyline.rules.battleState
import dev.pelotasplus.historyline.rules.has
import dev.pelotasplus.historyline.rules.mapFile
import dev.pelotasplus.historyline.rules.resolving
import dev.pelotasplus.historyline.rules.sameSide

internal sealed interface Thought {
    data object Assessing : Thought
    data object Planning : Thought
    data object Looking : Thought
    class Order(val command: Command) : Thought
}

/**
 * A battle from its start. The maps for two players have no roles for a computer: there the original goes on
 * with [lastRoles], those of the campaign battle before, or with none at all.
 */
internal class Battle(
    files: GameFiles,
    val settings: BattleSettings,
    chance: Chance,
    lastRoles: List<Role>? = null,
    val state: BattleState = battleState(files, settings.level),
    attacker: Int = 1,
    /** The best score of this level so far. */
    val best: Int = 0,
    round: Int = 0,
    score: Int? = null,
    /** The counter of the BIOS, for [reseed]. */
    private val clock: (() -> Int)? = null,
) {
    val isWinter = settings.isWinter
    val showsOwnDepotsOnly = settings.showsOwnDepotsOnly
    val code = levels(files.read("codes.dat"))[settings.level].code

    val roles: List<Role> = mapFile(settings.level, "com").let { name ->
        if (name in GameFiles.fileNames) roles(files.read(name)) else lastRoles ?: List(UNIT_TYPES) { Role(0, 0, 0) }
    }
    val memories = Memories(roles, chance)
    val orders = Orders(state, settings.isComputer.map { if (it) null else settings.moveLimit })
    private val computers = settings.isComputer.mapIndexed { side, isComputer -> if (isComputer) ComputerPlayer(orders, side, memories) else null }
    private var hasAssessed = false
    private var hasAttackerOrdered = false

    /** The side that attacks in this phase; the other one moves. */
    var attacker = attacker
        private set
    var round = round
        private set
    var score = score ?: worth()
        private set

    var music = musicNow()
        private set

    /** The original does so whenever it loads the screen of the battle. */
    fun chooseMusic() {
        music = musicNow()
    }

    /** By how the units stand against each other, seen from the player. */
    private fun musicNow(): Sound.Music {
        val (german, french) = state.forces.map { it.units + 1 }
        val isFrench = settings.isComputer == listOf(true, false)
        val ratio = 0x100 * (if (isFrench) french else german) / (if (isFrench) german else french)
        return Sound.Music(if (ratio > 0x140) "ongame1.adl" else if (ratio < 0xC0) "ongame3.adl" else "ongame2.adl")
    }

    /** A single player always has the controls of player 1, on either side. */
    fun playerOf(side: Int) = if (settings.isComputer.any { it } && settings.level in FRENCH_CAMPAIGN) 1 - side else side

    /** The computer never says so. */
    fun isAtLimit(side: Int) = !settings.isComputer[side] && orders.isAtLimit(side)

    /**
     * What a computer does in this phase; each order has to be given before the next thought is asked for. The mover values
     * the enemy before the attacker's first order and waits for its last if that is a computer, too.
     */
    fun thoughts(side: Int): Sequence<Thought> = sequence {
        val computer = requireNotNull(computers[side]) { "Side $side is not a computer" }
        assess()
        yield(Thought.Assessing)
        val attacks = side == attacker
        if (!attacks) {
            while (computers[attacker] != null && !hasAttackerOrdered) yield(Thought.Planning)
            for (step in computer.plan()) yield(Thought.Planning)
        }
        for (command in computer.commands(attacks)) {
            if (command == Command.End && attacks) hasAttackerOrdered = true
            yield(if (command == null) Thought.Looking else Thought.Order(command))
        }
    }

    /** [thoughts], each order given at once. The attacker has to be asked first. */
    fun think(side: Int): Sequence<Command?> = thoughts(side).map { thought ->
        (thought as? Thought.Order)?.command?.also { orders.carryOut(it, side, memories) }
    }

    /** How many percent of its units on the map the mover has given orders to. */
    fun progress(side: Int): Int {
        val own = state.units.indices.filter { n ->
            val unit = state.units[n]
            !unit.isDead && !unit.isHeld && !unit.isRear && !(unit.flags2 has TypeFlag.WORTHLESS) &&
                !(roles[unit.type].flags has Role.TRANSPORT) && sameSide(unit.flags, side)
        }
        if (own.isEmpty()) return 0
        return (100 - (own.count { memories.moves[it].kind == Job.NONE } shl 8) / ((own.size shl 8) / 100)).coerceIn(0, 99)
    }

    private fun assess() {
        if (!hasAssessed) computers[1 - attacker]?.assess()
        hasAssessed = true
    }

    /** The original does so before every battle sequence, which takes numbers from the generator of the computers. */
    fun reseed() {
        clock?.let { memories.chance.seedFromClock(it()) }
    }

    /** Both sides have ended their phase. */
    fun endTurn(): TurnResult = (endingTurn().last() as Event.Over).result

    /** The new turn has begun with the last event. */
    fun endingTurn(): Sequence<Event> = sequence {
        for (event in state.resolving(attacker)) {
            if (event is Event.Over) beginTurn()
            yield(event)
        }
    }

    private fun beginTurn() {
        state.attackers.forEach { it.clear() }
        score = worth()
        attacker = 1 - attacker
        if (attacker == 1) round++
        hasAssessed = false
        hasAttackerOrdered = false
        state.raw[attacker] = state.raw[attacker] + orders.income(attacker) and 0xFFFF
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
