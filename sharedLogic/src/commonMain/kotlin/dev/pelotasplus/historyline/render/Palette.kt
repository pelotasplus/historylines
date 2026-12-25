package dev.pelotasplus.historyline.render

/** 256 colours of three times 8 bits, of which the VGA shows 6. */
class Palette(private val rgb8: ByteArray) {
    fun vga(brightness: Int): ByteArray = ByteArray(rgb8.size) { ((rgb8[it].toInt() and 0xFF) * brightness shr 10).toByte() }

    fun argb(brightness: Int = FULL): IntArray {
        val parts = vga(brightness)
        fun part(at: Int): Int = parts[at].toInt().let { (it shl 2) or (it shr 4) }
        return IntArray(256) { (0xFF shl 24) or (part(3 * it) shl 16) or (part(3 * it + 1) shl 8) or part(3 * it + 2) }
    }

    companion object {
        /** Where the original's fades end. */
        const val FULL = 0xFC

        /** For pictures it shows without a fade. */
        const val AT_ONCE = 0xFF
    }
}
