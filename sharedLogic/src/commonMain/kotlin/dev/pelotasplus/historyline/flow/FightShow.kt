package dev.pelotasplus.historyline.flow

import dev.pelotasplus.historyline.computer.Chance
import dev.pelotasplus.historyline.data.GameFiles
import dev.pelotasplus.historyline.data.SequenceParts
import dev.pelotasplus.historyline.render.FightFilm
import dev.pelotasplus.historyline.render.FightStage
import dev.pelotasplus.historyline.render.Fighters

/** Which fights are shown in their battle sequence; [text] says so. */
internal enum class Sequences(val text: Int) { ALL(0x72), SOME(0x71), NONE(0x70) }

/** Two units that fight, in their battle sequence; it keeps the pictures it has read. */
internal class FightShow(files: GameFiles) {
    private val parts by lazy { SequenceParts(files) }
    private val stage by lazy { FightStage(files, parts) }

    /** From black to black. A key ends it, and stays for whoever asks next. */
    suspend fun Scene.play(fighters: Fighters, chance: Chance, everySecond: Boolean, input: BattleInput) {
        brightness(0)
        palette = stage.draw(page, fighters)
        val film = FightFilm(parts, fighters, page, stage, chance)
        flip()
        flip()
        input.takeKey()
        while (film.step < FightFilm.STEPS) {
            val next = film.advance(everySecond)
            brightness(film.light)
            film.sounds.forEach(::play)
            if (input.hasKey) break
            if (next == null) continue
            next.pixels.copyInto(page.pixels)
            flip()
            // Setting 256 colours takes the original more than half a retrace.
            if (film.isRising) retraces(1)
        }
        fade(film.light downTo 3 step 4)
        for (channel in 0 until CHANNELS) play(Sound.StopChannel(channel))
    }

    private companion object {
        const val CHANNELS = 8
    }
}
