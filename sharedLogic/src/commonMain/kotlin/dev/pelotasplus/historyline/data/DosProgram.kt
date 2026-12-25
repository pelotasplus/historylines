package dev.pelotasplus.historyline.data

/** Tables inside a program, at the segments of historyline.chani. */
internal class DosProgram(file: ByteArray, private val loadSegment: Int) {
    private val image: Bytes

    init {
        val header = Bytes(file)
        if (header.ascii(0, 2) != "MZ") throw ImportException("A program is damaged.")
        image = header.at(header.u16(8) * PARAGRAPH)
    }

    fun at(segment: Int, offset: Int): Bytes = image.at((segment - loadSegment) * PARAGRAPH + offset)

    companion object {
        const val HL = 0x017C
        const val INTRO = 0x6000
        const val EXTRO = 0x8000
        private const val PARAGRAPH = 16
    }
}
