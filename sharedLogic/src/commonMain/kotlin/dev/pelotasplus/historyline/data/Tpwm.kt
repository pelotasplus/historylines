package dev.pelotasplus.historyline.data

/** The game's packing: a flag byte, then eight items, highest bit first; 0 is a byte, 1 a copy. */
internal object Tpwm {
    private const val MAGIC = "TPWM"
    private const val HEADER = 8
    private const val LARGEST = 1_000_000

    /** [end] is the offset behind the packed bytes. */
    class Unpacked(val data: ByteArray, val end: Int)

    fun isPacked(data: ByteArray, at: Int = 0): Boolean = Bytes(data, at).let { it.size >= HEADER && it.ascii(0, 4) == MAGIC }

    fun unpack(data: ByteArray, at: Int = 0): Unpacked {
        if (!isPacked(data, at)) throw ImportException("The file is not packed.")
        val from = Bytes(data)
        val size = from.i32(at + 4)
        if (size !in 0..LARGEST) throw ImportException("The file is damaged.")
        val out = ByteArray(size)
        var p = at + HEADER
        var n = 0
        while (n < size) {
            val flags = from.u8(p++)
            var bit = 0x80
            while (bit != 0 && n < size) {
                if (flags and bit == 0) {
                    out[n++] = from.u8(p++).toByte()
                } else {
                    val a = from.u8(p++)
                    val back = (a and 0xF0 shl 4) or from.u8(p++)
                    if (back !in 1..n) throw ImportException("The file is damaged.")
                    repeat(minOf((a and 15) + 3, size - n)) {
                        out[n] = out[n - back]
                        n++
                    }
                }
                bit = bit shr 1
            }
        }
        return Unpacked(out, p)
    }
}
