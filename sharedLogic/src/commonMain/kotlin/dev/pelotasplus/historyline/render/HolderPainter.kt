package dev.pelotasplus.historyline.render

import dev.pelotasplus.historyline.data.Point
import dev.pelotasplus.historyline.flow.View
import dev.pelotasplus.historyline.rules.BattleState
import dev.pelotasplus.historyline.rules.Flag
import dev.pelotasplus.historyline.rules.Holder
import dev.pelotasplus.historyline.rules.HolderFlag
import dev.pelotasplus.historyline.rules.has
import dev.pelotasplus.historyline.rules.sameSide
import kotlin.math.abs

/** The insides of buildings and transports, and the list of what a factory can build. */
internal class HolderPainter(private val battle: BattlePainter, private val state: BattleState) {
    private val art = battle.art
    private val pen = battle.pen
    private val page = pen.page

    fun screen(view: View, holder: Holder) {
        val side = view.side
        battle.panel(side, BattlePainter.Panel.HOLDER)
        holder.inside[side].forEachIndexed { slot, index ->
            val unit = state.units.getOrNull(index) ?: return@forEachIndexed
            val isGrey = unit.isNeutral || unit.hasActed && sameSide(side, unit.flags)
            val colour = BattleArt.sideColour(if (unit.isNeutral) side else unit.side) + if (isGrey) GREY else 0
            art.hexes.unit(page, unit.type, UP_RIGHT, slotX(side, slot), slotY(slot), colour)
        }
        val (title, y) = when {
            holder.flags has HolderFlag.HEADQUARTERS -> 3 to 0x16
            holder.flags has HolderFlag.FACTORY -> 5 to 0x16
            holder.flags has HolderFlag.DEPOT -> 4 to 0x16
            else -> 6 to 0x1D
        }
        battle.text(view.left + 0x4D, y, title, art.plain)
    }

    /** The unit in the slot of the cursor and what the holder has. [showsValues] is false while a message stands. */
    fun slot(view: View, holder: Holder, showsValues: Boolean) {
        val left = view.left
        val index = holder.inside[view.side][view.slot]
        screen(view, holder)
        pen.fill(art.pictureGround, left + 0x0F, 0x12, left + 0x3E, 0x39)
        val unit = state.units.getOrNull(index)
        val note = when {
            unit == null -> 2
            unit.flags has Flag.BUILT -> 8
            unit.flags has Flag.REPAIRED -> 9
            else -> null
        }
        if (note != null) {
            battle.text(left + if (unit == null) 0x2A else 0x38, if (unit == null) 0x5F else 0x5D, note, art.first)
            battle.emptyLine(view.side)
        } else if (showsValues) {
            battle.values(view.side, left + 0x12, 0x4B, unit!!)
        }
        if (unit != null) art.bigUnit(pen, BattleArt.BigUnitAt.HOLDER, left, state.type(unit))
        if (holder.isTransport) load(view, holder) else store(view, holder)
    }

    private fun store(view: View, holder: Holder) {
        val x = view.left + 0x4D
        battle.text(x, 0x22, 0x25, art.first)
        pen.colour = art.plain
        pen.number(holder.yields[view.side], x + 0x2D, 0x22)
        pen.number(if (holder.isNeutral) 0 else state.raw[holder.flags and Flag.SIDE_1], x + 0x2D, 0x28)
    }

    private fun load(view: View, holder: Holder) {
        val x = view.left + 0x7A
        pen.colour = art.second
        pen.number(holder.units(view.side).sumOf { state.type(state.units[it]).weight } and 0xFF, x, 0x1D)
        pen.number(state.type(state.units[holder.unit]).room, x, 0x23)
    }

    /** Over the building. */
    fun list(view: View, types: List<Int>) {
        for (slot in 0 until Holder.SLOTS) {
            val x = slotX(view.side, slot)
            page.draw(art.cursors[EMPTY], x, slotY(slot), 0xF4)
            val type = types.getOrNull(view.scroll + slot) ?: continue
            art.hexes.unit(page, type, UP_RIGHT, x, slotY(slot), BattleArt.sideColour(view.side))
        }
    }

    fun price(view: View, type: Int?) {
        val left = view.left
        pen.fill(0x42, left + 0x0F, 0x12, left + 0x3E, 0x3A)
        if (type == null) return
        val x = left + 0x12
        pen.fill(0xFF, x, 0x4C, x + 0x72, 0x78)
        pen.fill(0xFF, x, 0x40, x + 0x72, 0x46)
        battle.text(x + 0x12, 0x5C, 7, art.first)
        pen.colour = art.plain
        pen.number(state.types[type].price, x + 0x34, 0x6A)
        art.bigUnit(pen, BattleArt.BigUnitAt.HOLDER, left, state.types[type])
    }

    /** The nearest one; null if there is none under it. */
    fun slotAt(side: Int, at: Point): Int? = (0 until Holder.SLOTS)
        .filter { at.x - slotX(side, it) in 0 until BattleMap.SIZE && at.y - slotY(it) in 0 until BattleMap.SIZE }
        .minByOrNull { abs(at.x - slotX(side, it) - BattleMap.SIZE / 2) }

    private fun slotX(side: Int, slot: Int) = 160 * side + View.SLOT_X + View.SLOT_WIDTH * slot
    private fun slotY(slot: Int) = View.SLOT_Y - View.SLOT_LIFT * (slot and 1)

    private companion object {
        const val UP_RIGHT = 1
        const val GREY = 0x90
        const val EMPTY = 12
    }
}
