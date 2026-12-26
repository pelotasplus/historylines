package dev.pelotasplus.historyline.audio

import dev.pelotasplus.historyline.data.GameFiles
import dev.pelotasplus.historyline.data.Sample
import dev.pelotasplus.historyline.data.SequenceParts
import dev.pelotasplus.historyline.data.Tune
import dev.pelotasplus.historyline.data.sample
import dev.pelotasplus.historyline.data.soundItems
import dev.pelotasplus.historyline.data.tune
import dev.pelotasplus.historyline.flow.Sound

/** What a [SoundCard] is told. */
sealed interface SoundOrder {
    class Play(val channel: Int, val sample: Sample, val volume: Int, val times: Int, val step: Int) : SoundOrder
    class PlayTune(val channel: Int, val tune: Tune, val volume: Int) : SoundOrder

    /** Everything that was prepared. */
    data object Start : SoundOrder
    data class Silence(val channel: Int) : SoundOrder
    class PlayMusic(val tune: Tune, val fade: Int) : SoundOrder
    data class LoopMusic(val from: Int, val to: Int) : SoundOrder
    data class StopMusic(val fade: Int) : SoundOrder
}

/** Finds the files of what the game plays, and keeps them. */
class SoundBoard(private val files: GameFiles) {
    private val effects by lazy { SequenceParts(files).effects }
    private val tunes = mutableMapOf<String, List<Tune>>()
    private val samples = mutableMapOf<String, List<Sample>>()

    fun orders(sounds: List<Sound>): List<SoundOrder> = sounds.flatMap { orders(it) }

    private fun orders(sound: Sound): List<SoundOrder> = when (sound) {
        is Sound.Effect -> listOf(
            SoundOrder.PlayTune(sound.channel, tunesOf("mnu.afx")[sound.number], sound.volume),
            SoundOrder.Start,
        )
        is Sound.Music -> listOf(SoundOrder.PlayMusic(tunesOf(sound.file).single(), sound.fade))
        is Sound.LoopMusic -> listOf(SoundOrder.LoopMusic(sound.from, sound.to))
        is Sound.InFilm -> play(sound.channel, sound.file, sound.number, sound.volume, sound.times, SampleMixer.ONE_BY_ONE)
        is Sound.InFight -> effects[sound.effect].let {
            play(sound.channel, "fx/${it.sample.trim().lowercase()}.sfx", 0, sound.volume, sound.times, it.rate)
        }
        is Sound.StopChannel -> listOfNotNull(SoundOrder.Silence(sound.channel), SoundOrder.Start.takeIf { sound.startsOthers })
        is Sound.Stop -> listOf(SoundOrder.StopMusic(sound.fade))
    }

    private fun play(channel: Int, file: String, number: Int, volume: Int, times: Int, step: Int): List<SoundOrder> {
        if (channel >= SampleMixer.CHANNELS) return emptyList()
        val sample = samples.getOrPut(file) { itemsOf(file).map(::sample) }[number]
        return listOf(SoundOrder.Play(channel, sample, volume, times, step), SoundOrder.Start)
    }

    private fun tunesOf(file: String) = tunes.getOrPut(file) { itemsOf(file).map(::tune) }
    private fun itemsOf(file: String) = soundItems(files.read(file)).map { it.second }
}
