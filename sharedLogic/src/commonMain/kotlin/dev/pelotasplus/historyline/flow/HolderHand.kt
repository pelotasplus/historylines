package dev.pelotasplus.historyline.flow

import dev.pelotasplus.historyline.flow.View.Mode
import dev.pelotasplus.historyline.flow.View.Sign
import dev.pelotasplus.historyline.flow.View.Step
import dev.pelotasplus.historyline.render.Marks
import dev.pelotasplus.historyline.rules.Flag
import dev.pelotasplus.historyline.rules.Holder
import dev.pelotasplus.historyline.rules.HolderFlag
import dev.pelotasplus.historyline.rules.LAST_UNIT
import dev.pelotasplus.historyline.rules.Orders
import dev.pelotasplus.historyline.rules.TypeFlag
import dev.pelotasplus.historyline.rules.has
import dev.pelotasplus.historyline.rules.sameSide

/** In buildings and transports: the seven slots, the signs around them and the list of what can be built. */
internal class HolderHand(private val desk: Desk) {
    private val battle = desk.battle
    private val state = desk.state
    private val orders = battle.orders

    /** Shared by both sides, as only the one that attacks can build. */
    var builds: List<Int> = emptyList()
        private set
    private val isStale = BooleanArray(2)

    fun play(view: View, pad: Controls.Record, buttons: Buttons) {
        if (view.step == Step.OPENING) open(view)
        if (view.step == Step.SLOT) slots(view, buttons)
        if (view.step == Step.SLOT_SIGNS) signs(view, pad, buttons)
        if (view.step == Step.LIST) list(view, buttons)
        if (view.step == Step.LIST_SIGNS) listSigns(view, buttons)
    }

    private fun open(view: View) {
        val holder = view.holder ?: state.holderAt(view.cell, view.side)
        view.holder = holder
        view.sign = Sign.CURSOR
        view.slot = holder.inside[view.side].indexOfFirst { it != NOBODY }.takeIf { it >= 0 } ?: MIDDLE
        view.point(view.slot)
        desk.holders.screen(view, holder)
        if (!holder.isTransport && desk.isAttacking(view.side)) {
            builds = orders.buildList(view.side)
            state.raw[view.side] = state.raw[view.side].coerceAtMost(MOST_RAW)
        }
        desk.effect(0)
        view.step = Step.SLOT
        isStale[view.side] = true
    }

    private fun slots(view: View, buttons: Buttons) {
        if (buttons.fire) {
            view.step = Step.SLOT_SIGNS
            view.allowed = allowed(view)
            return
        }
        val slot = view.slot + direction(buttons)
        if (slot != view.slot && slot in 0 until Holder.SLOTS) {
            view.slot = slot
            view.point(slot)
            isStale[view.side] = true
            desk.effect(MapHand.cursorEffect(view.side))
        }
        if (isStale[view.side]) desk.holders.slot(view, view.holder!!, showsValues = !desk.hasMessage[view.side])
        isStale[view.side] = false
    }

    fun point(view: View, slot: Int) {
        if (slot == view.slot) return
        view.slot = slot
        view.point(slot)
        isStale[view.side] = true
    }

    private fun direction(buttons: Buttons) = if (buttons.up || buttons.left) -1 else if (buttons.down || buttons.right) 1 else 0

    fun allowed(view: View): Set<Sign> = buildSet {
        val side = view.side
        val holder = view.holder!!
        val index = holder.inside[side][view.slot]
        add(Sign.NOTHING)
        if (index > LAST_UNIT) {
            val isMine = holder.flags has HolderFlag.FACTORY && !holder.isNeutral && sameSide(side, holder.flags)
            if (isMine && builds.isNotEmpty() && desk.isAttacking(side)) add(Sign.BUILD)
            return@buildSet
        }
        val unit = state.units[index]
        if (unit.flags has (Flag.CHOSEN or Flag.ACTED) || !sameSide(unit.flags, side) || unit.isNeutral) return@buildSet
        if (!desk.isAttacking(side)) {
            if (desk.walk == null) add(Sign.MOVE)
        } else if (!(unit.flags2 has TypeFlag.MAN_BUILT) && !holder.isTransport) add(Sign.REPAIR)
    }

    private fun signs(view: View, pad: Controls.Record, buttons: Buttons) {
        if (buttons.fire) {
            fun isAllowed(sign: Sign) = sign in view.allowed
            view.sign = when {
                buttons.right -> Sign.NOTHING
                buttons.down && isAllowed(Sign.REPAIR) -> Sign.REPAIR
                buttons.left && isAllowed(Sign.BUILD) -> Sign.BUILD
                battle.isAtLimit(view.side) -> Sign.CURSOR.also { desk.tell(view.side, Orders.NO_MOVES_LEFT) }
                buttons.up && isAllowed(Sign.MOVE) -> Sign.MOVE
                else -> Sign.CURSOR
            }
            return
        }
        act(view, view.sign, pad)
    }

    fun act(view: View, sign: Sign, pad: Controls.Record) {
        view.sign = sign
        when (sign) {
            Sign.MOVE -> takeOut(view)
            Sign.REPAIR -> repair(view)
            Sign.BUILD -> openList(view)
            Sign.NOTHING -> leave(view, pad)
            else -> backToSlots(view)
        }
    }

    private fun backToSlots(view: View) {
        view.step = Step.SLOT
        isStale[view.side] = true
    }

    private fun takeOut(view: View) {
        val side = view.side
        val unit = view.holder!!.inside[side][view.slot]
        val leaving = orders.takeOut(unit, side)
        val cell = leaving.holder.cell
        view.leaving = leaving
        view.unit = unit
        view.reach = leaving.reach
        view.before = view.place
        view.center(state.hexes, cell)
        leaving.reach.cells.forEach { desk.marks.set(it, Marks.Kind.REACH, side) }
        state.units[unit].run { flags = flags or Flag.CHOSEN }
        desk.marks.set(cell, Marks.Kind.CHOSEN, side)
        desk.window(view)
        view.set(Mode.MAP, Step.GOAL, Sign.MOVE)
        desk.effect(0)
    }

    private fun repair(view: View) {
        val answer = orders.repair(view.holder!!.inside[view.side][view.slot], view.side)
        if (answer.isDone) builds = orders.buildList(view.side)
        desk.tell(view.side, answer.text!!)
        view.sign = Sign.CURSOR
        backToSlots(view)
        desk.effect(if (answer.isDone) 0 else 1)
    }

    private fun leave(view: View, pad: Controls.Record) {
        view.holder = null
        view.set(Mode.MAP, Step.FIRE_IS_DOWN)
        view.putCursor(state.hexes)
        desk.forget(view.side)
        pad.isFireUp = false
        desk.window(view)
    }

    // ---- what can be built

    private fun openList(view: View) {
        view.step = Step.LIST
        view.scroll = 0
        view.listSlot = 0
        view.sign = Sign.CURSOR
        isStale[view.side] = true
        view.point(0)
        desk.holders.list(view, builds)
        desk.effect(0)
    }

    private fun list(view: View, buttons: Buttons) {
        if (buttons.fire) {
            view.step = Step.LIST_SIGNS
            return
        }
        val was = view.scroll + view.listSlot
        when (direction(buttons)) {
            -1 -> if (view.listSlot > 0) view.listSlot-- else if (view.scroll > 0) view.scroll--
            1 -> if (view.listSlot < Holder.SLOTS - 1) { if (view.listSlot < builds.size - 1) view.listSlot++ }
            else if (view.scroll < builds.size - Holder.SLOTS) view.scroll++
        }
        if (view.scroll + view.listSlot != was) {
            view.point(view.listSlot)
            isStale[view.side] = true
            desk.effect(MapHand.cursorEffect(view.side))
        }
        if (isStale[view.side]) {
            desk.holders.list(view, builds)
            desk.holders.price(view, builds.getOrNull(view.scroll + view.listSlot))
        }
        isStale[view.side] = false
    }

    private fun listSigns(view: View, buttons: Buttons) {
        if (buttons.fire) {
            view.sign = if (buttons.left) Sign.BUILD else if (buttons.right) Sign.NOTHING else Sign.CURSOR
            return desk.holders.list(view, builds)
        }
        when (view.sign) {
            Sign.BUILD -> buildChosen(view)
            Sign.NOTHING -> leaveList(view)
            else -> view.step = Step.LIST
        }
    }

    /** False if nothing is there. */
    fun pointInList(view: View, listSlot: Int): Boolean {
        if (view.scroll + listSlot !in builds.indices) return false
        view.listSlot = listSlot
        view.point(listSlot)
        isStale[view.side] = true
        return true
    }

    /** By one, -1 or 1; false at the end. */
    fun scrollList(view: View, by: Int): Boolean {
        if (view.scroll + by !in 0..builds.size - Holder.SLOTS) return false
        view.scroll += by
        isStale[view.side] = true
        return true
    }

    fun buildChosen(view: View) {
        orders.build(builds[view.scroll + view.listSlot], state.factories.indexOf(view.holder), view.side, view.slot)?.let(battle.memories::forget)
        builds = orders.buildList(view.side)
        desk.effect(0)
        leaveList(view)
    }

    fun leaveList(view: View) {
        view.sign = Sign.CURSOR
        view.point(view.slot)
        backToSlots(view)
    }

    private companion object {
        const val NOBODY = 0xFF
        const val MIDDLE = 3
        const val MOST_RAW = 10_000
    }
}
