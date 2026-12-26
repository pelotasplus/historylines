package dev.pelotasplus.historyline.flow

import dev.pelotasplus.historyline.data.Animation
import dev.pelotasplus.historyline.data.DosProgram
import dev.pelotasplus.historyline.data.GameFiles
import dev.pelotasplus.historyline.data.Picture
import dev.pelotasplus.historyline.data.pictures
import dev.pelotasplus.historyline.data.screen
import dev.pelotasplus.historyline.render.Palette

/** [number]: the original's. */
internal enum class Film(val number: Int) {
    TRENCH(0xC8), ZEPPELIN(0xC9), DEPOT_LEFT(0xCA), DEPOT_RIGHT(0xCB), SHIP(0xCC),
    DESTROYED(0xCD), ORDER_GERMAN(0xCE), ORDER_FRENCH(0xCF), HEADQUARTERS(0xD0),
}

/** The scenes between the battles, see SCENES in historyline.chani. No key ends one. */
internal class Films(private val files: GameFiles) {
    private class Cue(val step: Int, val channel: Int, val number: Int, val times: Int, val volume: Int)

    /** Something that flies, and shrinks as its scale grows. */
    private class Flying(var x: Int, var y: Int, val steps: IntRange, var dx: Int, var dy: Int, var growth: Int, var scale: Int) {
        fun move() {
            x += dx
            y += dy
            scale += growth
        }
    }

    private val data = DosProgram(files.read("hl.exe"), DosProgram.HL).at(0x3966, 0)
    private val black = Palette(ByteArray(3 * 256))

    /** [side]: who has taken the headquarters. [order]: which of the three. */
    suspend fun Scene.show(film: Film, side: Int = 0, order: Int = 0) {
        val isInBattle = film == Film.DEPOT_LEFT || film == Film.DEPOT_RIGHT
        if (!isInBattle) flip()
        waitForInput(isNew = false)
        when (film) {
            Film.TRENCH -> trench()
            Film.ZEPPELIN -> zeppelin()
            Film.DEPOT_LEFT -> depot(0)
            Film.DEPOT_RIGHT -> depot(160)
            Film.SHIP -> ship()
            Film.DESTROYED -> destroyed()
            Film.ORDER_GERMAN -> order("orden_f1", "of1", "oger", order, ORDERS_AT)
            Film.ORDER_FRENCH -> order("orden_f2", "of2", "ofra", order, ORDERS_AT + 6)
            Film.HEADQUARTERS -> headquarters(if (side == 0) "hq_fra" else "hq_ger")
        }
        if (!isInBattle) flip()
    }

    private suspend fun Scene.headquarters(fallen: String) {
        val front = animation("hq")
        val back = animation(fallen)
        val colours = palette("hq")
        begin(colours, front, back)
        play(Sound.Music("zwi/sieg.adl"))
        repeat(0x46) { step ->
            ticks = 0
            back.apply((step + 1) % back.size, page.pixels)
            front.applyIfThere(step - 0x14)
            if (step > 0x32) fadeBetween(colours, black, step - 0x33, 20)
            flip()
            untilTicks(12)
        }
        palette = black
        brightness(Palette.AT_ONCE)
        stopMusic(10)
        retraces(101)
    }

    private suspend fun Scene.order(back: String, colours: String, medal: String, order: Int, places: Int) {
        val officer = animation("orden_a")
        val background = animation(back)
        val bright = palette(colours)
        begin(bright, officer, background)
        play(Sound.Music("zwi/$medal.adl", fade = 20))
        repeat(0x4B) { step ->
            ticks = 0
            background.apply((step + 1) % background.size, page.pixels)
            officer.applyIfThere(step - 0x24)
            if (step > 0x37) fadeBetween(bright, black, step - 0x38, 20)
            flip()
            untilTicks(6)
        }
        palette = black
        brightness(Palette.AT_ONCE)
        retraces(101)
        val pinning = animation(medal)
        begin(palette(medal), pinning)
        playOn(pinning)
        retraces(101)
        fadeOut()
        page.show(screen(read("obrust.lbm")))
        palette = palette("${medal}2")
        page.draw(pictures(medal)[order], data.s16(places + 2 * order), data.s16(places + 12 + 2 * order))
        flip()
        fadeIn()
        retraces(301)
        fadeOut()
        stopMusic(20)
    }

    private suspend fun Scene.destroyed() {
        val battle = animation("alle")
        val cues = cues(0x3CC)
        begin(palette("alle"), battle)
        repeat(0x82) { step ->
            ticks = 0
            cues.playAt(step, firstChannel = 0)
            battle.applyIfThere(step - 0x14)
            flip()
            untilTicks(if (step < 0x30) 6 else 9)
        }
        retraces(101)
        fadeOut()
    }

    /** Over one half of the battle. */
    private suspend fun Scene.depot(left: Int) {
        val film = animation("depot")
        play(Sound.Music("zwi/depot.adl"))
        for (frame in 0..film.size) {
            ticks = 0
            if (frame < film.size) film.apply(frame, page.pixels, left)
            flip()
            untilTicks(6)
        }
        retraces(201)
        stopMusic(20)
    }

    private suspend fun Scene.ship() {
        val sea = animation("shipa")
        val sinking = animation("shipc")
        val cues = cues(0x76C)
        val smoke = flying(0x7CC, 6)
        val cloud = pictures("ship")[0]
        page.pixels.fill(0)
        sinking.apply(0, page.pixels)
        play(Sound.InFilm(0, 5, 600, 30))
        begin(palette("ship"), sea, clears = false)
        val under = page.pixels.copyOf()
        repeat(0x82) { step ->
            ticks = 0
            cues.playAt(step, firstChannel = 1)
            under.copyInto(page.pixels)
            sea.apply(step % sea.size, page.pixels)
            if (step > 0x56) sinking.applyIfThere(step - 0x56)
            page.pixels.copyInto(under)
            for (each in smoke) if (step in each.steps) {
                each.move()
                page.drawScaled(cloud, each.x, each.y, each.scale)
            }
            flip()
            flip()
            untilTicks(6)
        }
        for (channel in 0..11) play(Sound.StopChannel(channel))
        fadeOut()
        flip()
    }

    private suspend fun Scene.zeppelin() {
        val film = animation("zepp")
        val far = pictures("zepp")[0]
        val day = palette("zepp")
        val night = palette("zepp2")
        val wind = winds(0x8F4, 6)
        begin(day, film)
        play(Sound.InFilm(0, 2, 255, 200))
        retraces(201)
        for (step in 0 until minOf(0x35, film.size - 1)) {
            ticks = 0
            wind.playAt(step, firstChannel = 0)
            film.apply(step + 1, page.pixels)
            if (step in 8..0x11) fadeBetween(day, night, step - 8, 10)
            if (step in 0x13..0x21) fadeBetween(night, day, step - 0x13, 15)
            flip()
            untilTicks(6)
        }
        film.apply(0, page.pixels)
        val under = page.pixels.copyOf()
        repeat(0x32) { step ->
            ticks = 0
            under.copyInto(page.pixels)
            page.drawScaled(far, 0x85, 0x2E, 0x100 + 0x14 * step)
            flip()
            untilTicks(6)
        }
        palette = day
        play(Sound.StopChannel(0))
        fadeOut()
        flip()
    }

    private suspend fun Scene.trench() {
        val attack = animation("richt")
        val parts = pictures("richt")
        val cues = cues(0xA40)
        val wind = winds(0xA24, 7)
        val things = flying(0xB78, 15)
        val under = screen(read("richt.lbm")).pixels
        under.copyInto(page.pixels)
        palette = palette("richt")
        flip()
        fadeIn()
        play(Sound.InFilm(9, 1, 2, 255))
        repeat(0x8C) { step ->
            ticks = 0
            wind.playAt(step, firstChannel = 7)
            cues.playAt(step, firstChannel = 0)
            under.copyInto(page.pixels)
            for ((n, thing) in things.withIndex()) {
                if (step in thing.steps) {
                    thing.move()
                    page.drawScaled(parts[if (n < 2) 1 - n else 2], thing.x, thing.y, thing.scale)
                }
                if (n == 0) changeTheWay(things, step)
            }
            untilTicks(3)
            flip()
        }
        under.copyInto(page.pixels)
        playOn(attack, first = 0)
        play(Sound.StopChannel(7))
        retraces(101)
        fadeOut()
        flip()
    }

    private fun changeTheWay(things: List<Flying>, step: Int) {
        when (step) {
            0x28 -> with(things[0]) { growth = 0x41; dx = 1; dy = 1 }
            0x46 -> with(things[1]) { growth = 0x2D; dy = 1 }
            0x6E -> things[1].dy = 2
        }
    }

    // ---- parts of several

    private suspend fun Scene.begin(colours: Palette, vararg layers: Animation, clears: Boolean = true) {
        palette = colours
        if (clears) page.pixels.fill(0)
        for (layer in layers) layer.apply(0, page.pixels)
        flip()
        fadeIn()
    }

    /** The original finds the end of a film one page after the last picture. */
    private suspend fun Scene.playOn(film: Animation, first: Int = 1) {
        for (frame in first..film.size) {
            ticks = 0
            if (frame < film.size) film.apply(frame, page.pixels)
            flip()
            untilTicks(6)
        }
    }

    private suspend fun Scene.fadeBetween(from: Palette, to: Palette, step: Int, steps: Int) {
        retraces(1)
        palette = from.with(0..0xFE, from, to, step, steps)
        brightness(WITHOUT_FADE)
    }

    context(scene: Scene)
    private fun Animation.applyIfThere(frame: Int) {
        if (frame in 1 until size) apply(frame, scene.page.pixels)
    }

    context(scene: Scene)
    private fun List<Cue>.playAt(step: Int, firstChannel: Int) {
        for (cue in this) if (cue.step == step) scene.play(Sound.InFilm(firstChannel + cue.channel, cue.number, cue.times, cue.volume))
    }

    /** On seven channels in turn. */
    private fun cues(at: Int): List<Cue> = generateSequence(at) { it + 6 }.takeWhile { data.u16(it) != NEVER }
        .mapIndexed { n, from -> Cue(data.u16(from), n % 7, data.u8(from + 4), data.u16(from + 2), data.u8(from + 5)) }.toList()

    /** Steps and volumes, all on one channel. */
    private fun winds(at: Int, count: Int): List<Cue> =
        List(count) { Cue(data.u8(at + 2 * it), 0, WIND, 200, data.u8(at + 2 * it + 1)) }

    private fun flying(at: Int, count: Int): List<Flying> = List(count) { n ->
        val from = data.at(at + 28 * n)
        Flying(
            from.s16(0), from.s16(2), from.s16(8)..from.s16(10), from.s8(14), from.s8(15),
            from.s16(20), from.s16(22),
        )
    }

    private fun read(name: String) = files.read("zwi/$name")
    private fun animation(name: String) = Animation(read("$name.ani"))
    private fun palette(name: String) = Palette(read("$name.pal"))
    private fun pictures(name: String): List<Picture> = files.pictures("zwi/$name.dat")

    private companion object {
        const val NEVER = 9999
        const val WIND = 2
        const val ORDERS_AT = 0x270

        /** At which a colour is its value by 4. */
        const val WITHOUT_FADE = 0x100
    }
}
