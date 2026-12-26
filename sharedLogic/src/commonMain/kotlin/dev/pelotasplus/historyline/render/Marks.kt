package dev.pelotasplus.historyline.render

/** What is marked on the hexes, for both sides: each kind has a bit for side 0 and the next one for side 1. */
internal class Marks(size: Int) {
    enum class Kind(internal val bit: Int) { REACH(1), TARGET(4), ACTED(0x10), CHOSEN(0x40) }

    private val bytes = ByteArray(size)

    fun of(cell: Int, side: Int): Int = (bytes[cell].toInt() ushr side) and SIDE_0

    fun set(cell: Int, kind: Kind, side: Int, isOn: Boolean = true) {
        val bit = kind.bit shl side
        bytes[cell] = (if (isOn) bytes[cell].toInt() or bit else bytes[cell].toInt() and bit.inv()).toByte()
    }

    /** Of both sides, as the original keeps them. */
    fun byte(cell: Int): Int = bytes[cell].toInt() and 0xFF
    fun setByte(cell: Int, value: Int) { bytes[cell] = value.toByte() }

    fun has(cell: Int, kind: Kind, side: Int): Boolean = of(cell, side) and kind.bit != 0

    fun clear(kind: Kind, side: Int) = bytes.indices.forEach { set(it, kind, side, false) }

    fun fill(value: Int) = bytes.fill(value.toByte())

    internal companion object {
        const val SIDE_0 = 0x55
    }
}
