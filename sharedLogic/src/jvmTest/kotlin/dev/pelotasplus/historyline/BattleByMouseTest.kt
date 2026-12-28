package dev.pelotasplus.historyline

import dev.pelotasplus.historyline.computer.Chance
import dev.pelotasplus.historyline.data.GameFiles
import dev.pelotasplus.historyline.data.Language
import dev.pelotasplus.historyline.data.SavedGame
import dev.pelotasplus.historyline.data.Speech
import dev.pelotasplus.historyline.flow.Input
import dev.pelotasplus.historyline.flow.Machine
import dev.pelotasplus.historyline.flow.MouseStyle
import dev.pelotasplus.historyline.flow.Sound
import dev.pelotasplus.historyline.flow.View
import dev.pelotasplus.historyline.flow.View.Mode
import dev.pelotasplus.historyline.flow.View.Sign
import dev.pelotasplus.historyline.flow.View.Step
import dev.pelotasplus.historyline.flow.loaded
import dev.pelotasplus.historyline.flow.play
import dev.pelotasplus.historyline.render.BattleArt
import dev.pelotasplus.historyline.render.BattlePainter
import dev.pelotasplus.historyline.render.Framebuffer
import dev.pelotasplus.historyline.render.Marks
import dev.pelotasplus.historyline.render.Marks.Kind
import dev.pelotasplus.historyline.render.MenuPainter
import dev.pelotasplus.historyline.render.Pen
import dev.pelotasplus.historyline.rules.Flag
import dev.pelotasplus.historyline.rules.Holder
import dev.pelotasplus.historyline.rules.LAST_UNIT
import dev.pelotasplus.historyline.rules.Orders
import dev.pelotasplus.historyline.rules.has
import dev.pelotasplus.historyline.rules.sameSide
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Orders given by clicks, see MouseStyle. */
class BattleByMouseTest {
    private fun table(level: Int = 48, computers: List<Boolean> = listOf(false, false), attacker: Int = 1, files: GameFiles = Original.files) =
        Table(level, computers, attacker = attacker, mouse = MouseStyle(isPointing = true), files = files)

    private val Table.state get() = battle.state
    private fun Table.cellOf(unit: Int, side: Int = 0) = state.units[unit].cell(side)
    private fun Table.now() = state.parts().map { (name, bytes) -> name to bytes.toList() }.toList()
    private fun Table.marked(kind: Kind, side: Int = 0) = (0 until hexes.size).filter { loop.marks.has(it, kind, side) }
    private fun Table.at(side: Int = 0) = views[side].mode to views[side].step

    /** Those on the map with somewhere to go. */
    private fun Table.movers(side: Int = 0) = state.units.indices.filter { n ->
        state.units[n].run { !isDead && !isHeld && !isNeutral && !isLong && this.side == side } && battle.orders.goalsOf(n, side).isNotEmpty()
    }

    /** The farthest goal that can be reached. */
    private fun Table.goalOf(unit: Int, side: Int = 0) = goalsOf(unit, side).last()

    private fun Table.goalsOf(unit: Int, side: Int = 0): List<Int> = battle.orders.run {
        val reach = reachOnMap(unit, side)
        goalsOf(unit, side).filter { way(unit, it, side, reach).cells.isNotEmpty() }.sortedBy { way(unit, it, side, reach).cells.size }
    }

    private fun Table.arrived(unit: Int) = until("the arrival") { state.units[unit].hasActed }

    private fun Table.assertNothingChosen(side: Int = 0) {
        assertEquals(emptyList(), Kind.entries.filter { it != Kind.ACTED }.flatMap { marked(it, side) })
        assertTrue(state.units.none { !it.isDead && it.flags has Flag.CHOSEN })
        assertEquals(Mode.MAP to Step.FREE, at(side))
    }

    @Test
    fun theCursorFollowsTheHand() {
        val table = table()
        val view = table.views[0]
        val cell = view.corner + 2 * table.hexes.width + 3
        assertEquals(emptyList(), table.heardOf { table.point(0, cell) })
        assertEquals(cell, view.cell)
        table.tap(Keys.ONE.right)
        val next = view.cell
        assertNotEquals(cell, next)
        table.wait(40)
        assertEquals(next, view.cell)
    }

    @Test
    fun theCursorLeavesNothingBehind() {
        val table = table()
        val view = table.views[0]
        fun places(): Set<Int> = (0 until 320 * 187).filter { it % 320 < 160 && table.machine.page.pixels[it].toInt() and 0xFF in 0xD0..0xDF }.toSet()
        fun cursors(at: Int): Set<Int> {
            val place = table.placeOf(0, at)
            table.handAt(place.x, place.y)
            return places().filter { it % 320 !in place.x - 12 until place.x + 12 || it / 320 !in place.y - 12 until place.y + 12 }.toSet()
        }
        val cells = listOf(2 to 1, 3 to 1, 5 to 4, 4 to 3, 6 to 2).map { (column, row) -> view.corner + row * table.hexes.width + column }
        val beside = cells.map(::cursors)
        assertTrue(places().size > beside.last().size, "The cursor is seen")
        assertEquals(1, beside.map { it.size }.distinct().size, "${beside.map { it.size }}")
    }

    /** Its picture is made for the colours of the menu. */
    @Test
    fun theHandLooksAsInTheMenu() {
        val table = table()
        table.handAt(100, 100)
        val hand = MenuPainter(Original.files).run { pointer to palette.argb() }
        val colours = table.loop.palette.argb()
        val (picture, inTheMenu) = hand
        val differences = picture.pixels.indices.filter { picture.pixels[it] != picture.key.toByte() }.map {
            val at = 320 * (100 + picture.y + it / picture.width) + 100 + picture.x + it % picture.width
            val (ours, theirs) = colours[table.machine.shown.pixels[at].toInt() and 0xFF] to inTheMenu[picture.pixels[it].toInt() and 0xFF]
            listOf(16, 8, 0).maxOf { shift -> abs((ours shr shift and 0xFF) - (theirs shr shift and 0xFF)) }
        }
        assertTrue(differences.isNotEmpty() && differences.average() < 16, "${differences.average()}")
    }

    @Test
    fun aUnitIsMoved() {
        val table = table()
        val unit = table.movers().first()
        val goal = table.goalOf(unit)
        table.click(0, table.cellOf(unit))
        assertEquals(Mode.MAP to Step.GOAL, table.at())
        assertEquals(table.battle.orders.reachOnMap(unit, 0).cells.toSet(), table.marked(Kind.REACH).toSet())
        table.click(0, goal)
        assertEquals(Mode.MAP to Step.WAY, table.at())
        table.click(0, goal)
        table.arrived(unit)
        assertEquals(goal, table.cellOf(unit))
        table.assertNothingChosen()
    }

    /** Lets both keys go at once, else the cursor goes on. */
    private fun Table.chooseUp() {
        down(Keys.ONE.fire)
        down(Keys.ONE.up)
        up(Keys.ONE.fire, Keys.ONE.up)
    }

    /** Places in the left window. */
    private fun differences(one: Table, other: Table): List<Pair<Int, Int>> = (0 until 320 * 187)
        .filter { it % 320 < 160 && one.machine.page.pixels[it] != other.machine.page.pixels[it] }.map { it % 320 to it / 320 }

    @Test
    fun aChoiceLooksAsWithKeys() {
        for (attacker in 0..1) {
            val (keys, clicks) = listOf(Table(48, attacker = attacker), table(attacker = attacker))
            val unit = if (attacker == 1) keys.movers().first() else keys.state.units.indices.first { keys.battle.orders.canAttack(keys, it) }
            for (table in listOf(keys, clicks)) table.put(0, table.cellOf(unit))
            keys.chooseUp()
            clicks.click(0, clicks.cellOf(unit))
            assertEquals(keys.at(), clicks.at())
            assertEquals(emptyList(), differences(keys, clicks), "attacker $attacker")
        }
    }

    @Test
    fun aUnitTakenOutLooksAsWithKeys() {
        val (keys, clicks) = listOf(Table(3), table(level = 3))
        val (slot, _) = keys.guest()
        val headquarters = keys.state.headquarters[0]
        for (table in listOf(keys, clicks)) table.put(0, headquarters.cell)
        keys.sign(Keys.ONE, Keys.ONE.left)
        while (keys.views[0].slot != slot) keys.tap(Keys.ONE.down)
        keys.chooseUp()
        clicks.enter(0, headquarters)
        clicks.clickSlot(0, slot)
        assertEquals(Mode.MAP to Step.GOAL, keys.at())
        assertEquals(keys.at(), clicks.at())
        assertEquals(emptyList(), differences(keys, clicks))
    }

    @Test
    fun aDoubleClickGoesOnce() {
        val table = table()
        val unit = table.movers().first()
        val goal = table.goalOf(unit)
        table.click(0, table.cellOf(unit))
        val place = table.placeOf(0, goal)
        repeat(2) {
            table.wait(1, Input.Pointer(place.x, place.y), Input.Button(false, true))
            table.wait(1, Input.Button(false, false))
        }
        table.arrived(unit)
        assertEquals(goal, table.cellOf(unit))
        assertEquals(listOf(unit), table.state.units.indices.filter { table.state.units[it].hasActed })
        table.wait(20)
        table.assertNothingChosen()
    }

    @Test
    fun anotherGoal() {
        val table = table()
        val unit = table.movers().first { table.goalsOf(it).size > 1 }
        val goals = table.goalsOf(unit)
        table.click(0, table.cellOf(unit))
        table.click(0, goals.last())
        table.click(0, goals.first())
        assertEquals(Mode.MAP to Step.WAY, table.at())
        assertEquals(goals.first(), table.views[0].way!!.cells.first())
        table.click(0, goals.first())
        table.arrived(unit)
        assertEquals(goals.first(), table.cellOf(unit))
    }

    @Test
    fun aChoiceIsGivenUp() {
        for (attacker in 0..1) for (steps in 1..2 - (1 - attacker)) for (way in 0..2) {
            val table = table(attacker = attacker)
            val before = table.now()
            val orders = table.battle.orders
            val unit = if (attacker == 1) table.movers().first() else table.state.units.indices.first { orders.canAttack(table, it) }
            val near = if (attacker == 1) table.battle.orders.reachOnMap(unit, 0).cells else orders.targetsOf(unit, 0).toList()
            table.click(0, table.cellOf(unit))
            if (steps == 2) table.click(0, table.goalOf(unit))
            assertEquals(Mode.MAP to if (attacker == 0) Step.TARGET else if (steps == 2) Step.WAY else Step.GOAL, table.at())
            when (way) {
                0 -> table.click(0, table.cellOf(unit), isRight = true)
                1 -> table.click(0, table.cellOf(unit))
                else -> table.click(0, table.emptyCells().first { it !in near })
            }
            table.assertNothingChosen()
            assertEquals(before, table.now(), "$attacker, $steps, $way")
        }
    }

    private fun Orders.canAttack(table: Table, unit: Int) =
        table.state.units[unit].run { !isDead && !isHeld && !isNeutral && !isRear && side == 0 } && targetsOf(unit, 0).isNotEmpty()

    /** In the window, without a unit or a building. */
    private fun Table.emptyCells(side: Int = 0) = (0 until 63)
        .map { views[side].corner + it / 9 * hexes.width + it % 9 }
        .filter { cell -> state.maps[side].unit(cell) == 0xFF && state.ground(side, cell).flags and 0x2C0 == 0 }

    @Test
    fun anotherUnitIsChosen() {
        val table = table()
        val (first, second) = table.movers().let { movers ->
            movers.firstNotNullOf { a -> movers.firstOrNull { b -> a != b && table.cellOf(b) !in table.battle.orders.reachOnMap(a, 0) }?.let { a to it } }
        }
        table.click(0, table.cellOf(first))
        table.click(0, table.cellOf(second))
        assertEquals(Mode.MAP to Step.GOAL, table.at())
        assertEquals(second, table.views[0].unit)
        assertEquals(listOf(second), table.state.units.indices.filter { table.state.units[it].flags has Flag.CHOSEN && !table.state.units[it].isDead })
    }

    @Test
    fun aRefusedGoalKeepsTheChoice() {
        val table = table()
        val orders = table.battle.orders
        val (unit, refused) = table.movers().firstNotNullOf { n ->
            val reach = orders.reachOnMap(n, 0)
            reach.cells.firstOrNull { it != table.cellOf(n) && orders.way(n, it, 0, reach).refusal != null }?.let { n to it }
        }
        table.click(0, table.cellOf(unit))
        table.click(0, refused)
        assertEquals(Mode.MAP to Step.GOAL, table.at())
        table.click(0, table.goalOf(unit))
        assertEquals(Mode.MAP to Step.WAY, table.at())
    }

    @Test
    fun aTargetIsAttacked() {
        val (table, other) = List(2) { table(attacker = 0) }
        val unit = table.state.units.indices.first { table.battle.orders.canAttack(table, it) }
        val target = table.battle.orders.targetsOf(unit, 0).first()
        table.click(0, table.cellOf(unit))
        assertEquals(Mode.MAP to Step.TARGET, table.at())
        assertEquals(table.battle.orders.targetsOf(unit, 0), table.marked(Kind.TARGET).toSet())
        table.click(0, target)
        table.assertNothingChosen()
        assertTrue(other.battle.orders.attack(unit, target, 0).isDone)
        assertEquals(other.state.units[unit].target, table.state.units[unit].target)
        assertEquals(other.state.attackers[0].toList(), table.state.attackers[0].toList())
    }

    @Test
    fun nothingToClick() {
        val table = table()
        val unit = table.movers().first()
        table.click(0, table.cellOf(unit))
        repeat(2) { table.click(0, table.goalOf(unit)) }
        table.arrived(unit)
        table.wait(20)
        val before = table.now()
        table.click(0, table.cellOf(unit))
        table.assertNothingChosen()
        table.click(0, table.emptyCells().first())
        table.assertNothingChosen()
        val enemy = table.state.units.indices.first { n -> table.state.units[n].run { !isDead && !isHeld && !isNeutral && side == 1 } }
        table.click(0, table.cellOf(enemy))
        table.assertNothingChosen()
        assertEquals(before, table.now())
    }

    @Test
    fun theOtherHalfIsNotTouched() {
        val people = table(attacker = 0)
        val unit = people.movers(1).first()
        people.click(1, people.cellOf(unit, 1))
        assertEquals(Mode.MAP to Step.GOAL, people.at(1))
        assertEquals(Mode.MAP to Step.FREE, people.at(0))

        val (clicked, quiet) = List(2) { table(computers = listOf(false, true), attacker = 0) }
        val place = people.placeOf(1, people.cellOf(unit, 1))
        clicked.clickAt(place.x, place.y)
        clicked.clickAt(place.x, place.y, isRight = true)
        quiet.wait(34)
        assertEquals(quiet.now(), clicked.now())
        assertEquals(quiet.half(1), clicked.half(1))
    }

    @Test
    fun sameOrdersSameState() {
        for (attacker in 0..1) {
            val (keys, clicks) = listOf(Table(48, attacker = attacker), table(attacker = attacker))
            val orders = keys.battle.orders
            val unit = if (attacker == 1) keys.movers().first() else keys.state.units.indices.first { orders.canAttack(keys, it) }
            val to = if (attacker == 1) keys.goalOf(unit) else orders.targetsOf(unit, 0).first()
            keys.put(0, keys.cellOf(unit))
            keys.sign(Keys.ONE, Keys.ONE.up)
            keys.put(0, to)
            repeat(2 - (1 - attacker)) { keys.tap(Keys.ONE.fire) }
            clicks.click(0, clicks.cellOf(unit))
            repeat(2 - (1 - attacker)) { clicks.click(0, to) }
            if (attacker == 1) listOf(keys, clicks).forEach { it.arrived(unit) }
            assertSame(keys.state, clicks.state, "clicks")
            assertTrue(clicks.state.attackers[0].isNotEmpty())
        }
    }

    // ---- the ring

    private fun Table.openRing(cell: Int, side: Int = 0) {
        put(side, cell)
        click(side, cell, isRight = true)
        assertTrue(loop.pointer.isOpen(side))
    }

    private fun Table.placeOf(sign: Sign, side: Int = 0): Int {
        val way = when (sign) { Sign.OVERVIEW -> 0; Sign.DETAILS -> 1; Sign.END -> 3; else -> 5 }
        return hexes.neighbours(views[side].cell)[way]!!
    }

    private fun Table.choose(sign: Sign, side: Int = 0, cell: Int = middle(side)) {
        openRing(cell, side)
        click(side, placeOf(sign, side))
    }

    /** Empty ground with room for the ring. */
    private fun Table.middle(side: Int = 0): Int {
        put(side, state.headquarters[side].cell)
        return emptyCells(side).first { hexes.column(it) - hexes.column(views[side].corner) in 2..6 && hexes.row(it) - hexes.row(views[side].corner) in 2..4 }
    }

    private fun Table.building(side: Int = 0) = state.headquarters[side].cell

    @Test
    fun theRingShowsWhatIsAllowed() {
        for ((sign, mode) in listOf(Sign.OVERVIEW to Mode.OVERVIEW, Sign.DETAILS to Mode.DETAILS, Sign.END to Mode.ENDED, Sign.ENTER to Mode.HOLDER)) {
            val table = table()
            table.choose(sign, cell = if (sign == Sign.ENTER) table.building() else table.middle())
            assertEquals(mode, table.views[0].mode)
        }
        val table = table()
        table.choose(Sign.ENTER)
        assertEquals(Mode.MAP, table.views[0].mode, "Nothing to enter")

        val unit = table.movers().first()
        table.click(0, table.cellOf(unit))
        repeat(2) { table.click(0, table.goalOf(unit)) }
        table.choose(Sign.END)
        assertEquals(Mode.MAP, table.views[0].mode, "A unit still walks")
    }

    @Test
    fun theRingCloses() {
        val table = table()
        val cell = table.middle()

        /** Pictures of units reach over the hexes beside them, so it matters what was drawn last. */
        fun half(): String {
            table.point(0, cell - 1)
            table.point(0, cell)
            return table.half(0)
        }
        table.point(0, cell)
        table.sign(Keys.ONE, Keys.ONE.down)
        table.tap(Keys.ONE.fire)
        table.tap(Keys.ONE.right)
        val before = half()
        val closings = listOf<() -> Unit>(
            { table.tap(Keys.ONE.right) },
            {
                table.click(0, cell, isRight = true)
                table.tap(Keys.ONE.right)
            },
            {
                table.click(0, table.hexes.neighbours(table.placeOf(Sign.END))[3]!!)
                table.point(0, cell)
                table.tap(Keys.ONE.right)
            },
        )
        for (close in closings) {
            table.click(0, cell, isRight = true)
            assertNotEquals(before, table.half(0))
            close()
            assertFalse(table.loop.pointer.isOpen(0))
            assertEquals(before, half())
        }
    }

    @Test
    fun theRingStaysInTheWindow() {
        for ((column, row) in listOf(0 to 0, 8 to 0, 0 to 6, 8 to 6, 1 to 0, 0 to 3, 4 to 6, 7 to 6)) {
            val modes = mutableSetOf<Mode>()
            for (n in 0 until 63) {
                val table = table()
                table.put(0, table.middle())
                val corner = table.views[0].corner
                table.click(0, corner + row * table.hexes.width + column, isRight = true)
                table.click(0, corner + n / 9 * table.hexes.width + n % 9)
                if (table.views[0].mode != Mode.MAP) assertTrue(modes.add(table.views[0].mode))
            }
            assertEquals(setOf(Mode.OVERVIEW, Mode.DETAILS, Mode.ENDED), modes - Mode.HOLDER, "$column, $row")
        }
    }

    @Test
    fun theRingNamesItsSigns() {
        val names = mapOf(
            Language.GERMAN to listOf("KARTE", "INFORMATION", "PHASE BEENDEN", "BETRETEN"),
            Language.ENGLISH to listOf("MAP", "INFORMATION", "END THE PHASE", "ENTER"),
        )
        for ((language, words) in names) {
            val files = Original.files.speaking(Speech(language))
            val table = table(files = files)
            table.openRing(table.building())
            for ((sign, word) in listOf(Sign.OVERVIEW, Sign.DETAILS, Sign.END, Sign.ENTER).zip(words)) {
                table.point(0, table.placeOf(sign))
                assertEquals(lineWith(word), Part.LEFT_LINE.hash(table.machine.page), word)
                assertTrue(2 * Pen.half(word.encodeToByteArray()) <= 143)
            }
            table.point(0, table.views[0].cell)
            assertNotEquals(lineWith(words.last()), Part.LEFT_LINE.hash(table.machine.page))
        }
    }

    private fun Table.lineWith(word: String): String {
        val art = BattleArt(Original.files, battle.isWinter)
        val page = Framebuffer().apply { show(art.screen) }
        BattlePainter(art, Pen(page, art.font), state, Marks(hexes.size)).line(0, word.encodeToByteArray())
        return Part.LEFT_LINE.hash(page)
    }

    private fun lineWith(word: String) = Table(48).lineWith(word)

    @Test
    fun aNameOutlastsTheLine() {
        val table = table()
        val unit = table.movers().first()
        table.point(0, table.cellOf(unit))
        table.openRing(table.building())
        table.handAt(0, 100)
        table.point(0, table.placeOf(Sign.ENTER))
        repeat(40) {
            table.wait(4)
            assertEquals(lineWith("BETRETEN"), Part.LEFT_LINE.hash(table.machine.page))
        }
    }

    @Test
    fun theRingKeepsItsHex() {
        val table = table()
        val unit = table.movers().first()
        table.openRing(table.cellOf(unit))
        val cell = table.views[0].cell
        table.point(0, table.placeOf(Sign.DETAILS))
        assertEquals(cell, table.views[0].cell)
        table.click(0, table.placeOf(Sign.DETAILS))
        assertEquals(Mode.DETAILS, table.views[0].mode)
        assertEquals(unit, table.views[0].unit)
    }

    @Test
    fun aLoadedTransportIsEntered() {
        fun Table.transport() = movers().first { state.units[it].flags has Flag.IS_LOADED_INTO && goalsOf(it).size > 3 }
        val table = table(level = 1)
        val unit = table.transport()
        table.click(0, table.cellOf(unit))
        assertEquals(Mode.MAP to Step.GOAL, table.at())
        table.click(0, table.cellOf(unit), isRight = true)
        table.choose(Sign.ENTER, cell = table.cellOf(unit))
        assertEquals(unit, table.views[0].holder!!.unit)

        val driving = table(level = 1)
        val goal = driving.goalOf(unit)
        val from = driving.cellOf(unit)
        driving.click(0, from)
        driving.click(0, goal)
        val place = driving.placeOf(0, goal)
        driving.wait(1, Input.Pointer(place.x, place.y), Input.Button(false, true))
        val hex = driving.views[0].way!!.cells.let { it[it.size / 2] }
        driving.put(0, hex)
        val middle = driving.placeOf(0, hex)
        driving.wait(1, Input.Button(false, false))
        driving.until("the transport on its way") { driving.state.maps[0].unit(hex) == unit }
        driving.wait(6, Input.Pointer(middle.x, middle.y), Input.Button(true, true))
        assertTrue(driving.loop.pointer.isOpen(0))
        driving.until("the transport gone on") { driving.state.maps[0].unit(hex) != unit }
        driving.click(0, driving.placeOf(Sign.ENTER))
        assertEquals(Mode.MAP, driving.views[0].mode)
        assertFalse(driving.loop.pointer.isOpen(0))
    }

    @Test
    fun informationCloses() {
        for (isRight in listOf(false, true)) {
            val table = table()
            table.choose(Sign.DETAILS)
            table.clickAt(80, 90, isRight)
            table.assertNothingChosen()
        }
    }

    @Test
    fun theOverviewLeads() {
        for (isRight in listOf(false, true)) {
            val table = table()
            val view = table.views[0]
            table.choose(Sign.OVERVIEW)
            val corner = view.corner
            val scale = 2
            fun x(column: Int) = 80 - ((table.hexes.width shl scale - 1) + 2) + (column shl scale)
            fun y(row: Int) = 100 - ((table.hexes.height shl scale - 1) + 2) + (row shl scale)
            table.handAt(x(12), y(13))
            assertEquals(8 to 10, view.overviewColumn to view.overviewRow)
            table.handAt(2, 2)
            assertEquals(0 to 0, view.overviewColumn to view.overviewRow)
            table.handAt(155, 190)
            assertEquals(View.lastColumn(table.hexes) to View.lastRow(table.hexes), view.overviewColumn to view.overviewRow)
            table.tap(Keys.ONE.left)
            assertEquals(View.lastColumn(table.hexes) - 2, view.overviewColumn)
            table.clickAt(x(12), y(13), isRight)
            assertEquals(if (isRight) corner else 10 * table.hexes.width + 8, view.corner)
            assertEquals(Mode.MAP, view.mode)
        }
    }

    // ---- the end of a phase

    private fun Table.endByRing(side: Int) = choose(Sign.END, side)

    @Test
    fun endingThePhaseIsOneClick() {
        val table = table()
        table.endByRing(0)
        table.clickAt(80, 90)
        assertEquals(listOf(Mode.ENDED, Mode.MAP), table.views.map { it.mode })
        table.endByRing(1)
        table.wait(60)
        assertEquals(listOf(Mode.ENDED, Mode.ENDED), table.views.map { it.mode })
        assertEquals(1, table.battle.attacker)
        table.clickAt(80, 90)
        table.until("the end of the turn") { table.battle.attacker == 0 }
    }

    @Test
    fun anEndIsTakenBack() {
        val table = table()
        table.endByRing(0)
        table.clickAt(80, 90, isRight = true)
        assertEquals(listOf(Mode.MAP, Mode.MAP), table.views.map { it.mode })
        for (side in 0..1) table.endByRing(side)
        table.clickAt(240, 90, isRight = true)
        assertEquals(listOf(Mode.ENDED, Mode.MAP), table.views.map { it.mode })
        assertEquals(1, table.battle.attacker)
    }

    @Test
    fun anEndIsTakenBackFromAThinkingComputer() {
        val table = table(level = 1, computers = listOf(false, true), attacker = 0)
        table.endByRing(0)
        assertEquals(Mode.ENDED, table.views[0].mode)
        table.wait(20)
        assertNotEquals(Mode.ENDED, table.views[1].mode)
        table.clickAt(80, 90, isRight = true, steps = 30)
        assertEquals(Mode.MAP, table.views[0].mode)
    }

    @Test
    fun anEndIsTakenBackFromAComputerOnTheLeft() {
        val table = table(level = 47, computers = listOf(true, false))
        table.endByRing(1)
        assertEquals(Mode.ENDED, table.views[1].mode)
        table.wait(20)
        assertNotEquals(Mode.ENDED, table.views[0].mode)
        table.clickAt(240, 90, isRight = true, steps = 4)
        assertEquals(Mode.MAP, table.views[1].mode)
    }

    @Test
    fun aClickWhileALoadedGameFadesInIsNoOrder() {
        val table = table()
        for (side in 0..1) table.endByRing(side)
        table.tap(D)
        table.tap(FIVE)
        table.wait(60)
        for (steps in listOf(5, 20, 40)) {
            val save = SavedGame.from(table.storage.read("05.DAT"))!!
            val loaded = loaded(Original.files, save, table.battle.settings, Chance(1, 281))!!
            val machine = Machine(Original.files) { play(Original.files, loaded.battle, loaded = loaded, mouse = MouseStyle(isPointing = true)) }
            fun click() {
                machine.step(listOf(Input.Pointer(80, 90), Input.Button(false, true)))
                machine.step(listOf(Input.Button(false, false)))
            }
            repeat(steps) { machine.step(emptyList()) }
            click()
            repeat(1500) { machine.step(emptyList()) }
            assertEquals(1, loaded.battle.attacker, "$steps")
            click()
            var n = 0
            while (loaded.battle.attacker == 1 && n < 4000) machine.step(emptyList()).also { n++ }
            assertEquals(0, loaded.battle.attacker, "$steps")
        }
    }

    // ---- buildings

    private fun Table.enter(side: Int, holder: Holder) {
        click(side, holder.cell)
        assertEquals(Mode.HOLDER to Step.SLOT, at(side))
    }

    private fun Table.clickSlot(side: Int, slot: Int, isRight: Boolean = false) = clickAt(160 * side + 25 + 17 * slot, 0x97 - 12 * (slot and 1), isRight)

    /** Level 3 has units in both headquarters. */
    private fun Table.guest(side: Int = 0): Pair<Int, Int> = state.headquarters[side].inside[side].run { indexOfFirst { it <= LAST_UNIT }.let { it to this[it] } }

    @Test
    fun aUnitIsTakenOut() {
        val table = table(level = 3)
        val (slot, unit) = table.guest()
        val headquarters = table.state.headquarters[0]
        table.enter(0, headquarters)
        table.clickSlot(0, slot)
        assertEquals(Mode.MAP to Step.GOAL, table.at())
        table.clickAt(80, 90, isRight = true)
        assertEquals(Mode.HOLDER to Step.SLOT, table.at())
        assertEquals(slot to unit, table.guest())

        table.clickSlot(0, slot)
        val goal = table.battle.orders.goals(unit, 0, table.views[0].reach!!).first()
        repeat(2) { table.click(0, goal) }
        assertEquals(Mode.HOLDER to Step.SLOT, table.at())
        table.arrived(unit)
        assertEquals(goal, table.cellOf(unit))
        assertTrue(unit !in headquarters.inside[0])
    }

    @Test
    fun aUnitIsRepaired() {
        val (table, other) = List(2) { table(level = 3, attacker = 0).apply { state.units[guest().second].men = 1; state.raw[0] = 100 } }
        val (slot, unit) = table.guest()
        table.enter(0, table.state.headquarters[0])
        table.clickSlot(0, slot)
        val answer = other.battle.orders.repair(unit, 0)
        assertTrue(answer.isDone)
        assertSame(other.state, table.state, "repaired")
        assertEquals(Mode.HOLDER to Step.SLOT, table.at())
    }

    private fun Table.openFactory(): Pair<Holder, Int> {
        val factory = state.factories.first { !it.isDead && !it.isNeutral && sameSide(1, it.flags) && it.freeSlots(1) > 0 }
        val slot = factory.inside[1].indexOfLast { it > LAST_UNIT }
        state.raw[1] = 9000
        enter(1, factory)
        clickSlot(1, slot)
        assertEquals(Mode.HOLDER to Step.LIST, at(1))
        return factory to slot
    }

    @Test
    fun aUnitIsBuilt() {
        for (item in listOf(0, 2)) {
            val table = table(level = 1)
            val (factory, slot) = table.openFactory()
            val type = table.loop.holders.builds[item]
            table.clickSlot(1, item)
            assertEquals(Mode.HOLDER to Step.LIST, table.at(1))
            assertEquals(item, table.views[1].listSlot)
            assertEquals(9000, table.state.raw[1])
            table.clickSlot(1, item)
            assertEquals(Mode.HOLDER to Step.SLOT, table.at(1))
            assertEquals(type, table.state.units[factory.inside[1][slot]].type)
            assertEquals(9000 - table.state.types[type].price, table.state.raw[1])
        }
    }

    @Test
    fun theListScrolls() {
        val table = table(level = 1)
        table.openFactory()
        val view = table.views[1]
        val last = table.loop.holders.builds.size - 7
        assertTrue(last > 0)
        table.clickSlot(1, 6)
        table.handAt(315, 0x90, steps = 300)
        assertEquals(last, view.scroll)
        table.clickSlot(1, 6 - last)
        assertEquals(Step.LIST, view.step, "It was chosen at another place")
        table.handAt(163, 0x90, steps = 300)
        assertEquals(0, view.scroll)
        assertEquals(9000, table.state.raw[1])
    }

    @Test
    fun outAgain() {
        val table = table(level = 1)
        table.openFactory()
        table.clickAt(240, 40, isRight = true)
        assertEquals(Mode.HOLDER to Step.SLOT, table.at(1))
        table.clickAt(240, 40, isRight = true)
        table.assertNothingChosen(1)
    }

    @Test
    fun aStrangeBuilding() {
        val table = table(level = 3)
        val enemy = table.state.headquarters[1]
        table.enter(0, enemy)
        val before = table.now()
        for (slot in 0..6) table.clickSlot(0, slot)
        assertEquals(Mode.HOLDER to Step.SLOT, table.at())
        assertEquals(before, table.now())

        val neutral = table(level = 0)
        neutral.enter(0, neutral.state.depots.first { !it.isDead && it.isNeutral })
        for (slot in 0..6) neutral.clickSlot(0, slot)
        assertEquals(Mode.HOLDER to Step.SLOT, neutral.at())
    }

    // ---- scrolling

    @Test
    fun theMapScrolls() {
        val table = table()
        for ((side, x, y) in listOf(Triple(0, 0, 90), Triple(0, 158, 90), Triple(1, 161, 90), Triple(1, 319, 90), Triple(0, 80, 0), Triple(0, 80, 199), Triple(1, 240, 0), Triple(1, 240, 199))) {
            val view = table.views[side]
            table.put(side, 12 * table.hexes.width + 12)
            val corner = view.corner
            table.handAt(x, y, steps = 14)
            val by = when { y == 0 -> -2 * table.hexes.width; y == 199 -> 2 * table.hexes.width; x == 0 || x == 161 -> -2; else -> 2 }
            assertEquals(corner + by, view.corner, "$x, $y")
            table.wait(400)
            val (column, row) = table.hexes.column(view.corner) to table.hexes.row(view.corner)
            assertTrue(column in 0..View.lastColumn(table.hexes) && row in 0..View.lastRow(table.hexes))
            val end = when { y == 0 -> row; y == 199 -> View.lastRow(table.hexes) - row; by < 0 -> column; else -> View.lastColumn(table.hexes) - column }
            assertEquals(0, end)
            table.handAt(160 * side + 80, 90)
        }
    }

    @Test
    fun aClickAtAnEdgeMeansTheHexThatIsShown() {
        val places = (1..16).map { steps ->
            val table = table()
            table.put(0, 12 * table.hexes.width + 12)
            table.handAt(80, 1, steps)
            val shown = table.views[0].corner
            table.clickAt(80, 1, isRight = true)
            assertTrue(table.loop.pointer.isOpen(0))
            table.views[0].cell - shown
        }
        assertEquals(1, places.distinct().size, "$places")
    }

    @Test
    fun crossingTheMiddleScrollsNothing() {
        val table = table()
        for (side in 0..1) table.put(side, 12 * table.hexes.width + 12)
        val corners = table.views.map { it.corner }
        for (x in listOf(150, 157, 162, 170, 161, 158, 150)) table.handAt(x, 90, steps = 5)
        assertEquals(corners, table.views.map { it.corner })
    }

    @Test
    fun marksScrollAlong() {
        val table = table()
        val unit = table.movers().first()
        table.click(0, table.cellOf(unit))
        val marked = table.marked(Kind.REACH)
        val corner = table.views[0].corner
        table.handAt(80, 199, steps = 40)
        table.handAt(80, 90)
        assertNotEquals(corner, table.views[0].corner)
        assertEquals(Mode.MAP to Step.GOAL, table.at())
        assertEquals(marked, table.marked(Kind.REACH))
    }

    // ---- turns and questions

    @Test
    fun clicksDuringTheTurnAreForgotten() {
        val table = table()
        val unit = table(attacker = 0).run { state.units.indices.first { battle.orders.canAttack(this, it) } }
        for (side in 0..1) table.endByRing(side)
        table.handAt(80, 100)
        assertFalse(table.machine.page.pixels.contentEquals(table.machine.shown.pixels), "The hand is shown")
        table.wait(1, Input.Button(false, true))
        table.wait(1, Input.Button(false, false))
        table.until("the turn") { table.machine.page.pixels.contentEquals(table.machine.shown.pixels) }
        val place = table.placeOf(0, table.cellOf(unit))
        repeat(5) { table.clickAt(place.x, place.y, steps = 1) }
        table.until("the end of the turn") { !table.machine.page.pixels.contentEquals(table.machine.shown.pixels) }
        table.wait(30)
        assertEquals(0, table.battle.attacker)
        table.assertNothingChosen()
        table.click(0, table.cellOf(unit))
        assertEquals(Mode.MAP to Step.TARGET, table.at(), "It has targets")
    }

    @Test
    fun aClickAtAQuestionIsNoOrder() {
        val table = table()
        val unit = table.movers().first()
        table.tap(ESCAPE)
        table.click(0, table.cellOf(unit))
        table.wait(30)
        assertFalse(table.machine.isOver)
        table.assertNothingChosen()

        for (side in 0..1) table.endByRing(side)
        table.tap(D)
        repeat(3) { table.clickAt(80, 90) }
        table.clickAt(80, 90, isRight = true)
        table.wait(60)
        assertEquals(listOf(Mode.ENDED, Mode.ENDED), table.views.map { it.mode })
        assertEquals(1, table.battle.attacker)
        assertNull(table.storage.read("00.DAT"))
    }

    @Test
    fun theMenuHasItsMouseBack() {
        val table = table()
        table.tap(ESCAPE)
        table.wait(4, Input.KeyDown(0x15, 'y'), Input.Pointer(319, 199), Input.Button(false, true))
        table.until("the end") { table.machine.isOver }
        assertFalse(table.controls.isPointing)
        assertNull(table.controls.takeClick())
        assertTrue(table.machine.page.pixels.contentEquals(table.machine.shown.pixels))
    }

    /** The same orders with keys and with clicks. */
    @Test
    fun aWholeTurnByMouse() {
        val tables = listOf(Table(3), table(level = 3))
        val (keys, clicks) = tables
        fun end(attacker: Int) {
            for (player in Keys.entries) keys.end(player)
            for (side in 0..1) clicks.endByRing(side)
            assertSame(keys.state, clicks.state, "the orders")
            keys.down(F1)
            keys.up(F1)
            clicks.clickAt(80, 90)
            for (table in tables) {
                table.until("the end of the turn") { table.battle.attacker == attacker }
                table.until("the map") { table.views.all { it.mode == Mode.MAP } }
                table.wait(200)
            }
            assertSame(keys.state, clicks.state, "after the turn")
        }
        fun enter(player: Keys, holder: Holder) {
            keys.put(player.ordinal, holder.cell)
            keys.sign(player, player.left)
            clicks.enter(player.ordinal, holder)
        }
        fun slot(player: Keys, slot: Int) {
            val view = keys.views[player.ordinal]
            while (view.slot != slot) keys.tap(if (view.slot < slot) player.down else player.up)
            clicks.clickSlot(player.ordinal, slot)
        }
        fun leave(player: Keys) {
            keys.sign(player, player.right)
            clicks.clickAt(160 * player.ordinal + 80, 40, isRight = true)
            for (table in tables) assertEquals(Mode.MAP, table.views[player.ordinal].mode)
        }
        fun go(player: Keys, goal: Int) {
            keys.put(player.ordinal, goal)
            repeat(2) { keys.tap(player.fire) }
            repeat(2) { clicks.click(player.ordinal, goal) }
        }
        val factory = keys.state.factories.first { !it.isDead && !it.isNeutral && sameSide(1, it.flags) && it.freeSlots(1) > 0 }
        val (hurtSlot, hurt) = keys.guest(1)
        for (table in tables) {
            table.state.raw[1] = 9000
            table.state.units[hurt].men = 1
        }

        val unit = keys.movers().first()
        val goal = keys.goalOf(unit)
        keys.put(0, keys.cellOf(unit))
        keys.sign(Keys.ONE, Keys.ONE.up)
        clicks.click(0, clicks.cellOf(unit))
        go(Keys.ONE, goal)
        tables.forEach { it.arrived(unit) }
        assertEquals(goal, clicks.cellOf(unit), "moved")

        val (slot, guest) = keys.guest()
        enter(Keys.ONE, keys.state.headquarters[0])
        slot(Keys.ONE, slot)
        keys.sign(Keys.ONE, Keys.ONE.up)
        go(Keys.ONE, keys.battle.orders.goals(guest, 0, keys.views[0].reach!!).first())
        tables.forEach { it.arrived(guest) }
        assertFalse(clicks.state.units[guest].isHeld, "taken out")
        leave(Keys.ONE)

        val shooter = keys.state.units.indices.first { n ->
            keys.state.units[n].run { !isDead && !isHeld && !isNeutral && !isRear && side == 1 } && keys.battle.orders.targetsOf(n, 1).isNotEmpty()
        }
        val target = keys.battle.orders.targetsOf(shooter, 1).first()
        keys.put(1, keys.cellOf(shooter, 1))
        keys.sign(Keys.TWO, Keys.TWO.up)
        keys.put(1, target)
        keys.tap(Keys.TWO.fire)
        clicks.click(1, clicks.cellOf(shooter, 1))
        clicks.click(1, target)
        assertTrue(shooter in clicks.state.attackers[1], "attacks")

        enter(Keys.TWO, keys.state.headquarters[1])
        slot(Keys.TWO, hurtSlot)
        keys.sign(Keys.TWO, Keys.TWO.down)
        assertTrue(clicks.state.units[hurt].men > 1, "repaired")
        leave(Keys.TWO)

        val free = factory.inside[1].indexOfLast { it > LAST_UNIT }
        enter(Keys.TWO, factory)
        slot(Keys.TWO, free)
        keys.sign(Keys.TWO, Keys.TWO.left)
        repeat(2) { keys.tap(Keys.TWO.down) }
        keys.sign(Keys.TWO, Keys.TWO.left)
        repeat(2) { clicks.clickSlot(1, 2) }
        assertTrue(clicks.state.factories[keys.state.factories.indexOf(factory)].inside[1][free] <= LAST_UNIT, "built")
        leave(Keys.TWO)

        end(attacker = 0)
        end(attacker = 1)
    }

    // ---- the switch

    @Test
    fun switchedWithAUnitTakenOut() {
        val table = table(level = 3)
        val guest = table.guest()
        table.enter(0, table.state.headquarters[0])
        table.clickSlot(0, guest.first)
        assertEquals(Mode.MAP to Step.GOAL, table.at())
        table.mouse.isPointing = false
        table.wait(20)
        assertEquals(Mode.HOLDER to Step.SLOT, table.at())
        assertEquals(guest, table.guest())
        assertFalse(table.state.units[guest.second].flags has Flag.CHOSEN)
        assertEquals(emptyList(), table.marked(Kind.REACH))
        assertTrue(table.machine.page.pixels.contentEquals(table.machine.shown.pixels), "The hand is hidden")
    }

    @Test
    fun switchedInTheMiddle() {
        val table = table()
        table.openRing(table.middle())
        table.mouse.isPointing = false
        table.wait(20)
        assertFalse(table.loop.pointer.isOpen(0))
        table.handAt(80, 90)
        val cell = table.views[0].cell
        table.handAt(92, 90)
        assertEquals(cell + 1, table.views[0].cell.let { if (table.hexes.row(it) == table.hexes.row(cell)) it else it % table.hexes.width + cell / table.hexes.width * table.hexes.width })

        val unit = table.movers().first()
        table.put(0, table.cellOf(unit))
        table.sign(Keys.ONE, Keys.ONE.up)
        assertEquals(Mode.MAP to Step.GOAL, table.at())
        table.mouse.isPointing = true
        table.wait(20)
        table.assertNothingChosen()
        table.click(0, table.cellOf(unit))
        table.mouse.isPointing = false
        table.wait(20)
        table.assertNothingChosen()
    }

    @Test
    fun keysAndClicksAtOnce() {
        val table = table()
        val walker = table.movers().first()
        val shooter = table.state.units.indices.first { n ->
            table.state.units[n].run { !isDead && !isHeld && !isNeutral && !isRear && side == 1 } && table.battle.orders.targetsOf(n, 1).isNotEmpty()
        }
        val target = table.battle.orders.targetsOf(shooter, 1).first()
        val goal = table.goalOf(walker)
        table.put(0, table.cellOf(walker))
        table.down(Keys.ONE.fire)
        table.click(1, table.cellOf(shooter, 1))
        table.down(Keys.ONE.up)
        table.up(Keys.ONE.fire, Keys.ONE.up)
        assertEquals(listOf(Step.GOAL, Step.TARGET), table.views.map { it.step })
        table.put(0, goal)
        table.tap(Keys.ONE.fire)
        table.click(1, target)
        table.tap(Keys.ONE.fire)
        table.arrived(walker)
        assertEquals(goal, table.cellOf(walker))
        assertTrue(shooter in table.state.attackers[1])
    }

    @Test
    fun f7AndF8DoNothingWhilePointing() {
        val table = table()
        table.point(0, table.middle())
        table.wait(60)
        val line = Part.LEFT_LINE.hash(table.machine.page)
        for (key in listOf(F7, F8)) {
            table.tap(key)
            assertEquals(line, Part.LEFT_LINE.hash(table.machine.page))
        }
        table.mouse.isPointing = false
        table.wait(8)
        table.tap(F7)
        assertNotEquals(line, Part.LEFT_LINE.hash(table.machine.page))
    }

    private companion object {
        const val ESCAPE = 1
        const val D = 0x20
        const val FIVE = 6
        const val F1 = 0x3B
        const val F7 = 0x41
        const val F8 = 0x42
    }
}
