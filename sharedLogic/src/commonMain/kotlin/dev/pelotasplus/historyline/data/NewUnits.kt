package dev.pelotasplus.historyline.data

/** What is shown before a battle in which there are new weapons, see THE NEW UNITS in historyline.chani. */
internal sealed interface NewUnitPage {
    class Side(val month: Int, val year: Int, val isFrench: Boolean) : NewUnitPage
    class Unit(val type: Int, val colour: Int, val lines: List<ByteArray>) : NewUnitPage
}

private const val LEVELS_OF_A_CAMPAIGN = 24
private const val FRENCH = 2

internal fun newUnitPages(files: GameFiles, level: Int): List<NewUnitPage> {
    if (level >= 2 * LEVELS_OF_A_CAMPAIGN) return emptyList()
    val data = Bytes(files.read("newunit.dat"))
    val start = data.u16(2 * (level % LEVELS_OF_A_CAMPAIGN))
    if (start == 0) return emptyList()
    return generateSequence(start + 4) { it + 2 }.map(data::u16).takeWhile { it != 0 }.map { at ->
        if (at <= FRENCH) NewUnitPage.Side(data.u16(start), data.u16(start + 2), at == FRENCH)
        else NewUnitPage.Unit(data.u16(at), data.u16(at + 2), lines(data, at + 4))
    }.toList()
}

/** Each ends with a 0, the last with two. */
private fun lines(data: Bytes, start: Int): List<ByteArray> {
    var at = start
    return buildList {
        do {
            val length = generateSequence(0) { it + 1 }.first { data.u8(at + it) == 0 }
            add(data.copy(at, length))
            at += length + 1
        } while (data.u8(at) != 0)
    }
}
