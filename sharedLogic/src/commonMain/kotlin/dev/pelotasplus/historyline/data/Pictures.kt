package dev.pelotasplus.historyline.data

/** Colour numbers row by row. [key] is left out when it is drawn, [x] and [y] are added to the place. */
class Picture(
    val name: String,
    val key: Int,
    val x: Int,
    val y: Int,
    val width: Int,
    val height: Int,
    val pixels: ByteArray,
)

/** A whole picture with its own 256 [colours] of three times 8 bits. */
class Screen(val width: Int, val height: Int, val colours: ByteArray, val pixels: ByteArray)

private const val COLOURS = 768
private const val LARGEST = 1_000_000

private fun damaged(): Nothing = throw ImportException("A picture is damaged.")

private fun area(width: Int, height: Int): Int =
    if (width.toLong() * height <= LARGEST) width * height else damaged()

/** IFF "FORM....PBM ". */
internal fun screen(data: ByteArray): Screen {
    val from = Bytes(data)
    if (from.ascii(0, 4) != "FORM" || from.ascii(8, 4) != "PBM ") damaged()
    val chunks = mutableMapOf<String, Bytes>()
    var p = 12
    while (p + 8 <= data.size) {
        val size = from.be32(p + 4)
        if (size !in 0..data.size) damaged()
        chunks[from.ascii(p, 4)] = from.at(p + 8)
        p += 8 + size + (size and 1)
    }
    val header = chunks["BMHD"] ?: damaged()
    val width = header.be16(0)
    val height = header.be16(2)
    if (header.u8(8) != 8 || header.u8(10) != 1) damaged()
    return Screen(width, height, (chunks["CMAP"] ?: damaged()).copy(0, COLOURS), packBits(chunks["BODY"] ?: damaged(), area(width, height)))
}

private fun packBits(from: Bytes, size: Int): ByteArray {
    val out = ByteArray(size)
    var p = 0
    var n = 0
    while (n < size) {
        val code = from.u8(p++)
        val isRun = code >= 128
        repeat(minOf(if (isRun) 257 - code else code + 1, size - n)) {
            out[n++] = from.u8(if (isRun) p else p++).toByte()
        }
        if (isRun) p++
    }
    return out
}

/** An item of a library; its three layouts are in LIBRARIES of historyline.chani. */
internal fun picture(data: ByteArray, name: String = ""): Picture {
    val from = Bytes(data)
    if (from.ascii(8, 4) == "    " && from.size >= 26 && from.ascii(22, 4) == "BODY") {
        val width = from.u16(18)
        val height = from.u16(20)
        return Picture(name, from.u16(12), from.s16(14), from.s16(16), width, height, from.copy(26, area(width, height)))
    }
    val width = from.u16(14)
    val height = from.u16(16)
    val stored = from.at(18)
    val pixels = if (from.u8(9) == 0x50) halfBytes(stored, width, height) else planes(stored, width, height, width, 1)
    return Picture(name, from.u8(8), from.s16(10), from.s16(12), width, height, pixels)
}

private fun halfBytes(stored: Bytes, width: Int, height: Int): ByteArray =
    planes(stored, width, height, (width + 7 and 3.inv()) / 8 * 8, 2)

/** Plane 0 of the whole picture comes first, then 1, 2 and 3; rows are [stride] pixels, [each] of them in a byte. */
private fun planes(stored: Bytes, width: Int, height: Int, stride: Int, each: Int): ByteArray {
    val out = ByteArray(area(width, height))
    var p = 0
    for (plane in 0..3) {
        for (row in 0 until height) {
            for ((n, x) in (plane until stride step 4).withIndex()) {
                val value = stored.u8(p + n / each)
                val pixel = if (each == 1) value else if (n % 2 == 0) value shr 4 else value and 15
                if (x < width) out[row * width + x] = pixel.toByte()
            }
            p += (stride - plane + 3) / 4 / each
        }
    }
    return out
}

internal fun GameFiles.pictures(library: String): List<Picture> = Library(read(library)).pictures()

/** Those of [library] in the order of the file [names]. */
internal fun GameFiles.pictures(names: String, library: String): List<Picture> {
    val byName = pictures(library).associateBy { it.name }
    return names(read(names)).map(byName::getValue)
}

/** Named items; not all libraries hold pictures. */
internal class Library(data: ByteArray) {
    private class Entry(val name: String, val start: Int)

    private val from = Bytes(data)
    private val index = from.i32(0)
    private val entries: List<Entry>
    private val ends: List<Int>

    init {
        if (index !in 5 until data.size || (data.size - index) % ENTRY != 0) throw ImportException("A library is damaged.")
        entries = (index until data.size step ENTRY).map { Entry(cp437(from.copy(it, 8)), from.i32(it + 8)) }
        ends = (entries.map { it.start } + index).distinct().sorted()
    }

    val names: List<String> get() = entries.map { it.name }

    fun item(index: Int): ByteArray {
        val start = entries[index].start
        val end = ends.firstOrNull { it > start } ?: throw ImportException("A library is damaged.")
        val body = from.copy(start, end - start)
        return if (Tpwm.isPacked(body)) Tpwm.unpack(body).data else body
    }

    /** The picture that begins at [start] of the file. */
    fun picture(start: Int): Picture {
        val index = entries.indexOfFirst { it.start == start }
        if (index < 0) throw ImportException("A library is damaged.")
        return picture(item(index), entries[index].name)
    }

    fun pictures(): List<Picture> = entries.indices.map { picture(item(it), entries[it].name) }

    private companion object {
        const val ENTRY = 12
    }
}
