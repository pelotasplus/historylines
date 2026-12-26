package dev.pelotasplus.historyline

import dev.pelotasplus.historyline.audio.SoundBoard
import dev.pelotasplus.historyline.audio.SoundOrder
import dev.pelotasplus.historyline.data.SequenceParts
import dev.pelotasplus.historyline.flow.Sound
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertSame
import kotlin.test.assertTrue

class SoundBoardTest {
    private val board = SoundBoard(Original.files)

    private fun kinds(vararg sounds: Sound) = board.orders(sounds.toList()).map { it::class }

    @Test
    fun everySoundOfTheGameHasItsFile() {
        for (number in 0..5) assertIs<SoundOrder.PlayTune>(board.orders(listOf(Sound.Effect(number)))[0])
        for (number in 0..5) assertIs<SoundOrder.Play>(board.orders(listOf(Sound.InFilm(0, number, 1, 255)))[0])
        SequenceParts(Original.files).effects.forEachIndexed { n, effect ->
            if (effect.sample.isBlank()) return@forEachIndexed
            assertEquals(effect.rate, assertIs<SoundOrder.Play>(board.orders(listOf(Sound.InFight(0, n, 255, 1)))[0]).step)
        }
        val music = SoundLog.RECORDED.flatMap { SoundLog(it).rows }.filter { it.kind == "music" }.map { it.text(3) }.distinct()
        for (file in music) {
            val order = assertIs<SoundOrder.PlayMusic>(board.orders(listOf(Sound.Music(file, fade = 4))).single())
            assertEquals(4, order.fade)
            assertContentEquals(SoundLog.tuneOf(file).track, order.tune.track)
        }
    }

    @Test
    fun everySoundIsStartedAndNothingElse() {
        assertEquals(listOf(SoundOrder.PlayTune::class, SoundOrder.Start::class), kinds(Sound.Effect(2, 11, 220)))
        assertEquals(listOf(SoundOrder.Play::class, SoundOrder.Start::class), kinds(Sound.InFilm(3, 4, 1, 100)))
        assertEquals(listOf(SoundOrder.Silence::class, SoundOrder.Start::class), kinds(Sound.StopChannel(2, startsOthers = true)))
        assertEquals(
            listOf(SoundOrder.Silence::class, SoundOrder.StopMusic::class, SoundOrder.PlayMusic::class),
            kinds(Sound.StopChannel(2), Sound.Stop(4), Sound.Music("mnu.adl")),
        )
    }

    @Test
    fun theTrenchFilmsFirstSoundIsNotHeard() = assertEquals(emptyList(), board.orders(listOf(Sound.InFilm(9, 1, 2, 255))))

    @Test
    fun bangHasItsOwnSamples() {
        fun pcm(sound: Sound) = assertIs<SoundOrder.Play>(board.orders(listOf(sound))[0]).sample.pcm
        val own = SoundLog("show-intro").rows.filter { it.kind == "sample" }.map { it.text(4) to it.int(5) }.distinct()
        assertTrue(own.isNotEmpty())
        for ((file, number) in own) {
            assertContentEquals(SoundLog.sampleOf(file, number).pcm, pcm(Sound.InFilm(0, number, 1, 255, file)))
        }
        assertTrue(own.all { it.first != "zwi/zwi.sfx" })
    }

    @Test
    fun aFileIsUnpackedOnce() {
        fun tune() = assertIs<SoundOrder.PlayTune>(board.orders(listOf(Sound.Effect(5)))[0]).tune
        assertSame(tune(), tune())
    }
}
