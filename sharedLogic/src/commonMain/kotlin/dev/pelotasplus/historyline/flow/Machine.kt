package dev.pelotasplus.historyline.flow

import dev.pelotasplus.historyline.data.Bytes
import dev.pelotasplus.historyline.data.DosProgram
import dev.pelotasplus.historyline.data.GameFiles
import dev.pelotasplus.historyline.data.Library
import dev.pelotasplus.historyline.data.Picture
import dev.pelotasplus.historyline.render.Framebuffer
import dev.pelotasplus.historyline.render.Palette
import kotlin.coroutines.Continuation
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.RestrictsSuspension
import kotlin.coroutines.createCoroutine
import kotlin.coroutines.intrinsics.COROUTINE_SUSPENDED
import kotlin.coroutines.intrinsics.suspendCoroutineUninterceptedOrReturn
import kotlin.coroutines.resume

sealed interface Sound {
    /** Of the AdLib, on one of the channels 8 to 11. */
    data class Effect(val number: Int, val channel: Int = 8, val volume: Int = 255) : Sound

    /** It rises for [fade] tenths of a second. */
    data class Music(val file: String, val fade: Int = 0) : Sound

    /** From now on the music goes round between these seconds of its own count, see Tune.second. */
    data class LoopMusic(val from: Int, val to: Int) : Sound

    /** [number] in the library [file]. Samples have the channels 0 to 7; on any other they are not heard. */
    data class InFilm(
        val channel: Int,
        val number: Int,
        val times: Int,
        val volume: Int,
        val file: String = "zwi/zwi.sfx",
    ) : Sound

    /** An effect of a battle sequence, see SequenceParts.effects; [volume] up to 255. */
    data class InFight(val channel: Int, val effect: Int, val volume: Int, val times: Int) : Sound

    /** [startsOthers]: the original starts the other channels again, which skips a bit of them. */
    data class StopChannel(val channel: Int, val startsOthers: Boolean = false) : Sound

    /** Of the music, which falls for [fade] tenths of a second, and of all effects of the AdLib. */
    data class Stop(val fade: Int) : Sound
}

/** What the program of a [Machine] draws on, plays and waits for. */
@RestrictsSuspension
internal class Scene(val controls: Controls) {
    /** Drawn on; [flip] shows it. */
    val page = Framebuffer()
    var palette = Palette(ByteArray(3 * 256))
        set(value) {
            field = value
            isRecoloured = true
        }
    var isPointerShown = false

    /** Instead of the pointer of the menu. */
    var hand: Picture? = null

    /** 72.8 a second; the program sets it to 0. */
    var ticks = 0

    val visible = Framebuffer()
    val sounds = mutableListOf<Sound>()
    var flips = 0
        private set
    var brightness = 0
        private set
    var isRecoloured = true
    var next: Continuation<Unit>? = null
    private var hasMusic = false

    /** In retraces. */
    var time = 0L
        private set

    fun play(sound: Sound) {
        sounds += sound
        if (sound is Sound.Music) hasMusic = true
    }

    private suspend fun retrace(): Unit = suspendCoroutineUninterceptedOrReturn {
        next = it
        time++
        COROUTINE_SUSPENDED
    }

    suspend fun retraces(count: Int) = repeat(count) { retrace() }

    suspend fun flip() {
        page.pixels.copyInto(visible.pixels)
        flips++
        retrace()
    }

    suspend fun untilTicks(count: Int) {
        while (ticks < count) retrace()
    }

    fun brightness(value: Int) {
        brightness = value
        isRecoloured = true
    }

    suspend fun fadeIn() = fade(0..0xFC step 4)

    suspend fun fadeOut() = fade(0xFF downTo 3 step 4)

    /** The original sets 256 colours for each step, one a line of the picture; a retrace has 400 such lines. */
    suspend fun fade(steps: Iterable<Int>) {
        val all = steps.toList()
        for (n in 1..(all.size * 256 + 399) / 400) {
            brightness(all[minOf(n * 400 / 256, all.size) - 1])
            retrace()
        }
    }

    /** Waits until the music has faded. */
    suspend fun stopMusic(fade: Int = 4) {
        play(Sound.Stop(fade))
        if (hasMusic) retraces(7 * fade + 7)
        hasMusic = false
    }

    /** Waits until nothing comes any more, then for something new if [isNew]. */
    suspend fun waitForInput(isNew: Boolean) {
        controls.clear()
        retraces(LOOK)
        do {
            val wasAny = controls.isAny
            controls.clear()
            retraces(LOOK)
        } while (wasAny)
        if (isNew) while (!controls.isAny) retrace()
    }

    private companion object {
        const val LOOK = 6
    }
}

/** Runs a program one retrace of the screen, 1/70 s, at a time. The same inputs always give the same result. */
class Machine internal constructor(keyTables: Bytes, private val pointer: Picture, program: suspend Scene.() -> Unit) {
    internal constructor(files: GameFiles, program: suspend Scene.() -> Unit) : this(
        DosProgram(files.read("hl.exe"), DosProgram.HL).at(0x3E55, 0x0B30),
        Library(files.read("mnumisc.lib")).pictures().first(),
        program,
    )

    private val scene = Scene(Controls(keyTables))
    private var untilTick = 0L

    val shown = Framebuffer()
    var colours: IntArray = IntArray(256)
        private set
    var isOver = false
        private set

    internal val page: Framebuffer get() = scene.visible
    internal val flips: Int get() = scene.flips
    internal val brightness: Int get() = scene.brightness

    init {
        scene.next = program.createCoroutine(scene, Continuation(EmptyCoroutineContext) {
            it.getOrThrow()
            isOver = true
        })
    }

    fun step(inputs: List<Input>): List<Sound> {
        if (isOver) return emptyList()
        inputs.forEach(scene.controls::give)
        untilTick += TICKS_A_SECOND * RETRACE
        while (untilTick >= TICK * RETRACES_A_SECOND) {
            untilTick -= TICK * RETRACES_A_SECOND
            scene.controls.tick()
            scene.ticks++
        }
        scene.next!!.resume(Unit)
        show()
        return scene.sounds.toList().also { scene.sounds.clear() }
    }

    private fun show() {
        scene.visible.pixels.copyInto(shown.pixels)
        if (scene.isPointerShown) shown.draw(scene.hand ?: pointer, scene.controls.x, scene.controls.y)
        if (scene.isRecoloured) colours = scene.palette.argb(scene.brightness)
        scene.isRecoloured = false
    }

    companion object {
        /** A retrace lasts [RETRACE] / [RETRACES_A_SECOND] seconds, the VGA's dots of a picture by its clock. */
        const val RETRACE = 359_200L
        const val RETRACES_A_SECOND = 25_175_000L

        /** A tick is [TICK] / [TICKS_A_SECOND] seconds. */
        private const val TICK = 16_383L
        private const val TICKS_A_SECOND = 1_193_182L
    }
}
