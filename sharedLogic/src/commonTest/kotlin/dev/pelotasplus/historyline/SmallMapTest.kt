package dev.pelotasplus.historyline

import dev.pelotasplus.historyline.rules.BattleState
import dev.pelotasplus.historyline.rules.Flag
import dev.pelotasplus.historyline.rules.INSIDE
import dev.pelotasplus.historyline.rules.Movement
import dev.pelotasplus.historyline.rules.Orders
import dev.pelotasplus.historyline.rules.Tile
import dev.pelotasplus.historyline.rules.has
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SmallMapTest {
    // ---- depots

    @Test
    fun placesForADepot() = with(SmallMap()) {
        val movement = Movement(state)
        val builder = unit(BUILDER, 3, 3)
        assertEquals(setOf(cell(5, 3), cell(1, 3), cell(3, 5), cell(4, 1)), movement.depotPlaces(builder, 0).toSet())
        unit(SOLDIERS, 6, 4, side = 1)
        assertEquals(setOf(cell(1, 3), cell(3, 5), cell(4, 1)), movement.depotPlaces(builder, 0).toSet())
        state.maps[0].setGround(cell(5, 3), Tile.foundation[0])
        assertEquals(4, movement.depotPlaces(builder, 0).size)
    }

    @Test
    fun placesForADepotInACorner() = with(SmallMap()) {
        assertEquals(listOf(cell(2, 0)), Movement(state).depotPlaces(unit(BUILDER, 0, 0), 0))
        assertEquals(emptyList(), Movement(state).depotPlaces(unit(BUILDER, 7, 7), 0) - cell(5, 7))
    }

    @Test
    fun aDepotFromTheFirstDayToTheLast() = with(SmallMap()) {
        val builder = unit(BUILDER, 3, 3)
        unit(SOLDIERS, 7, 7, side = 1)
        val place = cell(5, 3)
        orders.attack(builder, place, 0).run { assertTrue(isDone); assertEquals(0x46, text) }
        assertTrue(state.units[builder].hasActed)
        assertEquals(PLAIN, state.maps[0].ground(place))
        untilSide0Attacks()
        assertEquals(listOf(0x15, 0x18, 0x16, 0x17), listOf(place, cell(6, 4), cell(5, 4), cell(4, 4)).map(state.maps[1]::ground))
        assertEquals(1, state.units[builder].cargo)

        assertTrue(orders.attack(builder, place, 0).isDone)
        untilSide0Attacks()
        assertEquals(1, state.usedDepots)
        assertEquals(1, state.forces[0].depots)
        assertEquals(listOf(0, 0), state.depots[0].yields.toList())
        assertEquals(listOf(16, 20, 18, 19), listOf(place, cell(6, 4), cell(5, 4), cell(4, 4)).map(state.maps[0]::ground))
        assertEquals(Orders.NO_CHARGE, orders.attack(builder, cell(1, 3), 0).text)
    }

    @Test
    fun noPlaceForADepot() = with(SmallMap(plain = CLIFF)) {
        assertEquals(Orders.NO_PLACE_FOR_DEPOT, orders.attack(unit(BUILDER, 3, 3), cell(5, 3), 0).text)
    }

    @Test
    fun tenDepotsAreEnough() = with(SmallMap()) {
        val builders = listOf(unit(BUILDER, 3, 1), unit(BUILDER, 3, 5))
        unit(SOLDIERS, 7, 7, side = 1)
        val factory = factory(7, 0)
        val places = listOf(cell(5, 1), cell(5, 5))
        for (place in places) state.maps.forEach { it.setGround(place, Tile.foundation[0]) }
        state.usedDepots = 9
        builders.zip(places) { builder, place -> assertTrue(orders.attack(builder, place, 0).isDone) }
        endTurn()
        assertEquals(10, state.usedDepots)
        assertEquals(1, state.forces[0].depots)
        assertEquals(factory, state.factories[0])
        assertEquals(listOf(1, 2), builders.map { state.units[it].cargo })
        endTurn()
        assertEquals(Orders.TOO_MANY_DEPOTS, orders.attack(builders[1], places[1], 0).text)
    }

    // ---- trenches

    @Test
    fun aTrench() = with(SmallMap()) {
        val digger = unit(DIGGER, 3, 3)
        unit(SOLDIERS, 7, 7, side = 1)
        assertEquals(Orders.NOT_A_TARGET, orders.attack(digger, cell(6, 6), 0).text)
        orders.attack(digger, cell(3, 4), 0).run { assertTrue(isDone); assertEquals(0x6E, text) }
        endTurn()
        assertEquals(listOf(0x60, 0x61, 0x62), listOf(2, 3, 4).map { state.maps[1].ground(cell(it, 4)) })
    }

    @Test
    fun aTrenchInSnow() = with(SmallMap(plain = SNOW)) {
        unit(SOLDIERS, 7, 7, side = 1)
        orders.attack(unit(DIGGER, 3, 3), cell(3, 4), 0)
        endTurn()
        assertEquals(listOf(0x51, 0x51, 0x51), listOf(2, 3, 4).map { state.maps[0].ground(cell(it, 4)) })
    }

    @Test
    fun trenchesInTheCorners() {
        for ((x, y) in listOf(0 to 0, 7 to 0, 0 to 7, 7 to 7)) with(SmallMap()) {
            val digger = unit(DIGGER, x, y)
            unit(SOLDIERS, 4, 4, side = 1)
            assertTrue(orders.attack(digger, orders.targetsOf(digger, 0).first(), 0).isDone)
            endTurn()
        }
    }

    @Test
    fun nothingToDig() = with(SmallMap(plain = CLIFF)) {
        assertEquals(Orders.NOTHING_TO_DIG, orders.attack(unit(DIGGER, 3, 3), cell(3, 4), 0).text)
    }

    // ---- moving

    @Test
    fun whyAGoalIsRefused() = with(SmallMap()) {
        val soldiers = unit(SOLDIERS, 3, 3)
        unit(SOLDIERS, 3, 5)
        state.maps[0].setGround(cell(1, 3), RIVER)
        assertEquals(Orders.TAKEN, orders.move(soldiers, cell(3, 5), 0).text)
        assertNull(orders.move(soldiers, cell(3, 3), 0).text)
        assertNull(orders.move(soldiers, cell(1, 3), 0).text)
        val wagon = unit(WAGON, 4, 5)
        assertEquals(Orders.DOES_NOT_FIT, orders.move(unit(BUILDER, 5, 5), cell(4, 5), 0).text)
        state.units[wagon].flags = state.units[wagon].flags or Flag.ACTED
        assertEquals(Orders.DOES_NOT_FIT, orders.move(soldiers, cell(4, 5), 0).text)
        state.units[wagon].flags = state.units[wagon].flags and Flag.ACTED.inv()
        repeat(7) { inside(state.cargos[state.units[wagon].cargo], SOLDIERS) }
        assertEquals(Orders.FULL, orders.move(soldiers, cell(4, 5), 0).text)
        assertEquals(Orders.HAS_MOVED, orders.move(soldiers, cell(3, 1), 0).text)
        assertEquals(soldiers, state.maps[0].unit(cell(3, 1)))
        assertEquals(soldiers, state.maps[1].unit(cell(3, 3)))
    }

    @Test
    fun anAeroplaneDoesNotLandEverywhere() = with(SmallMap()) {
        state.maps[0].setGround(cell(3, 1), CLIFF)
        val plane = unit(AEROPLANE, 3, 3)
        assertFalse(cell(3, 1) in orders.goalsOf(plane, 0))
        orders.move(plane, cell(3, 1), 0).run { assertFalse(isDone); assertNull(text) }
    }

    @Test
    fun whoeverIsShutInCannotMove() = with(SmallMap(plain = RIVER)) {
        assertEquals(Orders.CANNOT_MOVE, orders.move(unit(SOLDIERS, 3, 3), cell(3, 2), 0).text)
    }

    @Test
    fun theLimitOfMoves() = with(SmallMap(moveLimit = 4)) {
        val factory = factory(7, 0)
        val hurt = inside(factory, SOLDIERS).also { state.units[it].men = 2 }
        val soldiers = List(5) { unit(SOLDIERS, it, 6) }
        unit(SOLDIERS, 4, 5, side = 1)
        state.raw[0] = 100
        assertTrue(orders.attack(soldiers[4], cell(4, 5), 0).isDone)
        for (n in 0..2) assertTrue(orders.move(soldiers[n], cell(n, 7), 0).isDone)
        assertEquals(Orders.NO_MOVES_LEFT, orders.move(soldiers[3], cell(3, 7), 0).text)
        assertEquals(Orders.NO_MOVES_LEFT, orders.leave(hurt, cell(7, 1), 0).text)
        assertEquals(Orders.NO_MOVES_LEFT, orders.attack(unit(DIGGER, 1, 1), cell(1, 2), 0).text)
        assertEquals(Orders.REPAIRED, orders.repair(hurt, 0).text)
        assertTrue(orders.build(SOLDIERS, 0, 0) != null)
    }

    @Test
    fun attacks() = with(SmallMap()) {
        val soldiers = unit(SOLDIERS, 3, 3)
        assertEquals(Orders.NO_TARGET, orders.attack(soldiers, cell(3, 2), 0).text)
        unit(SOLDIERS, 3, 4, side = 1)
        assertEquals(Orders.NOT_A_TARGET, orders.attack(soldiers, cell(3, 2), 0).text)
        assertEquals(Orders.WILL_ATTACK, orders.attack(soldiers, cell(3, 4), 0).text)
        assertEquals(listOf(soldiers), state.attackers[0])
    }

    // ---- long units

    @Test
    fun theRearHalfAttacks() = with(SmallMap()) {
        val ship = ship(3, 3)
        val bystander = unit(SOLDIERS, 0, 0)
        val enemy = unit(SOLDIERS, 3, 5, side = 1)
        val target = state.units[enemy].cell(0)
        assertEquals(emptySet(), orders.targetsOf(ship, 0))
        assertEquals(setOf(target), orders.targetsOf(ship + 1, 0))
        assertTrue(orders.attack(ship + 1, target, 0).isDone)
        assertEquals(listOf(true, true, false), listOf(ship, ship + 1, bystander).map { state.units[it].hasActed })
        assertEquals(listOf(ship + 1), state.attackers[0])
        assertEquals(listOf(ship), endTurn().fights.map { it.attacker })
    }

    @Test
    fun theRearHalfMovesTheWholeShip() {
        fun moved(half: Int) = with(SmallMap()) {
            val ship = ship(3, 3)
            val bystander = unit(SOLDIERS, 7, 7)
            assertEquals(orders.goalsOf(ship, 0), orders.goalsOf(ship + half, 0))
            assertEquals(orders.reachOf(ship, 0).cells, orders.reachOf(ship + half, 0).cells)
            assertTrue(orders.move(ship + half, cell(3, 1), 0).isDone)
            assertEquals(cell(7, 7), state.units[bystander].cell(0))
            assertEquals(cell(3, 1), state.units[ship].cell(0))
            (0 until 64).map { state.maps[0].unit(it) }
        }
        assertEquals(moved(0), moved(1))
    }

    // ---- buildings and transports

    @Test
    fun outOfANeutralDepot() = with(SmallMap()) {
        val factory = factory(3, 3)
        val soldiers = inside(factory, SOLDIERS)
        factory.flags = factory.flags or Flag.NEUTRAL
        assertTrue(cell(3, 5) in orders.goalsOf(soldiers, 0))
        assertTrue(cell(3, 5) in orders.reachOf(soldiers, 0))
        assertFalse(orders.leave(soldiers, 0).isDone)
        assertTrue(orders.leave(soldiers, cell(3, 5), 0).isDone)
        assertEquals(soldiers, state.maps[0].unit(cell(3, 5)))
    }

    @Test
    fun aNewUnitGoesWhereItIsPut() = with(SmallMap()) {
        val factory = factory(3, 3)
        state.raw[0] = 100
        val first = orders.build(SOLDIERS, 0, 0, slot = 2)
        assertEquals(first, factory.inside[0][2])
        assertNull(orders.build(SOLDIERS, 0, 0, slot = 2))
        assertEquals(orders.build(SOLDIERS, 0, 0), factory.inside[0][6])
    }

    @Test
    fun outOfAClosedBuilding() = with(SmallMap(plain = RIVER)) {
        val factory = factory(3, 3)
        val soldiers = inside(factory, SOLDIERS)
        assertFalse(orders.leave(soldiers, cell(3, 4), 0).isDone)
        assertFalse(orders.leave(soldiers, 0).isDone)
        assertEquals(soldiers, factory.inside[0][0])
        assertEquals(INSIDE, state.maps[0].unit(cell(3, 3)))
        assertTrue(state.units[soldiers].isHeld)
    }

    @Test
    fun outOfATransportOnAnIsland() = with(SmallMap(plain = RIVER)) {
        val wagon = unit(WAGON, 3, 3)
        val soldiers = inside(state.cargos[0], SOLDIERS)
        assertFalse(orders.leave(soldiers, cell(3, 4), 0).isDone)
        assertEquals(wagon, state.maps[0].unit(cell(3, 3)))
        assertEquals(soldiers, state.cargos[0].inside[0][0])
    }

    @Test
    fun outOfABuilding() = with(SmallMap()) {
        val factory = factory(3, 3)
        val soldiers = inside(factory, SOLDIERS)
        assertTrue(orders.leave(soldiers, cell(3, 5), 0).isDone)
        assertEquals(soldiers, state.maps[0].unit(cell(3, 5)))
        assertFalse(state.units[soldiers].isHeld)
        assertEquals(7, factory.freeSlots(0))
        assertEquals(6, factory.freeSlots(1))
    }

    @Test
    fun aTransportUnloadsWhereThereIsRoom() {
        for (guests in listOf(5, 4)) with(SmallMap()) {
            val factory = factory(3, 3)
            repeat(guests) { inside(factory, SOLDIERS) }
            val wagon = unit(WAGON, 3, 5)
            val cargo = List(2) { inside(state.cargos[0], SOLDIERS) }
            val answer = orders.move(wagon, cell(3, 3), 0)
            if (guests == 5) {
                assertEquals(Orders.FULL, answer.text)
            } else {
                assertTrue(answer.isDone)
                assertTrue(factory.units(0).containsAll(cargo + wagon))
                assertEquals(7, state.cargos[0].freeSlots(0))
            }
        }
    }

    @Test
    fun aFullBuildingIsTaken() = with(SmallMap()) {
        val factory = factory(3, 3, side = 1)
        val prisoners = List(7) { inside(factory, SOLDIERS, side = 1) }
        val soldiers = unit(SOLDIERS, 3, 5)
        unit(SOLDIERS, 7, 7, side = 1)
        endTurn()
        assertTrue(orders.move(soldiers, cell(3, 3), 0).isDone)
        endTurn()
        assertEquals(listOf(soldiers) + prisoners.drop(1), factory.units(0))
        assertTrue(state.units[prisoners[0]].isDead)
        assertTrue(prisoners.drop(1).none { state.units[it].flags has Flag.SIDE_1 })
        assertEquals(13, state.maps[1].ground(cell(3, 3)))
    }

    @Test
    fun repairs() = with(SmallMap()) {
        val factory = factory(3, 3)
        val soldiers = inside(factory, SOLDIERS)
        val builder = inside(factory, BUILDER)
        state.raw[0] = 14
        assertEquals(Orders.TOO_POOR, orders.repair(soldiers, 0).text)
        state.raw[0] = 70
        assertEquals(Orders.NOT_NEEDED, orders.repair(soldiers, 0).text)
        state.units[soldiers].men = 1
        assertEquals(Orders.REPAIRED, orders.repair(soldiers, 0).text)
        assertEquals(6, state.units[soldiers].men)
        assertEquals(Orders.NOT_NEEDED, orders.repair(builder, 0).text)
        state.units[builder].cargo = 0
        assertEquals(Orders.REPAIRED, orders.repair(builder, 0).text)
        assertEquals(2, state.units[builder].cargo)
        assertEquals(5, state.raw[0])
    }

    @Test
    fun nothingLeftToBuildWith() = with(SmallMap()) {
        factory(3, 3)
        assertEquals((0..0x23).toList(), orders.buildList(0, 100))
        assertEquals((0x0A..50).toList(), orders.buildList(1, 100))
        assertEquals(emptyList(), orders.buildList(0, 9))
        state.cargos.forEach { it.flags = 0 }
        assertFalse(WAGON in orders.buildList(0, 100))
        state.units.forEach { it.flags = 0 }
        assertEquals(emptyList(), orders.buildList(0, 100))
        state.raw[0] = 100
        assertNull(orders.build(SOLDIERS, 0, 0))
        assertEquals(BattleState.UNITS, state.units.size)
    }

    // ---- the end of a turn

    /** As remove_unit does (1720:05d4): whoever is removed twice makes the counter leak, and above 5 nobody is removed. */
    @Test
    fun theDepthOfRemovingLeaks() = with(SmallMap()) {
        val gun = unit(SOLDIERS, 3, 3)
        val wagon = unit(WAGON, 3, 4, side = 1).also { state.units[it].men = 1 }
        val load = List(2) { inside(state.cargos[0], SOLDIERS, side = 1) }
        unit(SOLDIERS, 7, 7, side = 1)
        state.removeDepth = 4
        assertTrue(orders.attack(gun, cell(3, 4), 0).isDone)
        endTurn()
        assertTrue(state.units[wagon].isDead)
        assertEquals(listOf(false, false), load.map { state.units[it].isDead })
        assertEquals(8, state.removeDepth)
    }

    @Test
    fun twoAttacksOnWhoeverIsGoneAfterTheFirst() = with(SmallMap()) {
        val attackers = listOf(unit(SOLDIERS, 3, 3), unit(SOLDIERS, 3, 5))
        val enemy = unit(SOLDIERS, 3, 4, side = 1).also { state.units[it].men = 1 }
        unit(SOLDIERS, 7, 7, side = 1)
        for (attacker in attackers) assertTrue(orders.attack(attacker, cell(3, 4), 0).isDone)
        val result = endTurn()
        assertEquals(listOf(attackers[0]), result.fights.map { it.attacker })
        assertTrue(state.units[enemy].isDead)
        assertEquals(0, state.units[attackers[1]].xp)
        assertNull(result.results)
    }
}
