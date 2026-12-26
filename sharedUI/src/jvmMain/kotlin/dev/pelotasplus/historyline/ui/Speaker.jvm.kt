package dev.pelotasplus.historyline.ui

import dev.pelotasplus.historyline.audio.SoundCard
import dev.pelotasplus.historyline.audio.SoundOrder
import dev.pelotasplus.historyline.audio.SoundRenderer
import java.util.concurrent.locks.ReentrantLock
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.LineUnavailableException
import javax.sound.sampled.SourceDataLine
import kotlin.concurrent.thread
import kotlin.concurrent.withLock

actual fun Speaker(): Speaker = openLine()?.let { LineSpeaker(it) } ?: Silence

private fun openLine(): SourceDataLine? = try {
    val format = AudioFormat(RATE.toFloat(), 16, 1, true, false)
    AudioSystem.getSourceDataLine(format).apply { open(format, 2 * 5 * CHUNK) }
} catch (e: LineUnavailableException) {
    noSound(e)
} catch (e: IllegalArgumentException) { // no device at all
    noSound(e)
}

private fun noSound(e: Exception): SourceDataLine? {
    System.err.println("No sound: ${e.message}")
    return null
}

private const val RATE = 48_000
private const val CHUNK = RATE / 100 // 10 ms

/** Renders on its own thread, the only one that uses the [output]; its buffer sets the pace. */
internal class LineSpeaker(private val output: SourceDataLine, private val onFailure: (Exception) -> Unit = { noSound(it) }) : Speaker {
    private val lock = ReentrantLock()
    private val wake = lock.newCondition()
    private val card = SoundCard()
    private val renderer = SoundRenderer(card, RATE)
    private var isClosed = false

    override var isOn = false
        set(value) = lock.withLock {
            field = value
            wake.signal()
        }

    init {
        thread(name = "sound", isDaemon = true) { run() }
    }

    override fun give(orders: List<SoundOrder>) = lock.withLock { if (!isClosed) card.give(orders) }

    override fun onFrame() = Unit

    override fun close() = lock.withLock {
        isClosed = true
        wake.signal()
    }

    private fun run() {
        val bytes = ByteArray(2 * CHUNK)
        try {
            output.start()
            while (isWanted()) {
                render(bytes)
                check(output.write(bytes, 0, bytes.size) == bytes.size) { "the device takes nothing more" }
            }
        } catch (e: RuntimeException) {
            onFailure(e)
        } finally {
            close()
            output.close()
        }
    }

    /** Waits as long as it is off. */
    private fun isWanted(): Boolean {
        if (lock.withLock { !isOn && !isClosed }) {
            output.stop()
            lock.withLock { while (!isOn && !isClosed) wake.await() }
            output.start()
        }
        return lock.withLock { !isClosed }
    }

    private fun render(bytes: ByteArray) = lock.withLock {
        for (i in 0 until CHUNK) {
            val sample = (renderer.next() * Short.MAX_VALUE).toInt()
            bytes[2 * i] = sample.toByte()
            bytes[2 * i + 1] = (sample shr 8).toByte()
        }
    }
}
