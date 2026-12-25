package dev.pelotasplus.historyline.data

/** Row by row; a unit is type * 2 + side, or 0xFF for none. */
class HexMap(val width: Int, val height: Int, val grounds: ByteArray, val units: ByteArray)

/** [kind]: 0 headquarters, 1 factory, 2 depot, 3 the cargo of a transport. [units]: types, or 0xFF for none. */
class BuildingStart(val owner: Int, val kind: Int, val number: Int, val yields: Int, val worth: Int, val units: List<Int>)

/** [notBuildable] has an entry for each unit type. */
class MapBuildings(val notBuildable: List<Boolean>, val buildings: List<BuildingStart>)

/** [step] leads to the level after a victory. */
class Level(val code: String, val players: Int, val step: Int, val isLast: Boolean, val isWinter: Boolean)

const val UNIT_TYPES = 51

private fun damaged(): Nothing = throw ImportException("A map is damaged.")

internal fun hexMap(data: ByteArray): HexMap {
    val from = Bytes(data)
    val width = from.be16(0)
    val height = from.be16(2)
    val cells = width.toLong() * height
    if (data.size.toLong() != 4 + 2 * cells) damaged()
    fun every(first: Int) = ByteArray(cells.toInt()) { data[first + 2 * it] }
    return HexMap(width, height, every(4), every(5))
}

internal fun mapBuildings(data: ByteArray): MapBuildings {
    val from = Bytes(data)
    val first = UNIT_TYPES + 1
    val count = from.u8(UNIT_TYPES)
    if (data.size != first + 12 * count) damaged()
    val buildings = List(count) { n ->
        val b = from.at(first + 12 * n)
        BuildingStart(b.u8(0), b.u8(1), b.u8(2), b.u8(3), b.u8(4), List(7) { b.u8(5 + it) })
    }
    return MapBuildings(List(UNIT_TYPES) { from.u8(it) and 1 != 0 }, buildings)
}

/** CODES.DAT, in the order of the maps. */
internal fun levels(data: ByteArray): List<Level> = List(data.size / 10) { n ->
    val b = Bytes(data, 10 * n)
    val code = CharArray(5) { '0' + b.u8(it) }.concatToString()
    Level(code, b.u8(6), b.u8(7), b.u8(8) and 1 != 0, b.u8(8) and 2 != 0)
}
