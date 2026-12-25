package dev.pelotasplus.historyline.ui

import dev.pelotasplus.historyline.flow.Machine

private const val SECOND = 1_000_000_000L
private const val STEP = Machine.RETRACE * SECOND
private const val MOST_STEPS = 8L

/** Turns display frames of any rate into the game's retraces. After a stall it drops what is too much. */
internal class RetraceClock {
    private var last: Long? = null
    private var due = 0L

    /** Steps to take at the time [nanos]. */
    fun advance(nanos: Long): Int {
        due += (nanos - (last ?: nanos)).coerceIn(0, SECOND) * Machine.RETRACES_A_SECOND
        last = nanos
        val steps = due / STEP
        due %= STEP
        return minOf(steps, MOST_STEPS).toInt()
    }
}
