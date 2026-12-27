package dev.pelotasplus.historyline.flow

import dev.pelotasplus.historyline.data.Countries
import dev.pelotasplus.historyline.data.DosProgram
import dev.pelotasplus.historyline.data.GameFiles
import dev.pelotasplus.historyline.render.Framebuffer
import dev.pelotasplus.historyline.render.Letters
import dev.pelotasplus.historyline.render.Palette

/** intro.exe, see THE INTRO in historyline.chani. */
internal suspend fun Scene.intro(files: GameFiles) = show(files, "intro") { player ->
    with(Intro(files, player)) {
        if (shooting() && firstBook() && car() && murder() && secondBook() && countries()) stopMusic(30)
    }
}

private class Intro(private val files: GameFiles, private val player: ShowPlayer) {
    private class Cue(val number: Int, val volume: Int)

    private val program = DosProgram(files.read("intro/intro.exe"), DosProgram.INTRO)
    private val data = program.at(0x6E07, 0)
    private val letters = Letters(files, "intro/chr14.lib", 1)
    private val memory get() = player.memory

    /** The three lines of when and where, the shot, the four lines of the question. */
    suspend fun Scene.shooting(): Boolean = with(player) {
        val film = animation("bang")
        val palettes = read("bangpal.dat").let { all -> List(all.size / COLOURS) { Palette(all.copyOfRange(it * COLOURS, (it + 1) * COLOURS)) } }
        val changes = List(44) { data.u8(0x0422 + 2 * it) to data.u8(0x0423 + 2 * it) }.toMap()
        val shots = List(48) { data.at(0x036E + 3 * it) }.associate { it.u8(0) to Cue(it.u8(1), it.u8(2)) }
        val lines = read("bang.txt")
        write(lines, 0..2, 0x50)
        show()
        fadeIn(palettes[0])
        if (!pause(300)) return false
        fadeOut(palettes[0])
        film.apply(0, memory)
        show()
        fadeIn(palettes[0])
        var colours = palettes[0]
        colours(colours)
        var shot = 0
        for (picture in 0 until film.size - 1) {
            film.apply(picture + 1, memory)
            show()
            changes[picture]?.let {
                colours = palettes[it]
                colours(colours)
            }
            shots[picture]?.let { play(Sound.InFilm(shot++ % 8, it.number, 1, it.volume, "intro/bang.sfx")) }
            if (picture == MUSIC_AT) music("intro.adl", 20)
            if (!pause(if (picture > FASTER_AFTER) 2 else TICKS)) return false
        }
        if (!pause(70)) return false
        fadeOut(colours)
        showEmpty()
        write(lines, 3..6, 0x3C)
        show()
        untilMusicSecond(0x10)
        fadeIn(palettes[0])
        if (!pause(600)) return false
        fadeOut(palettes[0])
        return true
    }

    private fun write(lines: ByteArray, numbers: IntRange, top: Int) {
        val page = Framebuffer()
        for ((n, line) in numbers.withIndex()) {
            val text = files.translation?.question?.get(line)?.encodeToByteArray()
                ?: lines.copyOfRange(LINE * line, LINE * (line + 1)).takeWhile { it != 0.toByte() }.toByteArray()
            letters.writeInTheMiddle(page, top + 20 * n, text, 0xB0)
        }
        page.pixels.copyInto(memory)
    }

    suspend fun Scene.firstBook(): Boolean = with(player) {
        val opening = animation("buch1a")
        val colours = palette("buch1a")
        start = TWO_ROWS
        show()
        start = 0
        show()
        opening.apply(0, memory)
        show()
        fadeIn(colours)
        if (!pause(100)) return false
        film(opening, colours, TICKS)
        if (!pause(400)) return false
        film(animation("buch1b"), colours, TICKS)
        untilMusicSecond(0x36)
        return true
    }

    suspend fun Scene.car(): Boolean = with(player) {
        val film = animation("auto")
        val lights = read("carpal.dat")
        val changes = List(10) { data.u8(0x047A + 2 * it) to it }.toMap()
        picture("auto").copyInto(memory)
        colours(palette("auto"))
        film.apply(0, memory)
        start = TWO_ROWS
        for (picture in 0 until film.size - 1) {
            film.apply(picture + 1, memory)
            showFrom(TWO_ROWS)
            retraces(1)
            changes[picture]?.let { change ->
                for (number in 0x20..0x2F) {
                    val from = change * COLOURS + 3 * number
                    light(number, ByteArray(3) { ((lights[from + it].toInt() and 0xFF) shr 2).toByte() })
                }
            }
            if (!pause(TICKS)) return false
        }
        untilMusicSecond(0x56)
        return true
    }

    /** The original changes the VGA by hand, which takes it from one retrace to the end of the next. */
    private suspend fun Scene.showFrom(pixel: Int) = with(player) {
        retraces(1)
        start = pixel
        show()
    }

    suspend fun Scene.murder(): Boolean = with(player) {
        val next = picture("mord") + ByteArray(8 * Framebuffer.WIDTH)
        showFrom(TWO_ROWS)
        for (at in 0x27E downTo 0x140 step 2) {
            for (y in 0 until Framebuffer.HEIGHT) {
                val from = y * Framebuffer.WIDTH + at
                next.copyInto(memory, from, from, from + 2)
            }
            showFrom(at)
        }
        start = 0
        if (!pause(70)) return false
        film(animation("mord"), palette("auto"), TICKS)
        return pause(100)
    }

    suspend fun Scene.secondBook(): Boolean = with(player) {
        val colours = palette("buch2a")
        val film = animation("buch2a")
        // The first page has a bit of the second picture.
        for (picture in 0..1) film.apply(picture, memory)
        film(film, colours, TICKS)
        film(animation("buch2b"), colours, TICKS)
        if (!pause(100)) return false
        val dark = palette("buch2b")
        for (step in 0 until 0x40) {
            retraces(1)
            between(colours, dark, 0..0xFE, step, 0x40)
        }
        return true
    }

    suspend fun Scene.countries(): Boolean = with(player) {
        val countries = Countries(program)
        val base = palette("base")
        val red = palette("red")
        val map = picture("laender")
        map.copyInto(memory)
        show()
        colours(base)
        if (!pause(100)) return false
        play(Sound.LoopMusic(0x6F, 0xEA))
        val text = text("buch3", map, 0x108, 0x2A, 0x32, 0x9C, 0x60)
        val isDone = scroll(text, drawing = 28) { program ->
            if (program != LONG_PAUSE) return@scroll colour(countries.row(program), base, red)
            pause(300)
            true
        }
        if (!isDone) return false
        map.copyInto(memory)
        val colours = palette("buch3")
        film(animation("buch3"), colours, TICKS)
        if (!pause(100)) return false
        fadeOut(colours)
        return true
    }

    private suspend fun Scene.colour(row: Countries.Row, base: Palette, red: Palette): Boolean = with(player) {
        for (step in 0 until row.steps) {
            for (change in row.changes) if (change.step == step) {
                val (from, to) = if (change.turnsRed) base to red else red to base
                for (n in 0 until change.steps) for (range in change.ranges) {
                    // The original forgets the last colour of each.
                    between(from, to, range.first until range.last, n, change.steps)
                    retraces(1)
                }
            }
            if (!pause(8)) return false
        }
        return true
    }

    private companion object {
        const val COLOURS = 768
        const val LINE = 60
        const val TICKS = 5
        const val TWO_ROWS = 640
        const val MUSIC_AT = 0x87
        const val FASTER_AFTER = 0xC1
        const val LONG_PAUSE = 100
    }
}
