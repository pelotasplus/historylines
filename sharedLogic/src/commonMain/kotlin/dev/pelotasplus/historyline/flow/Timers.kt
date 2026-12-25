package dev.pelotasplus.historyline.flow

/** What happens some frames later, see TIMERS in historyline.chani. */
internal class Timers {
    enum class Kind { LINE_OF_0, LINE_OF_1, STEP, HEX, KEYS, REFUSAL }

    class Timer(val kind: Kind, val due: Int, val cell: Int)

    private val running = mutableListOf<Timer>()
    private var frame = 0

    fun start(kind: Kind, frames: Int, cell: Int = 0) {
        if (running.size == MOST) return
        if (kind == Kind.LINE_OF_0 || kind == Kind.LINE_OF_1) running.removeAll { it.kind == kind }
        running += Timer(kind, frame + frames, cell)
    }

    /** Ends the frame and gives the timers that are due. */
    fun next(): List<Timer> {
        frame++
        return running.filter { it.due <= frame }.also(running::removeAll)
    }

    private companion object {
        const val MOST = 15
    }
}
