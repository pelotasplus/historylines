package dev.pelotasplus.historyline.data

/** Which countries of the map in the intro change their colour with a row of its text. [program]: intro.exe. */
internal class Countries(program: DosProgram) {
    /** From step [step] of its row on, each of the [ranges] of colours goes in [steps] steps to red or back. */
    class Change(val step: Int, val ranges: List<IntRange>, val turnsRed: Boolean, val steps: Int)
    class Row(val steps: Int, val changes: List<Change>)

    private val data = program.at(0x6E07, 0)
    private val ranges = List(12) { data.u8(RANGES + 2 * it)..data.u8(RANGES + 2 * it + 1) }

    /** [number]: that of the text, from 1 on. */
    fun row(number: Int): Row {
        val row = data.at(ROWS + ROW * (number - 1))
        return Row(row.u8(0), List(row.u8(1)) { n ->
            val country = data.at(COUNTRIES + COUNTRY * row.u8(2 + n))
            Change(row.u8(12 + n), List(country.u8(1)) { ranges[country.u8(2 + it)] }, country.u8(0) != 0, row.u8(22 + n))
        })
    }

    private companion object {
        const val RANGES = 0x048E
        const val COUNTRIES = 0x04A6
        const val COUNTRY = 14
        const val ROWS = 0x05B0
        const val ROW = 32
    }
}
