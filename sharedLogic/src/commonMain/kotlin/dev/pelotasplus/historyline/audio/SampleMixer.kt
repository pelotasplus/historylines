package dev.pelotasplus.historyline.audio

import dev.pelotasplus.historyline.data.Sample

/**
 * The original's mixer for the Sound Blaster: eight channels, and two buffers, one of which is made while the other
 * plays. See SOUND EFFECTS in historyline.chani.
 */
internal class SampleMixer {
    private class Channel(val pcm: ByteArray, val loudness: Int, val step: Int, var times: Int) {
        val isEndless = times == 0
        val length = pcm.size and 1.inv()
        var at = 0
    }

    private class Buffer {
        val bytes = ByteArray(SIZE)
        var length = 0
    }

    private val channels = arrayOfNulls<Channel>(CHANNELS)
    private val buffers = List(2) { Buffer() }
    private var upcoming = 0
    private var playing: ByteArray? = null
    private var at = 0

    fun prepare(channel: Int, sample: Sample, volume: Int, times: Int, step: Int = ONE_BY_ONE) {
        channels[channel] = Channel(sample.pcm, minOf(volume, 255) shr 1, step, times)
    }

    /** What is played from now on; null if no channel has a sound. */
    fun start(): ByteArray? {
        if (channels.all { it == null }) return null
        upcoming = 0
        buffers[0].fill()
        return interrupt()
    }

    /** It is still heard in the buffers that are ready. */
    fun stop(channel: Int) {
        if (channel in channels.indices) channels[channel] = null
    }

    /** From -128 to 127, [RATE] a second. */
    fun next(): Int {
        if (at == playing?.size) interrupt()
        return playing?.let { (it[at++].toInt() and 0xFF) - SILENCE } ?: 0
    }

    /** At the end of a buffer: the other one is played. */
    internal fun interrupt(): ByteArray? {
        val buffer = buffers[upcoming]
        at = 0
        playing = if (buffer.length < SHORTEST) null else buffer.bytes.copyOf(buffer.length)
        if (playing != null) {
            buffer.length = 0
            upcoming = 1 - upcoming
            buffers[upcoming].fill()
        }
        return playing
    }

    private fun Buffer.fill() {
        length = 0
        if (channels.all { it == null }) return
        for (pair in 0 until SIZE / 2) {
            var first = 0
            var second = 0
            for ((n, channel) in channels.withIndex()) {
                if (channel == null) continue
                val from = channel.at * channel.step shr 8 and 0xFFFF
                if (from < channel.length) {
                    first += channel.pcm[from] * channel.loudness shr 8
                    second += (channel.pcm.getOrNull(from + 1) ?: 0) * channel.loudness shr 8
                    channel.at++
                } else if (channel.isEndless || --channel.times > 0) {
                    channel.at = 0
                } else {
                    channels[n] = null
                }
            }
            val count = channels.count { it != null }
            if (count == 0) {
                // The original counts wrong here, so the rest is what the buffer held before.
                length = SIZE / 2 + pair
                return
            }
            bytes[2 * pair] = (first / count + SILENCE).toByte()
            bytes[2 * pair + 1] = (second / count + SILENCE).toByte()
        }
        length = SIZE
    }

    companion object {
        const val RATE = 10_000
        const val CHANNELS = 8
        const val ONE_BY_ONE = 0x200
        private const val SIZE = 0x400
        private const val SHORTEST = 0x28
        private const val SILENCE = 0x7F
    }
}
