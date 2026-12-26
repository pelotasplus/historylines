package dev.pelotasplus.historyline.ui

import dev.pelotasplus.historyline.audio.SoundOrder
import dev.pelotasplus.historyline.data.Sample
import java.lang.reflect.Proxy
import java.util.concurrent.CopyOnWriteArrayList
import javax.sound.sampled.SourceDataLine
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LineSpeakerTest {
    /** A device that takes 10 ms for each write. */
    private class Device(private val write: (length: Int) -> Int = { it }) {
        val calls = CopyOnWriteArrayList<String>()

        @Volatile
        var loudest = 0
        val writes get() = calls.count { it == "write" }

        val line = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(SourceDataLine::class.java)) { _, method, given ->
            calls += method.name
            if (method.name != "write") return@newProxyInstance null
            Thread.sleep(10)
            val bytes = given[0] as ByteArray
            loudest = maxOf(loudest, bytes.filterIndexed { n, _ -> n % 2 == 1 }.maxOf { it.toInt() })
            write(given[2] as Int)
        } as SourceDataLine

        fun until(what: String, test: () -> Boolean) {
            repeat(500) {
                if (test()) return
                Thread.sleep(10)
            }
            error("$what does not happen: $calls")
        }
    }

    private val loud = listOf(
        SoundOrder.Play(0, Sample(10_000, 20_000, 0, ByteArray(20_000) { 100 }), 255, 0, 0x200),
        SoundOrder.Start,
    )

    @Test
    fun offMeansNothingIsWritten() {
        val device = Device()
        val speaker = LineSpeaker(device.line)
        speaker.give(loud)
        Thread.sleep(100)
        assertEquals(0, device.writes)
        speaker.isOn = true
        device.until("sound") { device.loudest > 30 }
        speaker.isOn = false
        device.until("the pause") { device.calls.lastOrNull() == "stop" }
        val writes = device.writes
        Thread.sleep(100)
        assertEquals(writes, device.writes)
        speaker.isOn = true
        device.until("going on") { device.writes > writes }
        speaker.close()
        device.until("the end") { device.calls.lastOrNull() == "close" }
    }

    @Test
    fun aFailingDeviceEndsTheThread() {
        for (failure in listOf<(Int) -> Int>({ 0 }, { error("gone") })) {
            val device = Device(failure)
            var problems = 0
            val speaker = LineSpeaker(device.line) { problems++ }
            speaker.isOn = true
            device.until("the end") { device.calls.lastOrNull() == "close" }
            speaker.give(loud)
            speaker.isOn = false
            speaker.close()
            assertEquals(1, device.writes)
            assertEquals(1, problems)
        }
    }

    @Test
    fun closedWhileItIsOff() {
        val device = Device()
        LineSpeaker(device.line).close()
        device.until("the end") { device.calls.lastOrNull() == "close" }
        assertTrue(device.writes == 0)
    }
}
