package dev.pelotasplus.historyline.flow

import dev.pelotasplus.historyline.data.Point
import dev.pelotasplus.historyline.flow.View.Mode
import dev.pelotasplus.historyline.flow.View.Sign
import dev.pelotasplus.historyline.flow.View.Step
import dev.pelotasplus.historyline.render.Marks.Kind
import dev.pelotasplus.historyline.rules.LAST_UNIT
import dev.pelotasplus.historyline.rules.Orders

/** Gives the orders of a person who clicks, see [MouseStyle], and shows a ring of signs for what a click alone cannot say. */
internal class PointerHand(private val desk: Desk, private val map: MapHand, private val holders: HolderHand) {
    private class Half {
        /** Those that can be clicked; null while the ring is closed. */
        var ring: Set<Sign>? = null

        /** For how many frames the hand has been at an edge. */
        var atEdge = 0

        /** The place in the list to build that a second click builds. */
        var chosen: Int? = null
        var rests = false
    }

    private val battle = desk.battle
    private val state = desk.state
    private val painter = desk.painter
    private val halves = List(2) { Half() }

    fun isOpen(side: Int) = halves[side].ring != null

    /** A message would be overwritten by the building in this frame. */
    fun rests(side: Int) = halves[side].rests

    /** One frame of a side. Gives back the click if it is meant for another mode than those of this hand. */
    fun play(view: View, pad: Controls.Record, buttons: Buttons, hand: Point?, hasMoved: Boolean, click: Click?): Click? {
        val half = halves[view.side]
        half.rests = false
        if (buttons.bits != 0) {
            close(view)
            half.chosen = null
        }
        val here = hand?.takeIf { it.x / View.HALF == view.side }
        when (view.mode) {
            Mode.MAP -> if (half.ring != null) ring(view, here, click) else onMap(view, here, hasMoved, click)
            Mode.HOLDER -> inHolder(view, pad, here, hasMoved, click)
            Mode.SIGNS -> Unit
            else -> return click
        }
        return null
    }

    fun forget(view: View) {
        close(view)
        with(halves[view.side]) {
            atEdge = 0
            chosen = null
            rests = false
        }
    }

    // ---- the map

    private fun onMap(view: View, hand: Point?, hasMoved: Boolean, click: Click?) {
        if (hasMoved && hand != null) point(view, hand)
        val columns = hand?.let { across(view, it) } ?: 0
        val rows = hand?.let(::along) ?: 0
        val isScrolling = isDue(view, isAtEdge = columns != 0 || rows != 0)
        if (isScrolling && click == null) map.scroll(view, columns, rows)
        if (click == null) return
        val isOnHex = point(view, click.at)
        when {
            click.isRight -> if (view.isChoosing) map.cancel(view) else if (isOnHex) open(view)
            isOnHex -> choose(view)
        }
    }

    private fun point(view: View, at: Point): Boolean {
        val (column, row) = painter.hexAt(view, at) ?: return false
        if (column != view.column || row != view.row) map.point(view, column, row)
        return true
    }

    private fun across(view: View, hand: Point) = when (hand.x - view.left) {
        in if (view.side == 0) 0 until OUTER else 0 until INNER -> -1
        in if (view.side == 0) View.HALF - INNER until View.HALF else View.HALF - OUTER until View.HALF -> 1
        else -> 0
    }

    private fun along(hand: Point) = if (hand.y < OUTER) -1 else if (hand.y >= BOTTOM - OUTER) 1 else 0

    /** Not at once: the hand may only be on its way to the other half. */
    private fun isDue(view: View, isAtEdge: Boolean): Boolean {
        val half = halves[view.side]
        half.atEdge = if (isAtEdge) half.atEdge + 1 else 0
        return half.atEdge >= FIRST_SCROLL && (half.atEdge - FIRST_SCROLL) % NEXT_SCROLL == 0
    }

    private fun choose(view: View) {
        fun isMarked(kind: Kind) = desk.marks.has(view.cell, kind, view.side)
        val isItself = view.isChoosing && desk.halves(view.unit).any { state.units[it].cell(view.side) == view.cell }
        when (view.step) {
            Step.GOAL, Step.GOAL_REFUSED -> {
                view.step = Step.GOAL
                if (isItself || !isMarked(Kind.REACH)) chooseOther(view) else if (!map.chooseGoal(view)) desk.effect(1)
            }
            Step.WAY, Step.WAY_REFUSED -> {
                view.step = Step.WAY
                if (view.cell == view.way!!.cells.first()) map.confirm(view)
                else if (isItself || view.cell !in view.reach!!) chooseOther(view)
                else if (!map.chooseAnotherGoal(view)) desk.effect(1)
            }
            Step.TARGET, Step.TARGET_REFUSED -> {
                view.step = Step.TARGET
                if (!isMarked(Kind.TARGET)) chooseOther(view) else if (!map.chooseTarget(view)) desk.effect(1)
            }
            else -> start(view)
        }
    }

    /** Gives the choice up, for another unit if one is there. */
    private fun chooseOther(view: View) {
        val before = view.unit
        val wasInside = view.leaving != null
        map.cancel(view)
        val there = state.maps[view.side].unit(view.cell)
        if (!wasInside && there <= LAST_UNIT && state.front(there) != state.front(before)) start(view)
    }

    private fun start(view: View) {
        val allowed = map.allowed(view)
        val order = listOf(Sign.MOVE, Sign.ATTACK).firstOrNull { it in allowed }
        val isEmpty = state.maps[view.side].unit(view.cell) > LAST_UNIT
        when {
            order != null && battle.isAtLimit(view.side) -> desk.tell(view.side, Orders.NO_MOVES_LEFT)
            order != null -> act(view, order)
            isEmpty && Sign.ENTER in allowed -> act(view, Sign.ENTER)
        }
    }

    private fun act(view: View, sign: Sign) {
        desk.silence(view.side)
        map.act(view, sign)
    }

    // ---- the ring

    private fun open(view: View) {
        halves[view.side].ring = map.allowed(view).intersect(NAMES.keys)
        halves[view.side].atEdge = 0
        desk.silence(view.side)
    }

    fun close(view: View) {
        if (!isOpen(view.side)) return
        halves[view.side].ring = null
        desk.window(view)
        if (!desk.hasMessage[view.side]) painter.emptyLine(view.side)
    }

    private fun ring(view: View, hand: Point?, click: Click?) {
        if (click != null) {
            val sign = if (click.isRight) null else signAt(view, click.at)
            close(view)
            // A transport may have driven on since the ring was opened.
            if (sign != null && sign in map.allowed(view)) act(view, sign)
            return
        }
        if (desk.hasMessage[view.side]) return
        val names = hand?.let { signAt(view, it) }?.let(NAMES::getValue)
        if (names == null) painter.emptyLine(view.side)
        else painter.line(view.side, (if (painter.art.isEnglish) names.second else names.first).encodeToByteArray())
    }

    /** Around the hex of the cursor, but wholly in the window. */
    private fun placeOf(view: View, sign: Sign): Pair<Int, Int> {
        val column = view.column.coerceIn(1, View.COLUMNS - 2)
        val row = view.row.coerceIn(1, View.ROWS - 2)
        val beside = row - 1 + (column and 1)
        return when (sign) {
            Sign.OVERVIEW -> column to row - 1
            Sign.END -> column to row + 1
            Sign.DETAILS -> column + 1 to beside
            else -> column - 1 to beside
        }
    }

    private fun signAt(view: View, at: Point): Sign? =
        painter.hexAt(view, at)?.let { place -> halves[view.side].ring!!.firstOrNull { placeOf(view, it) == place } }

    fun draw(view: View) {
        for (sign in halves[view.side].ring ?: return) {
            val (column, row) = placeOf(view, sign)
            painter.sign(sign, painter.hexPlace(view, column, row))
        }
    }

    // ---- buildings and transports

    private fun inHolder(view: View, pad: Controls.Record, hand: Point?, hasMoved: Boolean, click: Click?) {
        val slot = (click?.at ?: hand.takeIf { hasMoved })?.let { desk.holders.slotAt(view.side, it) }
        when (view.step) {
            Step.SLOT -> {
                if (slot != null) holders.point(view, slot)
                if (click?.isRight == true) holders.act(view, Sign.NOTHING, pad)
                else if (click != null && slot != null) atSlot(view, pad)
            }
            Step.LIST -> {
                if (click?.isRight == true) holders.leaveList(view)
                else if (click != null && slot != null) inList(view, slot)
                else scrollList(view, hand)
            }
            else -> Unit
        }
    }

    private fun atSlot(view: View, pad: Controls.Record) {
        val half = halves[view.side]
        val sign = holders.allowed(view).firstOrNull { it != Sign.NOTHING } ?: return
        if (sign == Sign.MOVE && battle.isAtLimit(view.side)) return desk.tell(view.side, Orders.NO_MOVES_LEFT)
        half.chosen = null
        half.rests = sign == Sign.REPAIR
        holders.act(view, sign, pad)
    }

    private fun inList(view: View, slot: Int) {
        val half = halves[view.side]
        val item = view.scroll + slot
        if (item == half.chosen) {
            half.chosen = null
            half.rests = true
            holders.buildChosen(view)
        } else if (holders.pointInList(view, slot)) {
            half.chosen = item
            desk.effect(MapHand.cursorEffect(view.side))
        }
    }

    private fun scrollList(view: View, hand: Point?) {
        val by = if (hand == null || hand.y !in LIST_ROWS) 0 else when (hand.x - view.left) {
            in 0 until View.SLOT_X -> -1
            in RIGHT_OF_LIST until View.HALF -> 1
            else -> 0
        }
        if (isDue(view, isAtEdge = by != 0) && holders.scrollList(view, by)) halves[view.side].chosen = null
    }

    private companion object {
        val NAMES = mapOf(
            Sign.OVERVIEW to ("KARTE" to "MAP"),
            Sign.DETAILS to ("INFORMATION" to "INFORMATION"),
            Sign.END to ("PHASE BEENDEN" to "END THE PHASE"),
            Sign.ENTER to ("BETRETEN" to "ENTER"),
        )

        /** Pixels at the rim of the screen and beside its middle where the map scrolls. */
        const val OUTER = 2
        const val INNER = 4
        const val BOTTOM = 200
        const val FIRST_SCROLL = 3
        const val NEXT_SCROLL = 2
        val LIST_ROWS = View.SLOT_Y - View.SLOT_LIFT..View.SLOT_Y + 23
        const val RIGHT_OF_LIST = 139
    }
}
