package dev.pelotasplus.historyline.flow

import dev.pelotasplus.historyline.data.Animation
import dev.pelotasplus.historyline.data.Column
import dev.pelotasplus.historyline.data.GameFiles
import dev.pelotasplus.historyline.data.screen
import dev.pelotasplus.historyline.data.timesFonts
import dev.pelotasplus.historyline.data.tune
import dev.pelotasplus.historyline.render.Framebuffer
import dev.pelotasplus.historyline.render.Palette

/** A text that scrolls up over [page]. Its left edge is made a multiple of 8, upwards. */
internal class ScrollingText(val column: Column, var page: ByteArray, left: Int, private val top: Int, private val height: Int) {
    private val left = left + 7 and 7.inv()

    /** That have come up. */
    var rows = 0

    fun draw(memory: ByteArray) {
        page.copyInto(memory)
        column.draw(memory, rows - height, left, top, height)
    }
}

/** What intro.exe and extro.exe have in common. What gives a Boolean says false if Esc has ended it all. */
internal class ShowPlayer(private val files: GameFiles, private val folder: String) {
    /** The screen and eight rows below it. */
    val memory = ByteArray(WIDTH * (Framebuffer.HEIGHT + 8))

    /** The pixel at which the screen begins. */
    var start = 0

    /** What the VGA has now, 6 bits each. */
    private var dac = ByteArray(3 * 256)
    private val fonts by lazy { timesFonts(files) }

    private class Music(val from: Long, val second: Int, val tempo: Int)

    private var music: Music? = null

    // ---- files

    fun read(name: String): ByteArray = files.read("$folder/$name")
    fun animation(name: String) = Animation(read("$name.ani"))
    fun palette(name: String) = Palette(read("$name.pal"))
    fun picture(name: String): ByteArray = screen(read("$name.lbm")).pixels

    fun text(name: String, page: ByteArray, width: Int, height: Int, left: Int, top: Int, ink: Int) =
        ScrollingText(Column(files.text("$folder/$name.txt"), fonts, emptyList(), width, ink, end = END), page, left, top, height)

    // ---- pictures

    suspend fun Scene.show() {
        memory.copyInto(page.pixels, 0, start, start + page.pixels.size)
        flip()
    }

    suspend fun Scene.showEmpty() {
        memory.fill(0)
        show()
    }

    /** From frame 0 on, at a pace of [ticks]. Esc ends only this. */
    suspend fun Scene.film(film: Animation, colours: Palette, ticks: Int) {
        colours(colours)
        for (frame in 0 until film.size) {
            film.apply(frame, memory)
            show()
            if (!pause(ticks)) return
        }
    }

    /**
     * Whatever [text] asks for is done by [onProgram] before the row is seen. [drawing] is what 100 rows took in the
     * original beside their ticks, in retraces, as measured in the emulator.
     */
    suspend fun Scene.scroll(text: ScrollingText, drawing: Int, onProgram: suspend Scene.(Int) -> Boolean = { true }): Boolean {
        var behind = 0
        while (true) {
            text.rows++
            val program = text.column.programs[text.rows]
            if (program == END) return true
            if (program != null && !onProgram(program)) return false
            text.draw(memory)
            show()
            if (!pause(TICKS_A_ROW)) return false
            behind += drawing
            while (behind >= 100) {
                if (!pause(ONE_RETRACE)) return false
                behind -= 100
            }
        }
    }

    // ---- time

    /** Only Esc counts, and only here: in all other times the keys are lost. */
    suspend fun Scene.pause(count: Int): Boolean {
        ticks = 0
        controls.losesKeys = false
        while (true) {
            val scan = controls.key?.scan
            controls.key = null
            // The rest of the last tick is over before the next retrace.
            if (scan == ESCAPE || ticks + 1 >= count) {
                controls.losesKeys = true
                return scan != ESCAPE
            }
            retraces(1)
        }
    }

    fun Scene.music(file: String, fade: Int) {
        val tune = tune(read(file))
        play(Sound.Music("$folder/$file", fade))
        music = Music(time, tune.second, tune.tempo)
    }

    /** Of the music's own count. */
    suspend fun Scene.untilMusicSecond(second: Int) {
        val music = music ?: return
        while ((time - music.from) * Machine.RETRACE * TIMER < second.toLong() * music.second * music.tempo * Machine.RETRACES_A_SECOND) retraces(1)
    }

    // ---- colours

    fun Scene.colours(colours: Palette) {
        palette = colours
        brightness(Palette.AT_ONCE)
        dac = colours.vga(Palette.AT_ONCE)
    }

    suspend fun Scene.fadeIn(colours: Palette) {
        palette = colours
        fadeIn()
        dac = colours.vga(Palette.FULL)
    }

    suspend fun Scene.fadeOut(colours: Palette) {
        palette = colours
        fadeOut()
        dac = ByteArray(dac.size)
    }

    fun Scene.between(from: Palette, to: Palette, range: IntRange, step: Int, steps: Int) =
        dac(raw().with(range, from, to, step, steps).vga(RAW))

    fun Scene.light(number: Int, colour: ByteArray) = dac(dac.copyOf().also { colour.copyInto(it, 3 * number) })

    private fun raw() = Palette(ByteArray(dac.size) { (dac[it].toInt() shl 2).toByte() })

    private fun Scene.dac(values: ByteArray) {
        dac = values
        palette = raw()
        brightness(RAW)
    }

    companion object {
        /** The mark that ends a text. */
        const val END = 999
        private const val WIDTH = Framebuffer.WIDTH
        private const val TICKS_A_ROW = 6
        private const val ONE_RETRACE = 2
        private const val TIMER = 1_193_182L

        /** At which a colour is its value by 4. */
        private const val RAW = 0x100
    }
}

/** Runs a program whose keys come from the BIOS, and leaves nothing of it: no sound, no picture, no key. */
internal suspend fun Scene.show(files: GameFiles, folder: String, parts: suspend Scene.(ShowPlayer) -> Unit) {
    val player = ShowPlayer(files, folder)
    controls.forget()
    controls.isTyping = true
    controls.losesKeys = true
    with(player) {
        showEmpty()
        fadeIn(Palette(ByteArray(3 * 256)))
    }
    parts(player)
    stopMusic(5)
    for (channel in 0..7) play(Sound.StopChannel(channel))
    page.pixels.fill(0)
    palette = Palette(ByteArray(3 * 256))
    flip()
    controls.isTyping = false
    controls.losesKeys = false
    controls.forget()
}
