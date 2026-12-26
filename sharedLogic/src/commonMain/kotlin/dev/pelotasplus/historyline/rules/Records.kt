package dev.pelotasplus.historyline.rules

import dev.pelotasplus.historyline.data.Bytes

/** Units and holders as the original keeps them in memory and in saved games. */
internal const val UNIT_RECORD = 26
internal const val HOLDER_RECORD = 28

internal fun unitFrom(b: Bytes) = BattleUnit(
    b.u8(0), b.u8(1), b.u8(2), b.u8(3), b.u16(4), b.u16(6), b.u8(8), b.u8(9), b.u8(10),
    intArrayOf(b.u16(11), b.u16(13)), intArrayOf(b.u8(15), b.u8(16)),
    b.u16(17), b.u8(19), b.u8(20), b.u8(21), b.u8(22), b.u16(23), b.u8(25),
)

internal fun BattleUnit.pack(): ByteArray = bytesOf(
    moves, xp, men, menAir, low(flags), high(flags), low(flags2), high(flags2), type, number, cargo,
    low(pos[0]), high(pos[0]), low(pos[1]), high(pos[1]), dir[0], dir[1],
    low(target), high(target), order, done, holder, other, low(keptFlags), high(keptFlags), slot,
)

internal fun holderFrom(b: Bytes) = Holder(
    List(2) { side -> IntArray(Holder.SLOTS) { b.u8(Holder.SLOTS * side + it) } }, IntArray(4) { b.u16(14 + 2 * it) },
    intArrayOf(b.u8(22), b.u8(23)), b.u8(24), b.u16(25), b.u8(27),
)

internal fun Holder.pack(): ByteArray = bytesOf(
    *inside[0], *inside[1], *IntArray(8) { places[it / 2] shr 8 * (it % 2) }, *yields, worth, low(flags), high(flags), unit,
)

private fun bytesOf(vararg values: Int) = ByteArray(values.size) { values[it].toByte() }
private fun low(value: Int) = value and 0xFF
private fun high(value: Int) = value shr 8

/** Whether every number leads somewhere; those of a damaged file may not. */
internal fun BattleState.isSound(): Boolean {
    fun isCell(place: Int) = place shr 1 < hexes.size
    fun isUnit(number: Int) = number <= LAST_UNIT || number == NO_UNIT
    fun hasOtherHalf(n: Int, unit: BattleUnit): Boolean {
        val other = units.getOrNull(if (unit.isRear) n - 1 else n + 1) ?: return false
        return !other.isDead && other.isLong && other.isRear != unit.isRear
    }
    fun isWhole(n: Int, unit: BattleUnit) = unit.pos.all { it > 0 && isCell(it) } && unit.dir.all { it < 6 } && isCell(unit.target) &&
        unit.other <= NO_UNIT && (!unit.isCarrier || unit.cargo < cargos.size) && (!unit.isLong || hasOtherHalf(n, unit))
    fun isWhole(holder: Holder) = holder.inside.all { it.all(::isUnit) } && isCell(holder.places[0])
    fun List<Holder>.areAt(cell: Int) = any { !it.isDead && 2 * cell in it.places }
    fun isWhole(map: SideMap, cell: Int): Boolean {
        val ground = grounds.getOrNull(map.ground(cell))?.flags ?: return false
        val unit = map.unit(cell)
        return (unit == NO_UNIT || unit == INSIDE || units.getOrNull(unit)?.isDead == false) &&
            (!(ground has (GroundFlag.FACTORY or GroundFlag.ANY_FACTORY)) || factories.areAt(cell)) &&
            (!(ground has (GroundFlag.DEPOT or GroundFlag.ANY_DEPOT)) || depots.areAt(cell))
    }
    return units.withIndex().all { (n, unit) -> unit.type < types.size && (unit.isDead || isWhole(n, unit)) } &&
        (headquarters + (cargos + depots + factories).filter { !it.isDead }).all(::isWhole) &&
        maps.all { map -> (0 until hexes.size).all { isWhole(map, it) } } &&
        attackers.all { list -> list.all { it <= LAST_UNIT } }
}
