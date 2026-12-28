package dev.pelotasplus.historyline.flow

import dev.pelotasplus.historyline.flow.View.Mode
import dev.pelotasplus.historyline.flow.View.Sign
import dev.pelotasplus.historyline.flow.View.Step
import dev.pelotasplus.historyline.render.Marks.Kind
import dev.pelotasplus.historyline.rules.Flag
import dev.pelotasplus.historyline.rules.NO_UNIT
import dev.pelotasplus.historyline.rules.Orders
import dev.pelotasplus.historyline.rules.TypeFlag
import dev.pelotasplus.historyline.rules.has
import dev.pelotasplus.historyline.rules.sameSide

/** On the map: the cursor, the signs around it, the choice of a goal or target. See THE CURSOR MENU in historyline.chani. */
internal class MapHand(private val desk: Desk) {
    private val battle = desk.battle
    private val state = desk.state
    private val hexes = state.hexes
    private val marks = desk.marks
    private val painter = desk.painter
    private val orders = battle.orders

    /** [scrolls]: the window goes on as long as the cursor stands at its edge; a hand puts it there without meaning that. */
    fun play(view: View, pad: Controls.Record, buttons: Buttons, scrolls: Boolean = true) {
        choose(view, pad, buttons.fire)
        if (buttons.fire) return
        if (scrolls || buttons.isDirection) moveCursor(view, buttons) else painter.hexUnderCursor(view)
    }

    // ---- choosing

    private fun choose(view: View, pad: Controls.Record, isFire: Boolean) {
        when (view.step) {
            Step.GOAL -> onFire(view, pad, isFire) {
                if (!chooseGoal(view)) {
                    desk.refuse()
                    view.step = Step.GOAL_REFUSED
                }
            }
            Step.WAY -> onFire(view, pad, isFire) {
                if (view.cell == view.way!!.cells.first()) {
                    confirm(view)
                } else {
                    desk.refuse()
                    pad.second = false
                    view.step = Step.WAY_REFUSED
                }
            }
            Step.TARGET -> onFire(view, pad, isFire) {
                if (!chooseTarget(view)) {
                    view.step = Step.TARGET_REFUSED
                    pad.second = false
                    desk.refuse()
                }
                view.hasLetGo = false
            }
            Step.GOAL_REFUSED, Step.WAY_REFUSED, Step.TARGET_REFUSED -> {
                if (!desk.isRefusing) chooseAgain(view)
                else if (pad.second || view.givesUp) {
                    view.givesUp = false
                    pad.second = false
                    view.hasLetGo = false
                    giveUp(view)
                }
                pad.isFireUp = false
            }
            Step.FIRE_IS_DOWN -> if (pad.isFireUp) {
                pad.isFireUp = false
                view.step = Step.FREE
            }
            else -> if (isFire) {
                desk.silence(view.side)
                view.mode = Mode.SIGNS
                view.step = Step.OPENING
            }
        }
    }

    private inline fun onFire(view: View, pad: Controls.Record, isFire: Boolean, choose: () -> Unit) {
        if (pad.isFireUp && !view.hasLetGo) view.hasLetGo = true
        else if (isFire && view.hasLetGo) {
            choose()
            pad.isFireUp = false
        }
    }

    private fun chooseAgain(view: View) {
        when (view.step) {
            Step.GOAL_REFUSED -> view.step = Step.GOAL
            Step.TARGET_REFUSED -> view.step = Step.TARGET
            else -> {
                showReachAgain(view)
                desk.effect(0)
                view.hasLetGo = false
            }
        }
    }

    private fun showReachAgain(view: View) {
        markReach(view)
        desk.window(view)
        view.step = Step.GOAL
    }

    /** From any step of a choice. */
    fun cancel(view: View, isSilent: Boolean = false) {
        if (view.step == Step.TARGET) view.step = Step.TARGET_REFUSED
        view.hasLetGo = false
        giveUp(view, isSilent)
    }

    private fun giveUp(view: View, isSilent: Boolean = false) {
        if (!isSilent) desk.effect(1)
        if (view.step == Step.TARGET_REFUSED) {
            view.set(Mode.MAP, Step.FIRE_IS_DOWN)
            return endTargets(view)
        }
        for (half in desk.halves(view.unit)) state.units[half].run { flags = flags and Flag.CHOSEN.inv() }
        marks.clear(Kind.CHOSEN, view.side)
        view.set(Mode.MAP, Step.FIRE_IS_DOWN)
        endChoice(view, isGone = false)
    }

    private fun markReach(view: View) = view.reach!!.cells.forEach { marks.set(it, Kind.REACH, view.side) }

    /** The hex of the cursor. If it is refused, the unit stays chosen. */
    fun chooseGoal(view: View): Boolean = chooseWay(view).also {
        if (it) {
            view.step = Step.WAY
            view.hasLetGo = false
        }
    }

    /** Instead of the goal whose way is shown. */
    fun chooseAnotherGoal(view: View): Boolean {
        showReachAgain(view)
        return chooseGoal(view)
    }

    private fun chooseWay(view: View): Boolean {
        val side = view.side
        if (!marks.has(view.cell, Kind.REACH, side)) return false
        val way = orders.way(view.unit, view.cell, side, view.reach!!)
        way.refusal?.let { desk.tell(side, it) }
        // The original's search uses these marks for itself and leaves none.
        if (way.cells.isNotEmpty() || way.refusal == Orders.TOO_FAR) marks.clear(Kind.CHOSEN, side)
        if (way.cells.isEmpty()) return false
        view.way = way
        painter.withoutMarks(view, Kind.REACH)
        marks.clear(Kind.REACH, side)
        way.cells.forEach { marks.set(it, Kind.REACH, side) }
        painter.marks(view)
        return true
    }

    fun confirm(view: View) {
        val covered = view.leaving?.holder?.unit ?: NO_UNIT
        desk.begin(orders.Walk(view.unit, view.way!!, view.side, covered))
        view.set(Mode.MAP, Step.FIRE_IS_DOWN)
        endChoice(view, isGone = true)
        view.hasLetGo = false
    }

    /** A unit out of a building leads back there. */
    private fun endChoice(view: View, isGone: Boolean) {
        val cells = desk.halves(view.unit).map { state.units[it].cell(view.side) }
        marks.clear(Kind.REACH, view.side)
        view.leaving?.let { leaving ->
            if (!isGone) orders.putBack(leaving, view.slot, view.side)
            view.goTo(view.before!!, hexes)
            view.leaving = null
            view.set(Mode.HOLDER, Step.OPENING)
        }
        desk.window(view)
        cells.forEach { desk.hex(view.side, it) }
    }

    fun chooseTarget(view: View): Boolean = attack(view).also {
        if (it) {
            view.set(Mode.MAP, Step.FIRE_IS_DOWN)
            endTargets(view)
        }
    }

    private fun attack(view: View): Boolean {
        val answer = orders.attack(view.unit, view.cell, view.side)
        if (answer.isDone) {
            desk.mark(view.unit, Kind.ACTED, view.side)
            desk.effect(0)
        }
        desk.tell(view.side, answer.text!!)
        return answer.isDone
    }

    private fun endTargets(view: View) {
        marks.clear(Kind.TARGET, view.side)
        desk.mark(view.unit, Kind.CHOSEN, view.side, isOn = false)
        desk.window(view)
    }

    // ---- the cursor

    fun point(view: View, column: Int, row: Int) {
        painter.hexUnderCursor(view)
        view.goTo(View.Place(view.corner, column, row), hexes)
    }

    /** By two hexes, [columns] and [rows] being -1, 0 or 1; false at the edge of the map. */
    fun scroll(view: View, columns: Int, rows: Int): Boolean {
        fun moved(from: Int, by: Int, last: Int) = if (by < 0 && from > 0) from - 2 else if (by > 0 && from / 2 < last / 2) from + 2 else from
        val column = moved(hexes.column(view.corner), columns, View.lastColumn(hexes))
        val row = moved(hexes.row(view.corner), rows, View.lastRow(hexes))
        val corner = row * hexes.width + column
        if (corner == view.corner) return false
        view.goTo(View.Place(corner, view.column, view.row), hexes)
        desk.window(view)
        return true
    }

    private fun moveCursor(view: View, buttons: Buttons) {
        var columns = 0
        var rows = 0
        val isLow = view.column and 1 == 1
        if (buttons.left || buttons.right) {
            columns = if (buttons.left) -1 else 1
            if (buttons.down && isLow) rows = 1
            if (buttons.up && !isLow) rows = -1
        } else if (buttons.up) rows = -1
        else if (buttons.down) rows = 1

        var cornerColumn = hexes.column(view.corner)
        var cornerRow = hexes.row(view.corner)
        var column = view.column + columns
        var row = view.row + rows
        if (row < 1) {
            if (cornerRow > 0) {
                cornerRow -= 2
                row++
            }
            if (row < 0) {
                row = 0
                rows = 0
            }
        } else if (row >= View.ROWS - 1) {
            if (cornerRow / 2 < View.lastRow(hexes) / 2) {
                cornerRow += 2
                row--
            }
            if (row > View.ROWS - 1) {
                row = View.ROWS - 1
                rows = 0
            }
        }
        if (column < 1) {
            if (cornerColumn > 0) {
                cornerColumn -= 2
                column++
            }
            if (column < 0) {
                column = 0
                columns = 0
            }
        } else if (column >= View.COLUMNS - 1) {
            if (cornerColumn / 2 < View.lastColumn(hexes) / 2) {
                cornerColumn += 2
                column--
            }
            if (column > View.COLUMNS - 1) {
                column = View.COLUMNS - 1
                columns = 0
            }
        }
        if (columns != 0 || rows != 0) desk.playNow(cursorEffect(view.side), view.side)
        painter.hexUnderCursor(view)
        val corner = cornerRow * hexes.width + cornerColumn
        val hasScrolled = corner != view.corner
        view.goTo(View.Place(corner, column, row), hexes)
        if (hasScrolled) desk.window(view)
    }

    // ---- the signs

    /** Fire is held while a sign is chosen; letting go does what the sign says. */
    fun signs(view: View, buttons: Buttons) {
        if (view.step == Step.OPENING) {
            view.allowed = allowed(view)
            view.step = Step.FREE
        }
        if (buttons.fire) choose(view, buttons) else act(view, view.sign)
    }

    fun act(view: View, sign: Sign) {
        view.sign = sign
        val there = state.maps[view.side].unit(view.cell)
        when (sign) {
            Sign.MOVE -> startMove(view, there)
            Sign.ATTACK -> startAttack(view, there)
            Sign.DETAILS -> view.set(Mode.DETAILS, Step.OPENING)
            Sign.OVERVIEW -> view.set(Mode.OVERVIEW, Step.OPENING, if (desk.overview.scale == 1) Sign.SMALL_WINDOW else Sign.WINDOW)
            // A transport may have driven on since the signs came up.
            Sign.ENTER -> if (Sign.ENTER in allowed(view)) view.set(Mode.HOLDER, Step.OPENING) else view.set(Mode.MAP)
            Sign.END -> view.set(Mode.ENDED, sign = Sign.END)
            else -> view.set(Mode.MAP)
        }
    }

    fun allowed(view: View): Set<Sign> = buildSet {
        val side = view.side
        val unit = state.units.getOrNull(state.maps[side].unit(view.cell))
        add(Sign.DETAILS)
        add(Sign.OVERVIEW)
        if (desk.walk == null) add(Sign.END)
        if (unit == null) {
            val ground = state.ground(side, view.cell).flags
            if (ground has BUILDINGS && (!battle.showsOwnDepotsOnly || ground has if (side == 1) FRENCH else GERMAN)) add(Sign.ENTER)
            return@buildSet
        }
        val isMine = sameSide(side, unit.flags) && !unit.isNeutral
        if (isMine && !unit.hasActed) {
            if (desk.isAttacking(side)) add(Sign.ATTACK) else if (desk.walk == null) add(Sign.MOVE)
        }
        if (unit.flags has Flag.IS_LOADED_INTO && (!battle.showsOwnDepotsOnly || isMine)) add(Sign.ENTER)
    }

    private fun choose(view: View, buttons: Buttons) {
        val allowed = view.allowed
        fun ifAllowed(vararg signs: Sign) = signs.firstOrNull { it in allowed }
        if (buttons.up) {
            ifAllowed(Sign.MOVE, Sign.ATTACK)?.let { view.sign = it }
            if (battle.isAtLimit(view.side)) {
                view.sign = Sign.CURSOR
                desk.tell(view.side, Orders.NO_MOVES_LEFT)
            }
            return
        }
        view.sign = when {
            buttons.down -> Sign.DETAILS
            buttons.left -> ifAllowed(Sign.ENTER, Sign.END)
            buttons.right -> Sign.OVERVIEW
            else -> null
        } ?: Sign.NOTHING
    }

    private fun startMove(view: View, there: Int) {
        val side = view.side
        view.unit = state.front(there)
        val reach = orders.reachOnMap(view.unit, side)
        view.reach = reach
        markReach(view)
        if (reach.cells.size > 1) {
            painter.marks(view)
            desk.mark(there, Kind.CHOSEN, side)
            view.set(Mode.MAP, Step.GOAL, Sign.MOVE)
            desk.effect(0)
        } else {
            painter.withoutMarks(view, Kind.REACH)
            marks.clear(Kind.REACH, side)
            desk.tell(side, Orders.CANNOT_MOVE)
            view.set(Mode.MAP)
            desk.effect(1)
        }
    }

    private fun startAttack(view: View, there: Int) {
        val side = view.side
        val unit = state.units[there]
        val builds = unit.flags2 has TypeFlag.BUILDS_DEPOT
        view.set(Mode.MAP)
        val targets = if (builds && unit.cargo == 0) emptySet() else orders.targetsOf(there, side)
        if (targets.isEmpty()) {
            desk.tell(side, orders.reasonForNoTargets(there))
            return desk.effect(1)
        }
        targets.forEach { marks.set(it, Kind.TARGET, side) }
        view.unit = there
        view.set(Mode.MAP, Step.TARGET, Sign.ATTACK)
        painter.marks(view)
        desk.mark(there, Kind.CHOSEN, side)
        desk.effect(0)
    }

    companion object {
        private const val BUILDINGS = 0x2C0
        private const val FRENCH = 1
        private const val GERMAN = 4

        fun cursorEffect(side: Int) = 4 + side
    }
}
