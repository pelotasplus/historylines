package dev.pelotasplus.historyline.flow

import dev.pelotasplus.historyline.computer.Command
import dev.pelotasplus.historyline.render.Marks
import dev.pelotasplus.historyline.rules.NO_UNIT
import kotlin.math.abs

/** Gives the orders of a computer with the buttons of its pad, as a player would. */
internal class ComputerHand(private val desk: Desk, private val holders: HolderHand, private val view: View, hasEnded: Boolean) {
    private val battle = desk.battle
    private val state = desk.state
    private val hexes = state.hexes
    private val side = view.side
    private val orders = battle.orders
    private var hasTurnEnded = false

    /** By number of GAME.TXT. */
    var message = if (hasEnded) ORDERS else WAITS
        private set
    var isThinking = !hasEnded
        private set
    var buttons = Buttons(0)
        private set

    private val presses = sequence {
        if (hasEnded) untilTurnEnds()
        while (true) for (thought in battle.thoughts(side)) {
            isThinking = thought == Thought.Assessing || thought == Thought.Planning
            message = when (thought) {
                Thought.Assessing -> ASSESSES
                Thought.Planning -> if (message == PLANS) PLANS_ON else PLANS
                Thought.Looking -> LOOKS
                is Thought.Order -> ORDERS
            }
            if (thought is Thought.Order) {
                give(thought.command)
                rest()
            }
            rest()
            while (desk.walk != null) rest()
        }
    }.iterator()

    /** Once a frame. */
    fun next() {
        buttons = Buttons(presses.next())
    }

    fun beginTurn() {
        hasTurnEnded = true
    }

    private suspend fun SequenceScope<Int>.give(command: Command) = when (command) {
        is Command.Move -> move(command)
        is Command.Attack -> attack(command)
        is Command.Leave -> leave(command)
        is Command.Repair -> repair(command)
        is Command.Build -> build(command)
        Command.End -> end()
    }

    private suspend fun SequenceScope<Int>.move(command: Command.Move) {
        untilWalkEnds()
        goTo(state.units[command.unit].cell(side))
        choose(Buttons.UP)
        steerTo(command.to)
        val isRefused = !desk.marks.has(view.cell, Marks.Kind.REACH, side) || !orders.mayStop(command.unit, view.cell, side)
        if (isRefused) view.givesUp = true
        yield(Buttons.FIRE)
        rest()
        yield(Buttons.FIRE)
    }

    private suspend fun SequenceScope<Int>.attack(command: Command.Attack) {
        goTo(state.units[command.unit].cell(side))
        choose(Buttons.UP)
        val target = state.units[command.target].cell(side)
        steerTo(target)
        val isTarget = desk.marks.has(target, Marks.Kind.TARGET, side)
        if (!isTarget) view.givesUp = true
        yield(Buttons.FIRE)
        if (!isTarget) yield(Buttons.FIRE)
    }

    private suspend fun SequenceScope<Int>.end() {
        val headquarters = state.headquarters[side].cell
        goTo(headquarters)
        steerTo(headquarters + hexes.width)
        while (desk.walk != null) rest()
        hasTurnEnded = false
        choose(Buttons.LEFT)
        untilTurnEnds()
    }

    private suspend fun SequenceScope<Int>.untilTurnEnds() {
        while (!hasTurnEnded) rest()
        rest()
    }

    private suspend fun SequenceScope<Int>.leave(command: Command.Leave) {
        val holder = orders.holderOf(command.unit, side) ?: return
        rest()
        goTo(holder.cell)
        choose(Buttons.LEFT)
        steerToSlot(holder.inside[side].indexOf(command.unit))
        untilWalkEnds()
        choose(Buttons.UP)
        rest()
        val goal = view.leaving?.let { orders.goals(command.unit, side, it.reach).firstOrNull() }
        if (goal == null) view.givesUp = true
        rest()
        steerTo(goal ?: holder.cell)
        yield(Buttons.FIRE)
        yield(Buttons.FIRE)
        choose(Buttons.RIGHT)
    }

    private suspend fun SequenceScope<Int>.repair(command: Command.Repair) {
        val holder = orders.holderOf(command.unit, side) ?: return
        rest()
        goTo(holder.cell)
        choose(Buttons.LEFT)
        steerToSlot(holder.inside[side].indexOf(command.unit))
        choose(Buttons.DOWN)
        choose(Buttons.RIGHT)
    }

    /** What can no longer be paid is not on the list; then the original builds the first that is. */
    private suspend fun SequenceScope<Int>.build(command: Command.Build) {
        val factory = state.factories[command.factory]
        goTo(factory.cell)
        choose(Buttons.LEFT)
        steerToSlot(factory.inside[side].indexOfLast { it == NO_UNIT }.coerceAtLeast(0))
        choose(Buttons.LEFT)
        val item = holders.builds.indexOf(command.type)
        while (item > if (view.step == View.Step.LIST) view.listSlot + view.scroll else view.slot) yield(Buttons.DOWN)
        rest()
        choose(Buttons.LEFT)
        choose(Buttons.RIGHT)
    }

    // ---- single movements

    private suspend fun SequenceScope<Int>.rest() = yield(0)

    private suspend fun SequenceScope<Int>.untilWalkEnds() {
        while (desk.walk != null) rest()
        rest()
    }

    /** Fire with a direction, then let go. */
    private suspend fun SequenceScope<Int>.choose(direction: Int) {
        yield(Buttons.FIRE or direction)
        rest()
        rest()
    }

    /** Over the overview if it is far. */
    private suspend fun SequenceScope<Int>.goTo(cell: Int) {
        val isNear = abs(hexes.column(view.cell) - hexes.column(cell)) < NEAR && abs(hexes.row(view.cell) - hexes.row(cell)) < NEAR
        rest()
        if (view.step == View.Step.FREE && !isNear) {
            choose(Buttons.RIGHT)
            steerWindowTo(cell)
            yield(Buttons.FIRE)
        }
        steerTo(cell)
        rest()
    }

    private suspend fun SequenceScope<Int>.steerWindowTo(cell: Int) {
        val column = (hexes.column(cell) - 5).coerceAtLeast(0).coerceAtMost(View.lastColumn(hexes)) and 1.inv()
        val row = (hexes.row(cell) - 4).coerceAtLeast(0).coerceAtMost(View.lastRow(hexes)) and 1.inv()
        while (view.overviewColumn != column || view.overviewRow != row) steer(column - view.overviewColumn, row - view.overviewRow)
        rest()
    }

    private suspend fun SequenceScope<Int>.steerTo(cell: Int) {
        if (cell in 0 until hexes.size && hexes.column(cell) < hexes.width - 1 && hexes.row(cell) < hexes.height - 1) {
            while (view.cell != cell) steer(hexes.column(cell) - hexes.column(view.cell), hexes.row(cell) - hexes.row(view.cell))
        }
        rest()
    }

    private suspend fun SequenceScope<Int>.steer(columns: Int, rows: Int) {
        if (columns != 0) yield(if (columns < 0) Buttons.LEFT else Buttons.RIGHT)
        if (rows != 0) yield(if (rows < 0) Buttons.UP else Buttons.DOWN)
    }

    private suspend fun SequenceScope<Int>.steerToSlot(slot: Int) {
        while (view.slot != slot) yield(if (view.slot < slot) Buttons.DOWN else Buttons.UP)
        rest()
    }

    private companion object {
        const val WAITS = 0x4E
        const val ORDERS = 0x4F
        const val LOOKS = 0x60
        const val ASSESSES = 0x61
        const val PLANS = 0x62
        const val PLANS_ON = 0x63
        const val NEAR = 5
    }
}
