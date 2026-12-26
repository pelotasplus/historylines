package dev.pelotasplus.historyline.computer

import kotlin.math.abs

/** The one generator of the original: three words. */
class Chance(a: Int, b: Int, w: Int = 0) {
    var a = a
        private set
    var b = b
        private set
    var w = w
        private set

    fun next(): Int {
        val old = a
        val mixed = a xor b
        b = a
        a = (mixed shr 1) or (w and 0x8000)
        w = (w and 0x7FFF) or (mixed and 1 shl 15)
        return old
    }

    fun between(low: Int, high: Int): Int = low + abs(next().toShort().toInt()) % (high - low + 1)

    /** The third word stays. */
    fun seedFromClock(ticks: Int) {
        a = (ticks shr 8 and 0xFFFF) or (ticks ushr 24)
        b = (ticks and 0xFFFF) xor (ticks ushr 16)
    }

    companion object {
        /** [ticks]: the counter of the BIOS, 18.2 a second since midnight. */
        fun fromClock(ticks: Int) = Chance(0, 0).apply { seedFromClock(ticks) }
    }
}
