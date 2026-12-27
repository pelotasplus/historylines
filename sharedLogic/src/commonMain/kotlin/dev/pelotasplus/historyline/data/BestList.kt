package dev.pelotasplus.historyline.data

/** [letters] are the six bytes of the file; behind a name the original leaves what its entry had there. */
class Best(val score: Int, val letters: ByteArray) {
    val name: String get() = cp437(letters)

    /** Nobody can type a blank. */
    internal val isNobody: Boolean get() = letters.contentEquals(NOBODY)
}

private const val ENTRIES = 4
private const val NAME = 6
internal const val LIST_SIZE = ENTRIES * (4 + NAME)
private const val MOST = 0x7EF4
private val NOBODY = "LEER \u0000".encodeToByteArray()

/** nn.HI: always four, in the order of the file; empty ones without a file. */
internal fun bestList(data: ByteArray?): List<Best> {
    if (data == null || data.size < LIST_SIZE) return List(ENTRIES) { Best(0, NOBODY) }
    val from = Bytes(data)
    return List(ENTRIES) { n ->
        Best(from.i32(4 * n).coerceIn(0, MOST), from.copy(4 * ENTRIES + NAME * n, NAME))
    }
}

/** The place of the entry that a better one replaces. */
internal fun List<Best>.lowest(): Int = indices.minBy { this[it].score }

internal fun List<Best>.with(place: Int, best: Best): List<Best> = mapIndexed { n, old -> if (n == place) best else old }

internal fun List<Best>.toBytes(): ByteArray =
    ByteArray(ENTRIES * 4) { (this[it / 4].score shr 8 * (it % 4)).toByte() } + map { it.letters }.reduce(ByteArray::plus)
