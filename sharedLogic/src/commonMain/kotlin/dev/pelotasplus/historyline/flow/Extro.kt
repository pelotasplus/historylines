package dev.pelotasplus.historyline.flow

import dev.pelotasplus.historyline.data.GameFiles

/** extro.exe, see THE EXTRO in historyline.chani. */
internal suspend fun Scene.extro(files: GameFiles) = show(files, "extro") { player ->
    with(Extro(player)) {
        if (train() && treaty() && crater() && theEnd() && staff()) stopMusic(60)
    }
}

private class Extro(private val player: ShowPlayer) {
    private val memory get() = player.memory

    suspend fun Scene.train(): Boolean = with(player) {
        val still = palette("eisen0")
        val moving = palette("eisenbah")
        val grey = palette("eisen2")
        val text = text("warend", ByteArray(memory.size), 0xF0, 0x78, 0x28, 0x30, 0x50)
        colours(still)
        show()
        music("extro1.adl", 20)
        play(Sound.LoopMusic(0x107, 0x162))
        val isDone = scroll(text, DRAWING) {
            text.page = picture("eisenbah")
            text.draw(memory)
            show()
            for (step in 0 until STEPS) {
                between(still, moving, 0..0x4E, step, STEPS)
                retraces(1)
            }
            pause(300)
            for (step in 0 until STEPS) {
                retraces(1)
                between(moving, grey, 0..0x4E, step, STEPS)
            }
            colours(grey)
            true
        }
        if (!isDone) return false
        fadeOut(grey)
        text.page.copyInto(memory)
        show()
        return true
    }

    suspend fun Scene.treaty(): Boolean = with(player) {
        val new = palette("vertrag")
        val old = palette("vertrag2")
        val text = text("vertrag", picture("vertrag"), 0xF0, 0x78, 0x28, 0x30, 0x30)
        text.draw(memory)
        show()
        fadeIn(new)
        if (!pause(100)) return false
        for (step in 0 until STEPS) {
            between(new, old, 0..0xFE, step, STEPS)
            retraces(1)
        }
        val isDone = scroll(text, DRAWING) {
            film(animation("euro"), old, TICKS)
            text.page = memory.copyOf()
            text.rows++
            text.draw(memory)
            show()
            text.rows++
            true
        }
        if (!isDone || !pause(200)) return false
        fadeOut(old)
        return true
    }

    suspend fun Scene.crater(): Boolean = with(player) {
        val text = text("krater", picture("krater"), 0xF0, 0x78, 0x28, 0x30, 0x20)
        text.draw(memory)
        show()
        fadeIn(palette("krater"))
        if (!scroll(text, DRAWING)) return false
        text.page.copyInto(memory)
        return pause(200)
    }

    suspend fun Scene.theEnd(): Boolean = with(player) {
        val film = animation("theend")
        for (picture in 0 until film.size) {
            film.apply(picture, memory)
            show()
            if (!pause(TICKS)) return false
        }
        if (!pause(200)) return false
        stopMusic(60)
        return true
    }

    suspend fun Scene.staff(): Boolean = with(player) {
        val text = text("staff", memory.copyOf(), 0x80, 0x78, 0xB8, 0x30, 0x20)
        show()
        music("credits1.adl", 60)
        play(Sound.LoopMusic(1, 0x16B))
        if (!scroll(text, drawing = 52) || !pause(200)) return false
        fadeOut(palette("krater"))
        return true
    }

    private companion object {
        const val STEPS = 0x40
        const val TICKS = 8
        const val DRAWING = 109
    }
}
