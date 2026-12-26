package dev.pelotasplus.historyline

import dev.pelotasplus.historyline.audio.AdlibDriver
import dev.pelotasplus.historyline.audio.Opl2
import dev.pelotasplus.historyline.audio.SoundCard
import dev.pelotasplus.historyline.audio.SoundOrder
import dev.pelotasplus.historyline.audio.SoundRenderer
import dev.pelotasplus.historyline.audio.stillWanted
import dev.pelotasplus.historyline.data.Sample
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SoundCardTest {
    private val card = SoundCard()

    private fun give(vararg orders: SoundOrder) = card.give(orders.toList())
    private fun music(file: String = "ongame2.adl", fade: Int = 0) = SoundOrder.PlayMusic(SoundLog.tuneOf(file), fade)
    private fun steady(length: Int) = Sample(10_000, length, 0, ByteArray(length) { 100 })
    private fun play(sample: Sample, times: Int = 1) = SoundOrder.Play(0, sample, 255, times, 0x200)

    private fun loudness(seconds: Double, rate: Int = Opl2.RATE, next: () -> Float = card::next): Double {
        val count = (rate * seconds).roundToInt()
        var sum = 0.0
        repeat(count) { next().let { sum += it * it } }
        return sqrt(sum / count)
    }

    // ---- loudness

    /** Of the calls of a recording at their times. */
    private fun peakOf(name: String, isWanted: (SoundLog.Row) -> Boolean): Float {
        val rows = SoundLog(name).rows.filter { it.kind in ORDERS && isWanted(it) }
        val card = SoundCard()
        val renderer = SoundRenderer(card, RATE)
        var peak = 0f
        var at = rows.first().long(2)
        for (row in rows) {
            repeat(((row.long(2) - at) * RATE / CYCLES).toInt()) { peak = maxOf(peak, abs(renderer.next())) }
            at = row.long(2)
            card.give(listOf(orderOf(row)))
        }
        repeat(2 * RATE) { peak = maxOf(peak, abs(renderer.next())) }
        return peak
    }

    private fun orderOf(row: SoundLog.Row): SoundOrder = when (row.kind) {
        "tune" -> SoundOrder.PlayTune(row.int(3), SoundLog.tuneOf(row.text(4), row.int(5)), row.int(6))
        "sample" -> SoundOrder.Play(row.int(3), SoundLog.sampleOf(row.text(4), row.int(5)), row.int(6), row.int(7), row.int(8))
        "start" -> SoundOrder.Start
        "silence" -> SoundOrder.Silence(row.int(3))
        "music" -> music(row.text(3), row.int(4))
        "loop" -> SoundOrder.LoopMusic(row.int(3), row.int(4))
        else -> SoundOrder.StopMusic(row.int(3))
    }

    @Test
    fun nothingClips() {
        val peaks = (SoundLog.RECORDED - "sound-many").parallelStream().map { it to peakOf(it) { true } }.toList()
        val samples = listOf("way-destroyed", "scenes-a", "battle-fight", "battle-fight-sea").parallelStream()
            .map { name -> "$name, samples" to peakOf(name) { it.kind in setOf("sample", "start", "silence") } }.toList()
        val music = MUSIC.parallelStream().map { file ->
            val card = SoundCard().apply { give(listOf(music(file))) }
            val renderer = SoundRenderer(card, RATE)
            file to (0 until 100 * RATE).maxOf { abs(renderer.next()) }
        }.toList()
        val all = peaks + samples + music
        for ((name, peak) in all) assertTrue(peak in 0.1f..0.99f, "$name peaks at $peak")
        assertTrue(samples.maxOf { it.second } > 0.95f && peaks.maxOf { it.second } > 0.95f, "$all")
    }

    // ---- the same at every rate

    @Test
    fun theSameAtEveryRate() {
        val rates = listOf(Opl2.RATE, 44_100, 48_000, 96_000, 192_000)
        val loud = rates.map { rate ->
            val renderer = SoundRenderer(SoundCard().apply { give(listOf(music())) }, rate)
            loudness(5.0, rate, renderer::next)
        }
        for ((rate, level) in rates.zip(loud)) assertEquals(loud[0], level, loud[0] * 0.02, "$rate")
        for (rate in rates) {
            val tone = Sample(10_000, 20_000, 0, ByteArray(20_000) { (100 * sin(2 * PI * 500 * it / 10_000)).toInt().toByte() })
            val renderer = SoundRenderer(SoundCard().apply { give(listOf(play(tone), SoundOrder.Start)) }, rate)
            val heard = List(rate) { renderer.next() }
            assertEquals(500.0, waves(heard).toDouble(), 2.0, "$rate")
        }
    }

    private fun waves(heard: List<Float>): Int {
        val top = heard.max() / 2
        var isUp = false
        return heard.count { (!isUp && it > top).also { _ -> isUp = if (isUp) it > -top else it > top } }
    }

    @Test
    fun aSampleTakesItsTimeAndThenThereIsSilence() {
        for (rate in listOf(44_100, 192_000)) {
            val renderer = SoundRenderer(SoundCard().apply { give(listOf(play(steady(20_480)), SoundOrder.Start)) }, rate)
            val heard = List(4 * rate) { renderer.next() }
            val length = heard.indexOfLast { it != 0f } / rate.toDouble()
            assertTrue(length in 2.048..2.048 + 0.103, "$length s at $rate")
        }
    }

    // ---- fades

    @Test
    fun aFadeTakesItsTime() {
        give(music())
        val loud = loudness(2.0)
        give(SoundOrder.StopMusic(20))
        loudness(0.9)
        val half = loudness(0.2)
        assertTrue(half in loud / 20..loud / 1.5, "$loud, $half")
        loudness(0.75)
        assertTrue(loudness(0.1) < loud / 20)
        loudness(0.1)
        assertTrue(loudness(1.0) < loud / 20)
    }

    @Test
    fun whatWaitsComesATenthAfterTheLastStep() {
        for (steps in listOf(4, 20)) {
            val card = SoundCard()
            card.give(listOf(music(fade = 50), SoundOrder.StopMusic(steps), play(steady(60_000)), SoundOrder.Start))
            val seconds = generateSequence { card.next() }.indexOfFirst { it > 0.2f } / Opl2.RATE.toDouble()
            assertEquals((steps + 1) / 10.0, seconds, 0.01)
        }
    }

    /** Compared with the driver's ticks at their times. */
    @Test
    fun musicHasItsTempo() {
        val chip = Opl2()
        val driver = AdlibDriver(chip::write).apply { playMusic(SoundLog.tuneOf("mnu.adl"), 0) }
        give(music("mnu.adl"))
        var nextTick = driver.timer / 1_193_182.0
        var both = 0.0
        var ours = 0.0
        var theirs = 0.0
        for (n in 1..20 * Opl2.RATE) {
            while (n / Opl2.RATE.toDouble() >= nextTick) {
                driver.tick()
                nextTick += driver.timer / 1_193_182.0
            }
            val a = card.next().toDouble()
            val b = chip.next().toDouble()
            both += a * b
            ours += a * a
            theirs += b * b
        }
        assertTrue(both / sqrt(ours * theirs) > 0.99, "${both / sqrt(ours * theirs)}")
    }

    @Test
    fun anEffectWhileTheMusicRisesIsHeardAtOnce() {
        give(music(fade = 20))
        loudness(0.02)
        val alone = loudness(0.3)
        val other = SoundCard()
        other.give(listOf(music(fade = 20)))
        loudness(0.02, next = other::next)
        other.give(listOf(SoundOrder.PlayTune(8, SoundLog.tuneOf("mnu.afx", 1), 255), SoundOrder.Start))
        assertTrue(loudness(0.3, next = other::next) > 3 * alone)
    }

    @Test
    fun whatFollowsAFadeWaits() {
        give(music())
        loudness(1.0)
        give(SoundOrder.StopMusic(20))
        loudness(1.0)
        give(play(steady(60_000)), SoundOrder.Start)
        assertTrue(loudness(0.5) < 0.05, "still waits")
        loudness(0.7)
        assertTrue(loudness(0.5) > 0.1, "then it is heard")
    }

    @Test
    fun aStopDropsWhatWaitedButNoSilence() {
        give(music(), play(steady(200_000), times = 0), SoundOrder.Start)
        loudness(1.0)
        give(SoundOrder.StopMusic(10))
        give(SoundOrder.Silence(0), music("mnu.adl"), SoundOrder.PlayTune(8, SoundLog.tuneOf("mnu.afx", 1), 255), SoundOrder.Start)
        give(SoundOrder.StopMusic(4))
        loudness(2.0)
        assertEquals(0.0, loudness(2.0), 0.01)
    }

    @Test
    fun stillWantedKeepsNoEffects() {
        val last = music("mnu.adl")
        val orders = listOf(
            music(), play(steady(10)), SoundOrder.Start, SoundOrder.Silence(3), SoundOrder.StopMusic(4), last,
            SoundOrder.PlayTune(8, SoundLog.tuneOf("mnu.afx", 1), 255), SoundOrder.Start,
        )
        assertEquals(listOf(SoundOrder.Silence(3), last), orders.stillWanted())
        assertEquals(listOf<SoundOrder>(SoundOrder.StopMusic(4)), (orders + SoundOrder.StopMusic(4)).stillWanted().drop(1))
        assertEquals(emptyList(), listOf(SoundOrder.Start).stillWanted())
    }

    @Test
    fun theLoopComesWithTheMusicThatWaited() {
        val begun = listOf(music("intro/intro.adl"), SoundOrder.LoopMusic(1, 9), play(steady(10)))
        assertEquals(begun.take(2), begun.stillWanted())
        assertEquals(listOf<SoundOrder>(SoundOrder.StopMusic(4)), (begun + SoundOrder.StopMusic(4)).stillWanted())
        val next = music("mnu.adl")
        assertEquals(listOf<SoundOrder>(next), (begun + next).stillWanted())
        assertEquals(listOf<SoundOrder>(SoundOrder.LoopMusic(1, 9)), listOf(SoundOrder.LoopMusic(1, 9)).stillWanted())
    }

    private companion object {
        const val RATE = 48_000
        const val CYCLES = 10_000_000
        val ORDERS = setOf("tune", "sample", "start", "silence", "music", "stop", "loop")
        val MUSIC = listOf(
            "mnu.adl", "ongame1.adl", "ongame2.adl", "ongame3.adl", "zwi/sieg.adl", "zwi/oger.adl", "zwi/ofra.adl", "zwi/depot.adl",
            "txt/zwtxt1.adl", "txt/zwtxt2.adl", "mnuhi.adl", "intro/intro.adl", "extro/extro1.adl", "extro/credits1.adl",
        )
    }
}
