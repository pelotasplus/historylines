package dev.pelotasplus.historyline

import dev.pelotasplus.historyline.audio.AdlibDriver
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import kotlin.test.fail

class AdlibDriverTest {
    private class Write(val tick: Long, val register: Int, val value: Int, val seconds: Double)

    /** Its writes; time counts from the first tick. */
    private class Played(log: SoundLog) {
        val writes = mutableListOf<Write>()
        private var ticks = 0L
        private var time = 0.0
        private val driver = AdlibDriver { register, value -> writes += Write(ticks, register, value, time) }

        init {
            ticks = log.rows.first { it.kind in CALLS }.long(1)
            var theirs = 0
            for (row in log.rows.dropWhile { it.kind !in CALLS }) if (row.kind == "opl") theirs++ else if (row.kind in CALLS) {
                // The fade may interrupt a tick that has counted, but not yet written.
                while (ticks < row.long(1) && !(row.kind == "fade" && ticks == row.long(1) - 1 && writes.size == theirs)) {
                    ticks++
                    time += driver.timer / TIMER
                    driver.tick()
                }
                driver.obey(row)
            }
            val all = log.rows.count { it.kind == "opl" }
            while (writes.size < all && ticks < log.rows.last { it.kind in CALLS }.long(1) + MOST_TICKS_LATER) {
                ticks++
                time += driver.timer / TIMER
                driver.tick()
            }
        }

        private fun AdlibDriver.obey(row: SoundLog.Row) = when (row.kind) {
            "tune" -> prepare(row.int(3), SoundLog.tuneOf(row.text(4), row.int(5)), row.int(6), row.int(7))
            "start" -> start()
            "silence" -> stop(row.int(3))
            "music" -> playMusic(SoundLog.tuneOf(row.text(3)), row.int(4), row.int(5))
            "stop" -> stopMusic(row.int(3))
            "loop" -> loopMusic(row.int(3), row.int(4))
            else -> fadeStep()
        }
    }

    @Test
    fun writesWhatTheOriginalWrites() {
        for (name in SoundLog.RECORDED) {
            val log = SoundLog(name)
            val theirs = log.rows.dropWhile { it.kind !in CALLS }.filter { it.kind == "opl" }.withoutSecondSilence()
            val ours = Played(log).writes
            assertTrue(theirs.size in 100..ours.size, "$name: ${theirs.size} and ${ours.size}")
            for ((n, row) in theirs.withIndex()) {
                val (a, b) = listOf(row.int(2) to row.int(3), ours[n].register to ours[n].value)
                assertEquals(a, b, "$name, write $n at tick ${ours[n].tick}, cycle ${row.long(1)}")
            }
            val late = (1 until theirs.size).map { n ->
                (theirs[n].long(1) - theirs[n - 1].long(1)) / CYCLES - (ours[n].seconds - ours[n - 1].seconds)
            }
            assertTrue(late.min() >= -TWO_TICKS, "$name: ${late.min()}")
            assertTrue(late.count { it > TWO_TICKS } < theirs.size / 20, "$name: ${late.count { it > TWO_TICKS }} of ${theirs.size}")
        }
    }

    /** A program that ends silences the chip once more. */
    private fun List<SoundLog.Row>.withoutSecondSilence(): List<SoundLog.Row> {
        fun writes(rows: List<SoundLog.Row>) = rows.map { it.int(2) to it.int(3) }
        val last = writes(takeLast(SILENCE))
        return if (last.first() == 1 to 0 && last == writes(dropLast(SILENCE).takeLast(SILENCE))) dropLast(SILENCE) else this
    }

    @Test
    fun aFadeTakesItsTenths() {
        val driver = AdlibDriver { _, _ -> }
        driver.playMusic(SoundLog.tuneOf("mnu.adl"), fade = 4)
        assertTrue(driver.isFading)
        assertFalse(driver.isStopping)
        assertEquals(5, driver.stepsOfItsFade())
        driver.stopMusic(20)
        assertTrue(driver.isStopping)
        assertEquals(21, driver.stepsOfItsFade())
        assertFalse(driver.isStopping)
        driver.stopMusic(4)
        assertFalse(driver.isStopping, "nothing plays")
    }

    @Test
    fun musicIsAsBeforeAfterManyEffects() {
        val chips = List(2) { IntArray(256) }
        val (alone, disturbed) = chips.map { chip -> AdlibDriver { register, value -> chip[register] = value } }
        fun tick(count: Int, before: (Int) -> Unit = {}) = repeat(count) {
            before(it)
            alone.tick()
            disturbed.tick()
        }
        for (driver in listOf(alone, disturbed)) driver.playMusic(SoundLog.tuneOf("txt/zwtxt1.adl"), 0)
        tick(6000) { n ->
            if (n % 90 == 0) for (channel in 8..11) disturbed.prepare(channel, SoundLog.tuneOf("fx/explo1.adl"), 255, 1)
            if (n % 90 in 0..20) disturbed.start()
        }
        assertNotEquals(chips[0].toList(), chips[1].toList())
        for (channel in 8..11) disturbed.stop(channel)
        tick(6000)
        assertEquals(chips[0].toList(), chips[1].toList())
    }

    /** The seconds at which the menu's music, 140 seconds of 0.6 s, sets all its instruments. */
    private fun beginnings(loop: AdlibDriver.() -> Unit): List<Int> {
        var instruments = 0
        val driver = AdlibDriver { register, value -> if (register == 1 && value == 0x20) instruments++ }
        driver.playMusic(SoundLog.tuneOf("mnu.adl"), 0)
        driver.loop()
        return (0 until 200 * TICKS_A_SECOND).filter {
            instruments = 0
            driver.tick()
            instruments >= SoundLog.tuneOf("mnu.adl").header[2]
        }.map { it / TICKS_A_SECOND }
    }

    @Test
    fun theMusicGoesRoundBetweenTwoPlaces() = assertEquals(listOf(0, 60, 114, 168), beginnings { loopMusic(10, 100) })

    @Test
    fun aLoopBeyondTheEndIsNone() {
        assertEquals(listOf(0, 84, 168), beginnings {})
        assertEquals(listOf(0, 84, 168), beginnings { loopMusic(10, 141) })
    }

    @Test
    fun aSecondPieceHasNoLoopOfTheFirst() = assertEquals(
        listOf(0, 84, 168),
        beginnings {
            loopMusic(10, 100)
            playMusic(SoundLog.tuneOf("mnu.adl"), 0)
        },
    )

    @Test
    fun aLoopWithoutMusicIsNone() = AdlibDriver { _, _ -> fail() }.loopMusic(1, 2)

    private fun AdlibDriver.stepsOfItsFade(): Int {
        var steps = 0
        while (isFading) {
            fadeStep()
            steps++
        }
        return steps
    }

    private companion object {
        val CALLS = setOf("tune", "start", "silence", "music", "stop", "loop", "fade")
        const val TICKS_A_SECOND = 700
        const val TIMER = 1_193_182.0
        const val CYCLES = 10_000_000.0
        const val SILENCE = 20
        const val MOST_TICKS_LATER = 200_000

        /** The original may be later: the PC misses ticks while the game keeps the interrupts off. */
        const val TWO_TICKS = 2 * 0x1843 / TIMER
    }
}
