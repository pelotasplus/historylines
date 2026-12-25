package dev.pelotasplus.historyline

import dev.pelotasplus.historyline.rules.BattleState
import dev.pelotasplus.historyline.rules.GroundFlag
import dev.pelotasplus.historyline.rules.LAST_UNIT
import dev.pelotasplus.historyline.rules.Orders
import dev.pelotasplus.historyline.rules.battleState
import dev.pelotasplus.historyline.rules.has
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OrdersTest {
    private fun forEachUnit(check: (BattleState, Orders, Int, Int) -> Unit) {
        for (level in listOf(2, 22, 54)) {
            val state = battleState(Original.files, level)
            val orders = Orders(state, listOf(null, null))
            for ((n, unit) in state.units.withIndex()) {
                if (unit.isDead || unit.isNeutral || unit.isRear) continue
                val before = sha1Of(state.parts())
                check(state, orders, n, unit.side)
                assertEquals(before, sha1Of(state.parts()), "level $level, unit $n")
            }
        }
    }

    @Test
    fun aRefusedMoveChangesNothing() {
        var refused = 0
        forEachUnit { state, orders, n, side ->
            val unit = state.units[n]
            if (unit.isHeld) return@forEachUnit
            val goals = orders.goalsOf(n, side)
            val reach = orders.reachOf(n, side)
            for (cell in (0 until state.hexes.size) - goals.toSet()) {
                val answer = orders.move(n, cell, side)
                assertFalse(answer.isDone)
                val isSilent = cell == unit.cell(side) || unit.isFlying && state.ground(side, cell).flags has GroundFlag.NOT_AIR
                if (cell in reach && !isSilent) assertNotNull(answer.text)
                refused++
            }
        }
        assertTrue(refused > 10_000, "$refused")
    }

    @Test
    fun whoCannotLeaveStaysInside() {
        var asked = 0
        forEachUnit { state, orders, n, side ->
            if (!state.units[n].isHeld) return@forEachUnit
            val here = state.headquarters.plus(state.factories).plus(state.depots).plus(state.cargos).first { !it.isDead && n in it.inside[side] }
            val before = state.maps[side].unit(here.cell)
            for (cell in (0 until state.hexes.size) - orders.goalsOf(n, side).toSet()) {
                assertFalse(orders.leave(n, cell, side).isDone)
                asked++
            }
            // of a building only that nobody stands there is left, in the number the original writes
            if (!here.isTransport) assertTrue(state.maps[side].unit(here.cell) > LAST_UNIT)
            if (!here.isTransport) state.maps[side].setUnit(here.cell, before)
        }
        assertTrue(asked > 1000, "$asked")
    }

    @Test
    fun otherRefusalsChangeNothing() = forEachUnit { state, orders, n, side ->
        if (!state.units[n].isHeld) {
            for (cell in (0 until state.hexes.size) - orders.targetsOf(n, side)) {
                val answer = orders.attack(n, cell, side)
                assertFalse(answer.isDone)
                assertNotNull(answer.text)
            }
        }
        assertEquals(Orders.TOO_POOR, orders.repair(n, side).text)
        state.raw[side] = 1000
        if (state.units[n].men == state.type(state.units[n]).group) assertEquals(Orders.NOT_NEEDED, orders.repair(n, side).text)
        for (type in state.types.indices - orders.buildList(side).toSet()) {
            for (factory in 0 until state.usedFactories) assertNull(orders.build(type, factory, side))
        }
        state.raw[side] = 0
    }
}
