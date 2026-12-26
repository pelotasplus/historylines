package dev.pelotasplus.historyline

import dev.pelotasplus.historyline.data.Sample
import dev.pelotasplus.historyline.data.SequenceParts
import dev.pelotasplus.historyline.data.Tune
import dev.pelotasplus.historyline.data.sample
import dev.pelotasplus.historyline.data.soundItems
import dev.pelotasplus.historyline.data.tune
import dev.pelotasplus.historyline.flow.Sound
import java.util.Collections
import kotlin.test.assertTrue
import kotlin.test.fail

/** What the original's sound driver was told and did, see ../tools/sounds.py. */
internal class SoundLog(private val name: String) {
    class Row(val cells: List<String>) {
        val kind get() = cells[0]
        fun int(n: Int) = cells[n].toInt()
        fun long(n: Int) = cells[n].toLong()
        fun text(n: Int) = cells[n]
    }

    val rows: List<Row> = unpacked("sound/$name.jsonl.gz").decodeToString().trim().lines()
        .map { line -> Row(line.replace("[", "").replace("]", "").split(", ").map { it.trim('"') }) }

    /** What the app has [heard], up to [end] where the recording ends, must be a part of what the original was told, without a gap. */
    fun assertHas(heard: List<Sound>, end: Int = heard.size) {
        val ours = heard.take(end).mapNotNull(::words)
        val calls = rows.drop(rows.indexOfFirst { it.kind == "frames" } + 1).filter { it.kind != "opl" && it.kind != "buffer" }
        val theirs = calls.mapIndexedNotNull { n, row ->
            when (row.kind) {
                "silence" -> {
                    val startsOthers = calls.getOrNull(n + 1)?.let { it.kind == "start" && it.long(2) - row.long(2) < AT_ONCE } == true
                    "silence ${row.int(3)} $startsOthers"
                }
                "tune", "sample", "music", "stop", "loop" -> "${row.text(0)} ${row.cells.drop(3).joinToString(" ")}"
                else -> null
            }
        }
        assertTrue(ours.isNotEmpty(), "$name is silent")
        if (Collections.indexOfSubList(theirs, ours) >= 0) return
        val from = theirs.indices.maxBy { start -> ours.indices.takeWhile { ours[it] == theirs.getOrNull(start + it) }.size }
        val same = ours.indices.takeWhile { ours[it] == theirs.getOrNull(from + it) }.size
        fail("$name: sound $same of ${ours.size} is ${ours[same]}, in the original ${theirs.getOrNull(from + same)}, after ${ours.take(same).takeLast(3)}")
    }

    private fun words(sound: Sound): String? = when (sound) {
        is Sound.Effect -> "tune ${sound.channel} mnu.afx ${sound.number} ${sound.volume} 1"
        is Sound.Music -> "music ${sound.file} ${sound.fade} 255"
        is Sound.InFilm -> if (sound.channel < 8) "sample ${sound.channel} ${sound.file} ${sound.number} ${sound.volume} ${sound.times} 512" else null
        is Sound.InFight -> effects[sound.effect].let {
            "sample ${sound.channel} fx/${it.sample.trim().lowercase()}.sfx 0 ${sound.volume} ${sound.times} ${it.rate}"
        }
        is Sound.LoopMusic -> "loop ${sound.from} ${sound.to}"
        is Sound.StopChannel -> "silence ${sound.channel} ${sound.startsOthers}"
        is Sound.Stop -> "stop ${sound.fade}"
    }

    companion object {
        /** In cycles. */
        private const val AT_ONCE = 1000
        private val effects by lazy { SequenceParts(Original.files).effects }
        val SHOWS = listOf("show-intro", "show-extro", "show-intro-esc", "show-intro-esc-bang", "show-intro-esc-scroll", "show-extro-esc")
        val RECORDED = listOf(
            "menu", "flow-code", "way-name", "way-won", "way-destroyed", "way-lost", "way-paper-21", "way-new-14",
            "scenes-a", "scenes-b", "battle-keys", "battle-turn", "battle-depot", "battle-fight", "battle-fight-sea",
            "battle-fight-last", "sound-many",
        ) + SHOWS
        private val items = mutableMapOf<String, List<ByteArray>>()

        private fun item(file: String, number: Int) = synchronized(items) {
            items.getOrPut(file) { soundItems(Original.loaded(file)).map { it.second } }[number]
        }

        fun tuneOf(file: String, number: Int = 0): Tune = tune(item(file, number))
        fun sampleOf(file: String, number: Int = 0): Sample = sample(item(file, number))
    }
}
