package dev.pelotasplus.historyline

import dev.pelotasplus.historyline.audio.SampleMixer
import dev.pelotasplus.historyline.data.Sample
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SampleMixerTest {
    private val mixer = SampleMixer()

    private fun steady(length: Int, value: Int = 100) = Sample(8000, length, 0, ByteArray(length) { value.toByte() })

    private fun take(count: Int) = List(count) { mixer.next() }

    /** The bytes of each buffer that the card was given. */
    @Test
    fun theBuffersOfFightsAndFilms() {
        for (name in SoundLog.RECORDED) {
            val mixer = SampleMixer()
            var isFirstAfterStart = false
            var count = 0
            var given: ByteArray? = null
            for (row in SoundLog(name).inEffect()) when (row.kind) {
                "sample" -> mixer.prepare(row.int(3), SoundLog.sampleOf(row.text(4), row.int(5)), row.int(6), row.int(7), row.int(8))
                "silence" -> mixer.stop(row.int(3))
                "start" -> {
                    given = mixer.start()
                    isFirstAfterStart = given != null
                }
                "buffer" -> {
                    val ours = if (isFirstAfterStart) given else mixer.interrupt()
                    assertEquals(row.text(2), ours?.toHexString(), "$name, buffer ${count++} at ${row.long(1)}")
                    isFirstAfterStart = false
                }
            }
        }
    }

    /** The end of a buffer may interrupt a call before it has changed its channel. */
    private fun SoundLog.inEffect() = rows.filter { it.kind in setOf("sample", "silence", "start", "buffer") }
        .sortedBy { if (it.kind == "buffer") it.long(1) else it.long(2) + UNTIL_THE_CHANNEL_CHANGES }

    @Test
    fun aNewSoundIsHeardAtOnce() {
        mixer.prepare(0, steady(5000), 255, 1)
        assertEquals(listOf(0, 0), take(2), "only prepared")
        mixer.start()
        assertEquals(listOf(49, 49), take(2))
        mixer.prepare(1, steady(5000, -100), 255, 1)
        mixer.start()
        assertEquals(listOf(0, 0), take(2), "half of both")
    }

    @Test
    fun aStoppedOneIsOverAfterTwoBuffers() {
        mixer.prepare(0, steady(60_000), 255, 0)
        mixer.start()
        take(10)
        mixer.stop(0)
        assertEquals(49, take(2 * 0x400 - 10).last())
        assertEquals(List(5000) { 0 }, take(5000))
    }

    @Test
    fun nothingIsLeftAtTheEnd() {
        mixer.prepare(0, steady(3000), 255, 2)
        mixer.start()
        val heard = take(20_000).dropLastWhile { it == 0 }.size
        assertTrue(heard in 6000..6000 + 0x400, "$heard")
        assertNull(mixer.interrupt())
    }

    @Test
    fun aStepOfItsOwnMakesItShorter() {
        mixer.prepare(0, steady(6001), 255, 1, step = 0x258)
        mixer.start()
        val heard = take(20_000).dropLastWhile { it == 0 }.size
        assertTrue(heard in 5120..5120 + 0x400, "$heard")
    }

    private companion object {
        const val UNTIL_THE_CHANNEL_CHANGES = 2000
    }
}
