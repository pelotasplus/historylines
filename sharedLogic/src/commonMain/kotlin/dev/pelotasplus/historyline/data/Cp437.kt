package dev.pelotasplus.historyline.data

private const val UPPER =
    "ÇüéâäàåçêëèïîìÄÅÉæÆôöòûùÿÖÜ¢£¥₧ƒáíóúñÑªº¿⌐¬½¼¡«»░▒▓│┤╡╢╖╕╣║╗╝╜╛┐" +
    "└┴┬├─┼╞╟╚╔╩╦╠═╬╧╨╤╥╙╘╒╓╫╪┘┌█▄▌▐▀αßΓπΣσµτΦΘΩδ∞φε∩≡±≥≤⌠⌡÷≈°∙·√ⁿ²■\u00A0"

/** A DOS text up to its first 0. */
internal fun cp437(data: ByteArray): String = buildString {
    for (b in data) {
        if (b.toInt() == 0) break
        append(if (b > 0) b.toInt().toChar() else UPPER[b + 128])
    }
}
