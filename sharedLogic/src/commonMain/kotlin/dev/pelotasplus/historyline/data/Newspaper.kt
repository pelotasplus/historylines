package dev.pelotasplus.historyline.data

/** One of the 48 newspapers, see THE NEWSPAPERS in historyline.chani. */
internal class Newspaper(files: GameFiles, number: Int, before: ColumnLayout.Rest = ColumnLayout.Rest()) {
    private val record = DosProgram(files.read("hl.exe"), DosProgram.HL).at(0x3966, 0x5A8 + 6 * number)
    private val name = "txt/${two(record.u8(0))}${two(record.u8(1))}"
    private val hasPictures = record.u8(3) and 4 != 0

    val page: Screen = screen(files.read("txt/h${two(record.u8(2))}.lbm"))

    /** The number of the film before it, or 0. */
    val film: Int = record.u8(4)
    val music: String = "txt/zwtxt${record.u8(5) + 1}.adl"
    val column = Column(
        files.read("$name.txt"),
        FONTS.map { TimesFont(files.read("times_$it.new"), files.read("times_$it.chr")) },
        if (hasPictures) files.pictures("$name.dat") else emptyList(),
        COLUMN_WIDTH, INK, before,
    )

    private companion object {
        val FONTS = listOf(8, 10, 12)
        const val COLUMN_WIDTH = 0x118
        const val INK = 0x10

        fun two(number: Int) = number.toString().padStart(2, '0')
    }
}
