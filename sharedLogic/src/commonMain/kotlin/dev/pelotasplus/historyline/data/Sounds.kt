package dev.pelotasplus.historyline.data

/** Music or an effect for the AdLib; the events of [track] are in MUSIC of historyline.chani. */
class Tune(val header: ByteArray, val track: ByteArray) {
    /** In ticks, by the count of its composer: 0.6 s in the music of the intro. */
    val second: Int get() = Bytes(header).u16(6)

    /** The period of a tick in 1/1193182 s. */
    val tempo: Int get() = Bytes(header).u16(8)
}

/** Signed 8-bit samples: [once] of them, then [repeat] again and again. */
class Sample(val rate: Int, val once: Int, val repeat: Int, val pcm: ByteArray)

private fun damaged(): Nothing = throw ImportException("A sound is damaged.")

internal fun tune(data: ByteArray): Tune {
    val from = Bytes(data)
    if (from.ascii(0, 4) != "ADLX") damaged()
    var p = 8
    fun chunk(name: String): ByteArray {
        if (from.ascii(p, 4) != name) damaged()
        val content = from.copy(p + 8, from.be32(p + 4))
        p += 8 + content.size
        return content
    }
    val header = chunk("AHDR")
    chunk("IMAP")
    if (from.ascii(p, 4) != "TRCK") damaged()
    return Tune(header, from.at(p + 8).let { it.copy(0, it.size) })
}

/** IFF "FORM....8SVX". */
internal fun sample(data: ByteArray): Sample {
    val from = Bytes(data)
    if (from.ascii(0, 4) != "FORM" || from.ascii(8, 4) != "8SVX") damaged()
    val end = minOf(data.size.toLong(), 8L + from.be32(4))
    var header: Bytes? = null
    var body: ByteArray? = null
    var p = 12
    while (p + 8 <= end) {
        val size = from.be32(p + 4)
        when (from.ascii(p, 4)) {
            "VHDR" -> header = from.at(p + 8)
            "BODY" -> body = from.copy(p + 8, size)
        }
        if (size !in 0..data.size) damaged()
        p += 8 + size + (size and 1)
    }
    if (header == null || body == null) damaged()
    return Sample(header.be16(12), header.be32(0), header.be32(4), body)
}

/** Name and content of each sound; a file that is a single sound gives one without a name. */
internal fun soundItems(data: ByteArray): List<Pair<String, ByteArray>> {
    val from = Bytes(data)
    if (from.ascii(0, 4) in listOf("FORM", "ADLX")) return listOf("" to data)
    val index = from.i32(0)
    if (index !in 4..data.size) damaged()
    return (index..data.size - 12 step 12).map {
        val place = from.i32(it + 8)
        cp437(from.copy(it, 8)) to from.copy(place, from.at(place).be32(4) + 8)
    }
}
