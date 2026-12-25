package dev.pelotasplus.historyline.rules

import dev.pelotasplus.historyline.data.BuildingStart
import dev.pelotasplus.historyline.data.DosProgram
import dev.pelotasplus.historyline.data.GameFiles
import dev.pelotasplus.historyline.data.HexMap
import dev.pelotasplus.historyline.data.RuleTables
import dev.pelotasplus.historyline.data.grounds
import dev.pelotasplus.historyline.data.hexMap
import dev.pelotasplus.historyline.data.levels
import dev.pelotasplus.historyline.data.mapBuildings
import dev.pelotasplus.historyline.data.unitTypes

internal fun mapFile(level: Int, ending: String) = "map/${level.toString().padStart(2, '0')}.$ending"

/** A level as it begins. */
internal fun battleState(files: GameFiles, level: Int): BattleState {
    val isWinter = levels(files.read("codes.dat"))[level].isWinter
    val map = hexMap(files.read(mapFile(level, "fin")))
    val start = mapBuildings(files.read(mapFile(level, "shp")))
    val cells = SideMap(map.grounds.copyOf(), ByteArray(map.units.size) { NO_UNIT.toByte() })
    val state = BattleState(
        Hexes(map.width, map.height),
        unitTypes(files.read("unit.dat")),
        start.notBuildable.map { !it },
        grounds(files.read(if (isWinter) "ww1gndw.dat" else "ww1gnds.dat")),
        RuleTables(DosProgram(files.read("hl.exe"), DosProgram.HL)),
        listOf(cells, cells.copy()),
    )
    for (cell in 0 until state.hexes.size) {
        state.placeBuilding(cell)
        state.placeUnit(map, cell)
    }
    for (view in state.maps) {
        state.units.forEachIndexed { n, unit -> if (!unit.isDead) view.setUnit(unit.cell(0), n) }
    }
    start.buildings.forEach(state::fill)
    return state
}

private fun BattleState.placeBuilding(cell: Int) {
    val flags = ground(0, cell).flags
    val owner = if (flags has Flag.NEUTRAL) Flag.NEUTRAL else flags and Flag.SIDE_1
    when {
        flags has GroundFlag.FACTORY -> {
            factories[usedFactories++] = factory(cell, owner)
            if (owner < 2) forces[owner].factories++
        }
        flags has GroundFlag.DEPOT -> {
            depots[usedDepots++] = depot(cell, owner)
            if (owner < 2) forces[owner].depots++
        }
        flags has GroundFlag.HEADQUARTERS -> headquarters[owner] =
            store(List(4) { 2 * cell }, owner or HolderFlag.HEADQUARTERS, 50, 20)
    }
}

private fun BattleState.placeUnit(map: HexMap, cell: Int) {
    val here = map.units[cell].toInt() and 0xFF
    val number = here shr 1
    if (here >= INSIDE || number >= types.size) return
    val side = here and 1
    val type = types[number]
    val pos = 2 * cell + 1
    if (!(type.flags has Flag.LONG)) {
        make(number, pos, side)
        forces[side].units++
    } else if (type.flags has Flag.FRONT) {
        make(number, pos, side)
        make(number + 1, pos + 2 * if (side == 1) hexes.width else -hexes.width, side)
        forces[side].units += 2
    }
}

private fun BattleState.fill(start: BuildingStart) {
    val holder = when (start.kind) {
        0 -> headquarters
        1 -> factories
        2 -> depots
        else -> cargos
    }[start.number]
    holder.yields.fill(start.yields)
    holder.worth = start.worth
    start.units.forEachIndexed { slot, type ->
        if (type <= LAST_UNIT) {
            val unit = make(type, holder.places[0], start.owner)
            units[unit].flags = units[unit].flags or Flag.HELD
            if (start.owner < 2) forces[start.owner].units++
            holder.inside.forEach { it[slot] = unit }
        }
    }
}

private fun BattleState.make(number: Int, pos: Int, side: Int): Int {
    val type = types[number]
    val n = used++
    units[n] = BattleUnit(
        type.moves, 0, type.group, type.groupAir, type.flags or side, type.flags2, number,
        number = if (side has Flag.NEUTRAL) 0 else nextNumber(number, side),
        cargo = when {
            type.flags has Flag.CARRIER -> newCargo(n, type, pos, side)
            type.flags2 has TypeFlag.BUILDS_DEPOT -> BattleState.CHARGES
            else -> NO_UNIT
        },
        pos = IntArray(2) { pos }, dir = IntArray(2) { firstDirection(side) },
    )
    return n
}

internal fun firstDirection(side: Int) = if (side == 0) 3 else 0

private fun store(places: List<Int>, flags: Int, yields: Int, worth: Int) =
    Holder(Holder.empty(), IntArray(4) { places[it] and 0xFFFF }, IntArray(2) { yields }, worth, flags, NO_UNIT)

private fun BattleState.factory(cell: Int, owner: Int): Holder {
    val left = 2 * (cell - 1 - if (cell and 1 == 0) hexes.width else 0)
    return store(listOf(2 * cell, 2 * cell - 4, left, left + 2 * hexes.width), owner or HolderFlag.FACTORY, 30, 15)
}

internal fun BattleState.depot(cell: Int, owner: Int): Holder {
    val low = if (cell and 1 == 1) hexes.width else 0
    val places = listOf(cell, cell - 1 + low, cell + hexes.width, cell + 1 + low)
    return store(places.map { 2 * it }, owner or HolderFlag.DEPOT, 20, 10)
}
