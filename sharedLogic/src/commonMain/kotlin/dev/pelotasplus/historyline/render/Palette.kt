package dev.pelotasplus.historyline.render

/** 256 colours of three times 8 bits, of which the VGA shows 6. */
class Palette(private val rgb8: ByteArray) {
    fun vga(brightness: Int): ByteArray = ByteArray(rgb8.size) { (value(it) * brightness shr 10).toByte() }

    fun argb(brightness: Int = FULL): IntArray {
        val parts = vga(brightness)
        fun part(at: Int): Int = parts[at].toInt().let { (it shl 2) or (it shr 4) }
        return IntArray(256) { (0xFF shl 24) or (part(3 * it) shl 16) or (part(3 * it + 1) shl 8) or part(3 * it + 2) }
    }

    internal fun grey() = Palette(ByteArray(rgb8.size) {
        val at = it / 3 * 3
        (2 * value(at) + value(at + 1) + value(at + 2) shr 2).toByte()
    })

    /** This one, but [colours] [n] of [steps] on the way between two others. */
    internal fun with(colours: IntRange, from: Palette, to: Palette, n: Int, steps: Int) = Palette(rgb8.copyOf().also {
        for (i in 3 * colours.first..3 * colours.last + 2) it[i] = (from.value(i) + (to.value(i) - from.value(i)) * n / steps).toByte()
    })

    private fun value(at: Int) = rgb8[at].toInt() and 0xFF

    companion object {
        /** Where the original's fades end. */
        const val FULL = 0xFC

        /** For pictures it shows without a fade. */
        const val AT_ONCE = 0xFF
    }
}
