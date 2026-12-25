package dev.pelotasplus.historyline

import dev.pelotasplus.historyline.computer.Chance
import dev.pelotasplus.historyline.flow.Battle
import dev.pelotasplus.historyline.flow.BattleLoop
import dev.pelotasplus.historyline.flow.Input
import dev.pelotasplus.historyline.flow.Machine
import dev.pelotasplus.historyline.flow.View
import dev.pelotasplus.historyline.flow.View.Mode
import dev.pelotasplus.historyline.flow.View.Sign
import dev.pelotasplus.historyline.flow.View.Step
import dev.pelotasplus.historyline.rules.Flag
import dev.pelotasplus.historyline.rules.LAST_UNIT
import dev.pelotasplus.historyline.rules.Reach
import dev.pelotasplus.historyline.rules.has
import dev.pelotasplus.historyline.rules.sameSide
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/** What no recording shows, with real keys. */
class BattleAtTheKeysTest {
    private class Table(level: Int, computers: List<Boolean> = listOf(false, false)) {
        val battle = Battle(Original.files, settings(level, computers), Chance(1, 281))
        lateinit var loop: BattleLoop
        val machine = Machine(Original.files) {
            loop = BattleLoop(this, Original.files, battle, controls)
            with(loop) {
                begin()
                play()
            }
        }
        val views: List<View> get() = loop.views
        val hexes get() = battle.state.hexes

        init {
            machine.step(emptyList())
        }

        fun wait(steps: Int, vararg inputs: Input) = repeat(steps) { machine.step(if (it == 0) inputs.toList() else emptyList()) }
        fun down(vararg scans: Int) = wait(20, *scans.map { Input.KeyDown(it) }.toTypedArray())
        fun up(vararg scans: Int) = wait(20, *scans.map { Input.KeyUp(it) }.toTypedArray())
        fun tap(scan: Int) {
            wait(4, Input.KeyDown(scan))
            wait(16, Input.KeyUp(scan))
        }

        /** Fire held, a direction, both let go. */
        fun sign(player: Player, direction: Int) {
            down(player.fire)
            down(direction)
            up(player.fire)
            up(direction)
        }

        fun put(side: Int, cell: Int) = views[side].center(hexes, cell)

        fun until(what: String, steps: Int = 4000, test: () -> Boolean) {
            var n = 0
            while (!test()) {
                machine.step(emptyList())
                assertTrue(n++ < steps, "$what does not happen")
            }
        }

        fun half(side: Int) = Part.entries[side].hash(machine.page)
    }

    private enum class Player(val up: Int, val down: Int, val left: Int, val right: Int, val fire: Int) {
        ONE(0x48, 0x50, 0x4B, 0x4D, 0x39), TWO(0x20, 0x2E, 0x2D, 0x2F, 0x38)
    }

    private fun Table.end(player: Player) {
        val side = player.ordinal
        put(side, battle.state.headquarters[side].cell + hexes.width)
        sign(player, player.left)
        assertEquals(Mode.ENDED, views[side].mode)
    }

    @Test
    fun bothAtOnce() {
        val table = Table(48)
        val before = table.views.map { it.cell }
        table.wait(12, Input.KeyDown(Player.ONE.left), Input.KeyDown(Player.TWO.right))
        table.up(Player.ONE.left, Player.TWO.right)
        for (side in 0..1) assertNotEquals(before[side], table.views[side].cell)

        table.end(Player.ONE)
        table.put(1, table.battle.state.headquarters[1].cell + table.hexes.width)
        table.down(Player.TWO.fire)
        table.down(Player.TWO.left)
        table.wait(1, Input.KeyDown(Player.ONE.fire), Input.KeyUp(Player.TWO.fire))
        table.up(Player.ONE.fire, Player.TWO.left)
        assertEquals(listOf(Mode.MAP, Mode.ENDED), table.views.map { it.mode })
        table.tap(F1)
        assertEquals(1, table.battle.attacker)

        table.end(Player.ONE)
        table.down(F1)
        table.until("the end of the turn") { table.battle.attacker == 0 }
    }

    @Test
    fun whenTheKeyboardIsLost() {
        val table = Table(48)
        val state = table.battle.state.parts().map { (_, bytes) -> bytes.toList() }.toList()
        table.down(Player.ONE.fire)
        assertEquals(Mode.SIGNS, table.views[0].mode)
        table.wait(40, Input.LetGo)
        assertEquals(Mode.MAP to Step.FREE, table.views[0].mode to table.views[0].step)
        val cell = table.views[0].cell
        table.wait(100)
        assertEquals(cell, table.views[0].cell)
        assertEquals(state, table.battle.state.parts().map { (_, bytes) -> bytes.toList() }.toList())
    }

    @Test
    fun whenTheKeyboardIsLostWithASignChosen() {
        val table = Table(48)
        table.put(0, table.battle.state.headquarters[0].cell + table.hexes.width)
        table.down(Player.ONE.fire)
        table.down(Player.ONE.left)
        assertEquals(Mode.SIGNS to Sign.END, table.views[0].mode to table.views[0].sign)
        table.wait(40, Input.LetGo)
        assertEquals(Mode.MAP, table.views[0].mode)
    }

    @Test
    fun whenTheKeyboardIsLostInTheListToBuild() {
        val table = Table(1)
        val state = table.battle.state
        val view = table.views[1]
        val factory = state.factories.first { !it.isDead && !it.isNeutral && sameSide(1, it.flags) && it.freeSlots(1) > 0 }
        state.raw[1] = 3000
        table.put(1, factory.cell)
        table.sign(Player.TWO, Player.TWO.left)
        while (factory.inside[1][view.slot] <= LAST_UNIT) table.tap(Player.TWO.down)
        table.sign(Player.TWO, Player.TWO.left)
        assertEquals(Step.LIST, view.step)
        table.down(Player.TWO.fire)
        table.down(Player.TWO.left)
        assertEquals(Step.LIST_SIGNS to Sign.BUILD, view.step to view.sign)
        table.wait(40, Input.LetGo)
        assertEquals(Mode.HOLDER to Step.LIST, view.mode to view.step)
        assertEquals(3000, state.raw[1])
    }

    /** The first unit of the mover with somewhere to go, chosen, sent and on its way. */
    private fun Table.send(): Pair<Int, Int> {
        val side = 0
        val state = battle.state
        val (unit, goal) = state.units.indices.asSequence().filter { n ->
            state.units[n].run { !isDead && !isHeld && !isNeutral && !isLong && this.side == side }
        }.firstNotNullOf { n -> battle.orders.goalsOf(n, side).maxByOrNull { way(n, it) }?.let { n to it }?.takeIf { way(n, it.second) > 3 } }
        put(side, state.units[unit].cell(side))
        sign(Player.ONE, Player.ONE.up)
        assertEquals(Step.GOAL, views[side].step)
        put(side, goal)
        tap(Player.ONE.fire)
        tap(Player.ONE.fire)
        return unit to goal
    }

    private fun Table.way(unit: Int, to: Int): Int {
        val reach: Reach = battle.orders.reachOnMap(unit, 0)
        return battle.orders.way(unit, to, 0, reach).cells.size
    }

    @Test
    fun whileItWalks() {
        val quiet = Table(48)
        val (unit, goal) = quiet.send()
        quiet.until("the arrival") { quiet.battle.state.units[unit].hasActed }

        val busy = Table(48)
        assertEquals(unit to goal, busy.send())
        assertFalse(busy.battle.state.units[unit].hasActed, "It should still walk")
        busy.wait(30, Input.KeyDown(Player.ONE.right))
        busy.up(Player.ONE.right)
        busy.sign(Player.ONE, Player.ONE.down)
        busy.until("the arrival") { busy.battle.state.units[unit].hasActed }
        assertSame(quiet.battle.state, busy.battle.state, "Looking around while a unit walks")
        assertEquals(goal, busy.battle.state.units[unit].cell(0))
    }

    @Test
    fun aTransportDrivesOffWhileTheSignsAreOpen() {
        val table = Table(1)
        val state = table.battle.state
        val unit = state.units.indices.first { n ->
            state.units[n].run { !isDead && !isHeld && !isNeutral && !isLong && side == 0 && flags has Flag.IS_LOADED_INTO } &&
                (table.goalOf(n)?.let { table.way(n, it) } ?: 0) > 3
        }
        val goal = table.goalOf(unit)!!
        val way = table.battle.orders.run { way(unit, goal, 0, reachOnMap(unit, 0)).cells }
        table.put(0, state.units[unit].cell(0))
        table.sign(Player.ONE, Player.ONE.up)
        table.put(0, goal)
        table.tap(Player.ONE.fire)
        table.wait(8, Input.KeyDown(Player.ONE.fire))
        table.wait(1, Input.KeyUp(Player.ONE.fire))
        val hex = way[way.size / 2]
        table.put(0, hex)
        table.until("the transport on its way") { state.maps[0].unit(hex) == unit }
        table.wait(1, Input.KeyDown(Player.ONE.fire), Input.KeyDown(Player.ONE.left))
        table.until("the transport gone on") { state.maps[0].unit(hex) != unit }
        assertEquals(Mode.SIGNS to Sign.ENTER, table.views[0].mode to table.views[0].sign)
        table.up(Player.ONE.fire, Player.ONE.left)
        assertEquals(Mode.MAP, table.views[0].mode)
    }

    private fun Table.goalOf(unit: Int): Int? = battle.orders.goalsOf(unit, 0).maxByOrNull { way(unit, it) }

    @Test
    fun secret() {
        val quiet = Table(48)
        val busy = Table(48)
        busy.send()
        busy.wait(400)
        quiet.until("as many pages") { quiet.machine.flips >= busy.machine.flips }
        assertNotEquals(quiet.half(0), busy.half(0))
        assertEquals(quiet.half(1), busy.half(1))
        assertEquals(Part.RIGHT_LINE.hash(quiet.machine.page), Part.RIGHT_LINE.hash(busy.machine.page))
    }

    private companion object {
        const val F1 = 0x3B
    }
}
