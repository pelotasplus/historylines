package dev.pelotasplus.historyline

import dev.pelotasplus.historyline.flow.Input
import dev.pelotasplus.historyline.flow.Machine
import dev.pelotasplus.historyline.flow.Sound
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail

/** What the intro or the extro showed and played, written by ../tools/shows.py, and what a [Machine] does with the same keys. */
internal class ShowLog(private val name: String) {
    /** [time] in retraces. */
    private class Event(val what: String, val time: Double)
    private class Given(val input: Input, val events: Int, val wait: Double)

    private val rows = unpacked("shows/$name.jsonl.gz").decodeToString().trim().lines()
        .map { line -> line.replace("[", "").replace("]", "").split(", ").map { it.trim('"') } }

    /** Else the recording was stopped. */
    private val isWhole = rows.any { it[0] == "exit" }

    private val theirs = mutableListOf<Event>()
    private val inputs = mutableListOf<Given>()

    /** When each began, and its ticks. */
    private val waits = rows.filter { it[0] == "wait" }.map { it[1].toLong() / CYCLES to it[2].toInt() }

    /** The page and the colours at the beginning of each wait. */
    private val states = mutableListOf<String>()

    init {
        var page = ""
        val keys = ArrayDeque(rows.filter { it[0] == "key" }.map { takenAt(it[1].toLong()) to it })
        for (row in rows) {
            val time = row[1].toLong() / CYCLES
            while (keys.isNotEmpty() && keys.first().first <= row[1].toLong()) {
                val (at, key) = keys.removeFirst()
                val last = theirs.lastOrNull()?.time ?: 0.0
                inputs += Given(Recording.input(key)!!, visible(theirs).size, EARLIER * (at / CYCLES - last))
            }
            fun happens(what: String) = theirs.add(Event(what, time))
            when (row[0]) {
                "page" -> {
                    if (row[2] != page) happens("page ${row[2]}")
                    page = row[2]
                }
                "palette" -> FADES[row[2]]?.let(::happens)
                "music", "loop", "stop", "sample" -> happens(row.filterIndexed { n, _ -> n != 1 }.joinToString(" "))
                "wait" -> states += "$page ${row[3]}"
            }
        }
    }

    /** The emulator hands some keys over later; then the program answers at once. */
    private fun takenAt(cycle: Long): Long = if (rows.any { it[1].toLong() - cycle - LATE in 0..2000 }) cycle + LATE else cycle

    fun assertSame(machine: Machine) {
        val ours = mutableListOf<Event>()
        val seen = mutableListOf<String>()
        val waiting = ArrayDeque(inputs)
        var page = ""
        var state = ""
        var brightness = 0
        var time = 0.0
        var happened = 0
        var raw = 0
        while (!machine.isOver) {
            if (!isWhole && happened >= visible(theirs).size) break
            if (ours.size != raw) happened = visible(ours).size
            raw = ours.size
            if (time > 60_000) fail("$name does not end")
            val due = buildList {
                while (waiting.isNotEmpty()) {
                    val next = waiting.first()
                    if (happened < next.events || happened == next.events && time - (ours.lastOrNull()?.time ?: 0.0) < next.wait) break
                    add(waiting.removeFirst().input)
                }
            }
            for (sound in machine.step(due)) words(sound)?.let { ours += Event(it, time) }
            time++
            if (machine.isOver) break
            val now = hash(machine.page.pixels)
            if (now != page) ours += Event("page $now", time)
            page = now
            if (machine.brightness != brightness) FADES["${machine.brightness}"]?.let { ours += Event(it, time) }
            brightness = machine.brightness
            val colours = "$page ${hash(vga(machine.colours))}"
            if (colours != state) seen += colours
            state = colours
        }
        // The black page after it, where the original has the text screen.
        if (isWhole && ours.last().what.startsWith("page")) ours.removeLast()
        val (mine, original) = listOf(ours, theirs).map(::visible)
        same(mine, original)
        follow(seen)
        pace(mine, original)
        waits(mine, original)
        if (name.startsWith("show-intro")) musicSeconds(mine, original, listOf(0x10, 0x36, 0x56))
    }

    /** Of the pages in the dark only the one that is faded in can be seen. */
    private fun visible(events: List<Event>): List<Event> {
        val out = mutableListOf<Event>()
        for (event in events) {
            if (event.what == "bright") {
                val dark = out.drop(out.indexOfLast { it.what == "dark" } + 1)
                out -= dark.filter { it.what.startsWith("page") }.dropLast(1).toSet()
            }
            out += event
        }
        return out
    }

    private fun same(ours: List<Event>, theirs: List<Event>) {
        for (n in 0 until maxOf(ours.size, theirs.size)) {
            val (one, other) = listOf(theirs, ours).map { it.getOrNull(n)?.what }
            if (one != other) fail("$name: event $n of ${theirs.size} is $other, in the original $one, after ${theirs.take(n).takeLast(3).map { it.what }}")
        }
    }

    private fun follow(seen: List<String>) {
        var at = 0
        for ((n, state) in states.withIndex()) {
            val found = (at until seen.size).firstOrNull { seen[it] == state } ?: fail("$name: wait $n of ${states.size}: $state is not seen after $at of ${seen.size}")
            at = found
        }
    }

    private fun pace(ours: List<Event>, theirs: List<Event>) {
        val music = theirs.indexOfFirst { it.what.startsWith("music") }
        for (n in music until theirs.size) {
            val (theirTime, ourTime) = listOf(theirs, ours).map { it[n].time - it[music].time }
            assertTrue(ourTime > FASTEST * theirTime - A_WHILE && ourTime < theirTime + A_WHILE, "$name: event $n is at $ourTime, in the original at $theirTime")
        }
    }

    /** Each is at least as long as asked for. The original may need longer, to load. */
    private fun waits(ours: List<Event>, theirs: List<Event>) {
        for ((from, ticks) in waits) {
            val after = theirs.indexOfFirst { it.time > from }
            if (after < 1) continue
            val (theirTime, ourTime) = listOf(theirs, ours).map { it[after].time - it[after - 1].time }
            val least = (ticks - 2) * RETRACES_A_TICK
            if (theirTime < least) continue
            assertTrue(ourTime >= least, "$name: the wait of $ticks before event $after takes $ourTime, in the original $theirTime")
        }
    }

    /** [seconds] of the music have passed at what comes next, and not many more. */
    private fun musicSeconds(ours: List<Event>, theirs: List<Event>, seconds: List<Int>) {
        val music = theirs.indexOfFirst { it.what.startsWith("music") }
        for (second in seconds) {
            val due = second * RETRACES_A_SECOND_OF_MUSIC
            val after = theirs.indexOfFirst { it.time - theirs[music].time > due }
            if (after < 0) return
            val (theirTime, ourTime) = listOf(theirs, ours).map { it[after].time - it[music].time }
            assertTrue(ourTime >= due - 1 && ourTime <= theirTime + A_MOMENT, "$name: second $second is at $ourTime, not $due, in the original at $theirTime")
        }
    }

    private fun words(sound: Sound): String? = when (sound) {
        is Sound.InFilm -> "sample ${sound.channel} ${sound.number} ${sound.volume}"
        is Sound.Music -> "music ${sound.file} ${sound.fade}"
        is Sound.LoopMusic -> "loop ${sound.from} ${sound.to}"
        is Sound.Stop -> "stop ${sound.fade}"
        is Sound.StopChannel -> null
        else -> fail("$sound in a show")
    }

    private fun vga(colours: IntArray) = ByteArray(768) { (colours[it / 3] shr (16 - 8 * (it % 3)) and 0xFF shr 2).toByte() }

    private companion object {
        const val CYCLES = 142_681.23
        const val LATE = 1_000_000L
        const val FASTEST = 0.96
        const val A_WHILE = 40
        const val A_MOMENT = 5
        const val RETRACES_A_TICK = 0.9623
        const val RETRACES_A_SECOND_OF_MUSIC = 420 * 1705 / 1_193_182.0 * 25_175_000 / 359_200

        /** The app may be at the next page sooner: a key comes with the same one as in the original. */
        const val EARLIER = 0.7
        val FADES = mapOf("252" to "bright", "3" to "dark")
    }
}
