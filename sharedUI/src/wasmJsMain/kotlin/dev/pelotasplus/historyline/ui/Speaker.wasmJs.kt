@file:OptIn(ExperimentalWasmJsInterop::class)

package dev.pelotasplus.historyline.ui

import dev.pelotasplus.historyline.audio.SoundCard
import dev.pelotasplus.historyline.audio.SoundOrder
import dev.pelotasplus.historyline.audio.SoundRenderer
import dev.pelotasplus.historyline.audio.stillWanted
import kotlinx.browser.document
import org.khronos.webgl.Float32Array
import org.khronos.webgl.set
import kotlin.js.Promise

actual fun Speaker(): Speaker = try {
    WebSpeaker(AudioContext())
} catch (e: Throwable) { // no such thing in this browser, or too many of them
    println("No sound: ${e.message}")
    Silence
}

private const val AHEAD = 0.1 // s; a frame that takes longer is heard as a gap
private const val CHUNK = 512

/** The page's one listener for all speakers: Kotlin does not promise that a listener can be removed again. */
private object Waker {
    var speaker: WebSpeaker? = null

    init {
        // Safari starts the sound only inside the page's own event; those of Compose come too late. In the capture
        // phase, before the canvas takes them.
        for (event in listOf("pointerdown", "touchend", "click", "keydown")) document.addEventListener(event, { speaker?.wake() }, true)
    }
}

/** Renders in the frame loop, a little ahead, in short pieces that play one after the other. */
private class WebSpeaker(private val context: AudioContext) : Speaker {
    private val rate = context.sampleRate
    private val card = SoundCard()
    private val renderer = SoundRenderer(card, rate.toInt())
    private var end = 0.0

    /** Until the browser lets the sound start for the first time. Later pauses are short, and nothing is lost in them. */
    private var kept = emptyList<SoundOrder>()
    private var hasRun = false
    private var hasSounded = false

    init {
        Waker.speaker = this
    }

    override var isOn = false
        set(value) {
            field = value
            (if (value) context.resume() else context.suspend()).ignoreRefusal()
        }

    override fun give(orders: List<SoundOrder>) {
        if (hasRun) card.give(orders) else kept = (kept + orders).stillWanted()
    }

    override fun onFrame() {
        if (!isOn || context.state != RUNNING) return
        if (!hasRun) start()
        end = maxOf(end, context.currentTime)
        while (end < context.currentTime + AHEAD) {
            val buffer = context.createBuffer(1, CHUNK, rate)
            val samples = buffer.getChannelData(0)
            for (i in 0 until CHUNK) samples[i] = renderer.next()
            play(buffer, end)
            end += CHUNK / rate
        }
    }

    private fun start() {
        hasRun = true
        card.give(kept)
    }

    fun wake() {
        if (context.state != RUNNING) hasSounded = false
        if (hasSounded) return
        context.resume().ignoreRefusal()
        // Safari also wants something played.
        play(context.createBuffer(1, 1, rate), 0.0)
        hasSounded = true
    }

    private fun play(buffer: AudioBuffer, at: Double) = context.createBufferSource().run {
        this.buffer = buffer
        connect(context.destination)
        start(at)
    }

    override fun close() {
        isOn = false
        if (Waker.speaker === this) Waker.speaker = null
        context.close().ignoreRefusal()
    }

    private fun Promise<JsAny?>.ignoreRefusal() {
        catch { null }
    }

    private companion object {
        const val RUNNING = "running"
    }
}

private external class AudioContext : JsAny {
    val sampleRate: Double
    val currentTime: Double
    val state: String
    val destination: JsAny
    fun createBuffer(channels: Int, length: Int, sampleRate: Double): AudioBuffer
    fun createBufferSource(): AudioBufferSourceNode
    fun resume(): Promise<JsAny?>
    fun suspend(): Promise<JsAny?>
    fun close(): Promise<JsAny?>
}

private external interface AudioBuffer : JsAny {
    fun getChannelData(channel: Int): Float32Array
}

private external interface AudioBufferSourceNode : JsAny {
    var buffer: AudioBuffer
    fun connect(destination: JsAny)
    fun start(at: Double)
}
