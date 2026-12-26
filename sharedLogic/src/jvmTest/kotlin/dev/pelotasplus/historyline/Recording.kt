package dev.pelotasplus.historyline

import dev.pelotasplus.historyline.data.screen
import dev.pelotasplus.historyline.flow.Input
import dev.pelotasplus.historyline.flow.Machine
import dev.pelotasplus.historyline.flow.Sound
import java.security.MessageDigest
import java.util.zip.GZIPInputStream
import kotlin.test.fail

internal fun hash(pixels: ByteArray): String =
    MessageDigest.getInstance("SHA-1").digest(pixels).joinToString("") { "%02x".format(it) }

private val blueByte by lazy { hash(screen(Original.loaded("bb.iff")).pixels) }

/** What the original showed and played, written by ../tools/flow.py, from its first picture on. */
class Recording private constructor(
    private val rows: List<List<String>>,
    private val startsInTheDark: Boolean,
    private val name: String,
) {
    /** An input, how many pages had been shown before it, and how many retraces after the last of them or the input before it. */
    private class Given(val input: Input, val pages: Int, val retraces: Int)

    /** What was on the screen before the first row is not known. */
    private val firstLight = if (startsInTheDark) rows.indexOfFirst { it[0] == "palette" && it[2] != "0" } else 0

    /** In order: "page <sha1>", "fade in", "fade out", "brightness 255", "effect 2", "music mnu.adl", "stop". */
    val happened: List<String> = words(
        rows.mapIndexedNotNull { n, row ->
            when (row[0]) {
                "page" if n < firstLight -> DARK
                "page", "effect", "music" -> "${row[0]} ${row[2]}"
                "palette" -> "$BRIGHTNESS${row[2]}"
                "stop" -> "stop"
                else -> null
            }
        },
    )

    /** After [playedOn]. */
    val heard = mutableListOf<Sound>()

    private val inputs: List<Given> = buildList {
        var before = rows[0].cycle
        for ((n, row) in rows.withIndex()) {
            val input = input(row) ?: continue
            val taken = if (input is Input.KeyDown) taken(n) ?: endOfThePaper(n) else null
            val page = rows.take(n).lastOrNull { it[0] == "page" }?.cycle ?: 0
            val retraces = (row.cycle - maxOf(before, page)) / CYCLES_A_RETRACE
            add(Given(input, rows.take(taken ?: n).count { it[0] == "page" }, if (taken != null) 0 else retraces.toInt()))
            before = row.cycle
        }
    }

    /** The row where the entry of a code takes the key of row [n]. */
    private fun taken(n: Int): Int? {
        val next = (n + 1 until rows.size).firstOrNull { rows[it][0] == "taken" || rows[it][0] == "key" && rows[it][3] == "down" }
        return next?.takeIf { rows[it][0] == "taken" }
    }

    /** Where a paper fades out after Esc in row [n]: it looks for keys only once a row of text. */
    private fun endOfThePaper(n: Int): Int? {
        if (rows[n][2] != "Escape") return null
        val next = (n + 1 until rows.size).filter { rows[it][0] != "key" }.take(3)
        return next.firstOrNull { rows[it][0] == "palette" && rows[it][2] == "255" }
    }

    fun until(word: String): Recording = Recording(rows.take(rows.indexOfFirst { it[0] == word } + 1), startsInTheDark, name)

    /** With the first frame of the battle; what a computer does after it is a matter of time. */
    fun untilTheBattle(): Recording {
        val music = rows.indexOfLast { it[0] == "music" }
        return Recording(rows.take((music until rows.size).first { rows[it][0] == "page" } + 1), startsInTheDark, name)
    }

    /** The dark page that begins the battle is already in the recording. */
    fun withoutTheBattle(): Recording = without(rows.indexOfLast { it[0] == "page" })

    fun without(row: Int): Recording = Recording(rows.filterIndexed { n, _ -> n != row }, startsInTheDark, name)
    fun with(row: Int, value: String): Recording =
        Recording(rows.mapIndexed { n, it -> if (n == row) it.take(2) + value else it }, startsInTheDark, name)
    fun exchanged(row: Int): Recording =
        Recording(rows.toMutableList().also { it[row] = rows[row + 1]; it[row + 1] = rows[row] }, startsInTheDark, name)
    fun rowOf(word: String, number: Int): Int = rows.indices.filter { rows[it][0] == word }[number]

    /** What [machine] does with the recorded inputs, in the same words, until it has done as much or 200 s have passed. */
    fun playedOn(machine: Machine): List<String> {
        val seen = mutableListOf<String>()
        var brightness = machine.brightness
        var given = 0
        var since = 0
        var isDark = startsInTheDark
        repeat(STEPS) {
            val due = mutableListOf<Input>()
            while (given < inputs.size && machine.flips >= inputs[given].pages && since >= inputs[given].retraces) {
                due += inputs[given++].input
                since = 0
            }
            since++
            val flips = machine.flips
            val sounds = machine.step(due)
            val isRecoloured = machine.brightness != brightness && machine.brightness <= 255
            // The original waits for a retrace between the two.
            if (isRecoloured && sounds.any { it is Sound.Stop }) seen += "$BRIGHTNESS${machine.brightness}"
            for (sound in sounds) {
                heard += sound
                seen += when (sound) {
                    is Sound.Effect -> "effect ${sound.number}"
                    is Sound.InFilm -> "effect ${sound.number}"
                    is Sound.Music -> "music ${sound.file}"
                    is Sound.StopChannel -> continue
                    is Sound.LoopMusic, is Sound.InFight -> error("no battle was recorded here")
                    is Sound.Stop -> "stop"
                }
            }
            if (isRecoloured && sounds.none { it is Sound.Stop }) seen += "$BRIGHTNESS${machine.brightness}"
            brightness = machine.brightness
            if (brightness > 0) isDark = false
            if (machine.flips != flips) since = 0
            if (machine.flips != flips) seen += if (isDark) DARK else "page ${hash(machine.page.pixels)}"
            if (machine.isOver || given == inputs.size && words(seen).size >= happened.size) return words(seen)
        }
        return words(seen)
    }

    /** [sounds]: how many of them are in the [SoundLog] too. */
    fun assertSameOn(machine: Machine, sounds: Int = Int.MAX_VALUE) {
        difference(playedOn(machine))?.let { fail(it) }
        if (name in SoundLog.RECORDED) SoundLog(name).assertHas(heard, sounds)
    }

    /** The first difference with what was before it, or null. */
    fun difference(ours: List<String>): String? {
        val at = (0 until maxOf(ours.size, happened.size)).firstOrNull { ours.getOrNull(it) != happened.getOrNull(it) } ?: return null
        val before = happened.subList(maxOf(at - 3, 0), at).joinToString("\n  ")
        return "No. $at of ${happened.size} is ${ours.getOrNull(at)}, in the original ${happened.getOrNull(at)}, after\n  $before"
    }

    companion object {
        private const val BRIGHTNESS = "brightness "
        private const val DARK = "page in the dark"
        private const val CYCLES_A_RETRACE = 142_681L
        private const val STEPS = 14_000

        private val SCANS = mapOf(
            "Escape" to 0x01, "Backspace" to 0x0E, "Enter" to 0x1C, "Space" to 0x39,
            "Up" to 0x48, "Left" to 0x4B, "Right" to 0x4D, "Down" to 0x50, "F1" to 0x3B,
        )
        private val LETTERS = listOf(0x02 to "1234567890", 0x10 to "QWERTYUIOP", 0x1E to "ASDFGHJKL", 0x2C to "ZXCVBNM")

        private val List<String>.cycle: Long get() = this[1].toLong()

        operator fun invoke(name: String): Recording {
            val text = GZIPInputStream(Original.capture("flow/$name.jsonl.gz").inputStream()).reader().readText()
            val rows = text.trim().lines().map { line -> line.trim('[', ']').split(", ").map { it.trim('"') } }
            val start = rows.indexOfFirst { it[0] == "page" && it[2] == blueByte }
            return Recording(rows.drop(maxOf(start, 0)), startsInTheDark = start < 0, name)
        }

        fun input(row: List<String>): Input? = when (row[0]) {
            "key" -> key(row[2], row[3] == "down")
            "mouse" -> Input.Pointer(row[2].toInt(), row[3].toInt())
            "button" -> Input.Button(row[2] == "Right", row[3] == "down")
            else -> null
        }

        private fun key(pressed: String, isDown: Boolean): Input {
            val name = if (pressed[0] == 'D' && pressed.length == 2) pressed.drop(1) else pressed
            val letters = LETTERS.find { name.length == 1 && name in it.second }
            val scan = letters?.let { it.first + it.second.indexOf(name) } ?: SCANS.getValue(name)
            val letter = if (letters != null) name.lowercase().single() else if (name == "Enter") '\r' else null
            return if (isDown) Input.KeyDown(scan, letter) else Input.KeyUp(scan)
        }

        /** Runs of brightnesses become fades. Of the pages in the dark only the one that is faded in can be seen. */
        private fun words(raw: List<String>): List<String> = buildList {
            var isDark = false
            for ((n, word) in raw.withIndex()) {
                if (word.startsWith(BRIGHTNESS)) isDark = word == "${BRIGHTNESS}3" || word == "${BRIGHTNESS}0"
                val isUnseen = isDark && word.startsWith("page ") &&
                    (n + 1 until raw.size).firstOrNull { raw[it].startsWith("page ") || raw[it].startsWith(BRIGHTNESS) }?.let { raw[it].startsWith("page ") } != false
                if (isUnseen) add(DARK)
                else if (!word.startsWith(BRIGHTNESS)) add(word)
                else if (raw.getOrNull(n + 1)?.startsWith(BRIGHTNESS) != true) {
                    add(when (word) { "${BRIGHTNESS}252" -> "fade in"; "${BRIGHTNESS}3" -> "fade out"; else -> word })
                }
            }
        }
    }
}
