package dev.pelotasplus.historyline.data

/** The file is not one we can read. The message is shown to the player. */
class ImportException(message: String) : Exception(message)

/** Little-endian view of [data] starting at [base]. */
internal class Bytes(private val data: ByteArray, private val base: Int = 0) {
    val size: Int get() = maxOf(data.size - base, 0)

    fun at(offset: Int) = Bytes(data, base + offset)

    // Explicit: an array overrun on Wasm is a trap, not an exception.
    fun u8(o: Int): Int {
        if (base + o !in data.indices) tooShort()
        return data[base + o].toInt() and 0xFF
    }

    fun s8(o: Int): Int = u8(o).toByte().toInt()
    fun u16(o: Int): Int = u8(o) or (u8(o + 1) shl 8)
    fun s16(o: Int): Int = u16(o).toShort().toInt()
    fun i32(o: Int): Int = u16(o) or (u16(o + 2) shl 16)
    fun be16(o: Int): Int = (u8(o) shl 8) or u8(o + 1)
    fun be32(o: Int): Int = (be16(o) shl 16) or be16(o + 2)
    fun ascii(o: Int, n: Int): String = CharArray(n) { u8(o + it).toChar() }.concatToString()

    fun copy(o: Int, n: Int): ByteArray {
        val from = base.toLong() + o
        if (n < 0 || from < 0 || from + n > data.size) tooShort()
        return data.copyOfRange(from.toInt(), from.toInt() + n)
    }

    private fun tooShort(): Nothing = throw ImportException("The file ends too early.")
}
