package dev.pelotasplus.historyline

import dev.pelotasplus.historyline.computer.Chance
import dev.pelotasplus.historyline.data.SavedGame
import dev.pelotasplus.historyline.flow.Input
import dev.pelotasplus.historyline.flow.Sound
import dev.pelotasplus.historyline.flow.Storage
import dev.pelotasplus.historyline.flow.View.Mode
import dev.pelotasplus.historyline.flow.View.Sign
import dev.pelotasplus.historyline.flow.View.Step
import dev.pelotasplus.historyline.flow.loaded
import dev.pelotasplus.historyline.render.BattleArt
import dev.pelotasplus.historyline.render.BattlePainter
import dev.pelotasplus.historyline.render.Framebuffer
import dev.pelotasplus.historyline.render.Marks
import dev.pelotasplus.historyline.render.Pen
import dev.pelotasplus.historyline.rules.Flag
import dev.pelotasplus.historyline.rules.LAST_UNIT
import dev.pelotasplus.historyline.rules.Reach
import dev.pelotasplus.historyline.rules.has
import dev.pelotasplus.historyline.rules.sameSide
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What no recording shows, with real keys. */
class BattleAtTheKeysTest {
    @Test
    fun bothAtOnce() {
        val table = Table(48)
        val before = table.views.map { it.cell }
        table.wait(12, Input.KeyDown(Keys.ONE.left), Input.KeyDown(Keys.TWO.right))
        table.up(Keys.ONE.left, Keys.TWO.right)
        for (side in 0..1) assertNotEquals(before[side], table.views[side].cell)

        table.end(Keys.ONE)
        table.put(1, table.battle.state.headquarters[1].cell + table.hexes.width)
        table.down(Keys.TWO.fire)
        table.down(Keys.TWO.left)
        table.wait(1, Input.KeyDown(Keys.ONE.fire), Input.KeyUp(Keys.TWO.fire))
        table.up(Keys.ONE.fire, Keys.TWO.left)
        assertEquals(listOf(Mode.MAP, Mode.ENDED), table.views.map { it.mode })
        table.tap(F1)
        assertEquals(1, table.battle.attacker)

        table.end(Keys.ONE)
        table.down(F1)
        table.until("the end of the turn") { table.battle.attacker == 0 }
    }

    @Test
    fun whenTheKeyboardIsLost() {
        val table = Table(48)
        val state = table.battle.state.parts().map { (_, bytes) -> bytes.toList() }.toList()
        table.down(Keys.ONE.fire)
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
        table.down(Keys.ONE.fire)
        table.down(Keys.ONE.left)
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
        table.sign(Keys.TWO, Keys.TWO.left)
        while (factory.inside[1][view.slot] <= LAST_UNIT) table.tap(Keys.TWO.down)
        table.sign(Keys.TWO, Keys.TWO.left)
        assertEquals(Step.LIST, view.step)
        table.down(Keys.TWO.fire)
        table.down(Keys.TWO.left)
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
        sign(Keys.ONE, Keys.ONE.up)
        assertEquals(Step.GOAL, views[side].step)
        put(side, goal)
        tap(Keys.ONE.fire)
        tap(Keys.ONE.fire)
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
        busy.wait(30, Input.KeyDown(Keys.ONE.right))
        busy.up(Keys.ONE.right)
        busy.sign(Keys.ONE, Keys.ONE.down)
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
        table.sign(Keys.ONE, Keys.ONE.up)
        table.put(0, goal)
        table.tap(Keys.ONE.fire)
        table.wait(8, Input.KeyDown(Keys.ONE.fire))
        table.wait(1, Input.KeyUp(Keys.ONE.fire))
        val hex = way[way.size / 2]
        table.put(0, hex)
        table.until("the transport on its way") { state.maps[0].unit(hex) == unit }
        table.wait(1, Input.KeyDown(Keys.ONE.fire), Input.KeyDown(Keys.ONE.left))
        table.until("the transport gone on") { state.maps[0].unit(hex) != unit }
        assertEquals(Mode.SIGNS to Sign.ENTER, table.views[0].mode to table.views[0].sign)
        table.up(Keys.ONE.fire, Keys.ONE.left)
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

    /** For a single page: then the other side's part of the frame writes over it. */
    private fun Table.assertAnswers(text: Int, scan: Int) {
        val art = BattleArt(Original.files, battle.isWinter)
        val page = Framebuffer()
        page.show(art.screen)
        BattlePainter(art, Pen(page, art.font), battle.state, Marks(hexes.size)).line(0, text)
        val seen = List(40) {
            machine.step(when (it) { 0 -> listOf(Input.KeyDown(scan)); 4 -> listOf(Input.KeyUp(scan)); else -> emptyList() })
            Part.LEFT_LINE.hash(machine.page)
        }
        assertTrue(Part.LEFT_LINE.hash(page) in seen, "text $text")
    }

    @Test
    fun musicAndEffectsAreTurnedOffAndOn() {
        val table = Table(48)
        val cursor = Sound.Effect(4, 11, 220)
        assertEquals(listOf<Sound>(cursor), table.heardOf { table.tap(Keys.ONE.right) })
        assertEquals(listOf<Sound>(Sound.Stop(4)), table.heardOf { table.tap(F2) })
        table.wait(60)
        assertEquals(emptyList(), table.heardOf { table.tap(F3) })
        table.wait(60)
        assertEquals(emptyList(), table.heardOf { table.tap(Keys.ONE.right) })
        table.tap(F3)
        table.wait(60)
        assertEquals(listOf<Sound>(cursor), table.heardOf { table.tap(Keys.ONE.left) })
        table.tap(F3)
        for (player in Keys.entries) table.end(player)
        table.tap(D)
        table.tap(FIVE)
        val loaded = loaded(Original.files, SavedGame.from(table.storage.read("05.DAT"))!!, table.battle.settings, Chance(1, 281))!!
        assertEquals(false to false, loaded.hasMusic to loaded.hasEffects)
        table.wait(60)
        assertEquals(listOf<Sound>(table.battle.music), table.heardOf { table.tap(F2) })
    }

    @Test
    fun aGameIsSaved() {
        val table = Table(48)
        table.end(Keys.ONE)
        table.tap(D)
        table.tap(FIVE)
        assertNull(table.storage.read("05.DAT"), "Only one side is ready")
        table.end(Keys.TWO)
        val flips = table.machine.flips
        table.tap(D)
        table.wait(100)
        table.tap(F1)
        assertEquals(1, table.battle.attacker)
        table.tap(FIVE)
        table.wait(1)
        assertTrue(table.machine.flips > flips)
        assertEquals(listOf("05.DAT"), (0..9).map { "0$it.DAT" }.filter { table.storage.read(it) != null })
        val loaded = loaded(Original.files, SavedGame.from(table.storage.read("05.DAT"))!!, table.battle.settings, Chance(1, 281))!!
        assertSame(table.battle.state, loaded.battle.state, "saved")
        table.down(F1)
        table.until("the end of the turn") { table.battle.attacker == 0 }
    }

    @Test
    fun aGameIsNotSaved() {
        val refused = mutableListOf<String>()
        val storage = object : Storage {
            override fun read(name: String): ByteArray? = null
            override fun write(name: String, bytes: ByteArray, onDone: (Boolean) -> Unit) { refused += name; onDone(false) }
        }
        val table = Table(48, storage = storage)
        for (player in Keys.entries) table.end(player)
        table.tap(D)
        table.assertAnswers(0x5A, ESCAPE)
        assertFalse(table.machine.isOver)
        table.wait(60)
        table.tap(D)
        table.assertAnswers(0x5C, ZERO)
        assertEquals(listOf("00.DAT"), refused)
        table.wait(60)
        table.down(F1)
        table.until("the end of the turn") { table.battle.attacker == 0 }
    }

    private companion object {
        const val F1 = 0x3B
        const val F2 = 0x3C
        const val F3 = 0x3D
        const val D = 0x20
        const val FIVE = 6
        const val ZERO = 0x0B
        const val ESCAPE = 1
    }
}
