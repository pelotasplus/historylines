package dev.pelotasplus.historyline.data

class Best(val score: Int, val name: String)

private const val ENTRIES = 4
private const val NAME = 6
private const val MOST = 0x7EF4

/** nn.HI: always four, in the order of the file; empty ones without a file. */
internal fun bestList(data: ByteArray?): List<Best> {
    if (data == null || data.size < ENTRIES * (4 + NAME)) return List(ENTRIES) { Best(0, "LEER") }
    val from = Bytes(data)
    return List(ENTRIES) { n ->
        Best(from.i32(4 * n).coerceIn(0, MOST), cp437(from.copy(4 * ENTRIES + NAME * n, NAME)))
    }
}
