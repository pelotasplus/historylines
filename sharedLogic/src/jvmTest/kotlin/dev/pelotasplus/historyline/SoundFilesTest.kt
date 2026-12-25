package dev.pelotasplus.historyline

import dev.pelotasplus.historyline.data.ImportException
import dev.pelotasplus.historyline.data.sample
import dev.pelotasplus.historyline.data.soundItems
import dev.pelotasplus.historyline.data.tune
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class SoundFilesTest {
    @Test
    fun tunes() = assertDecoded("tune") { file ->
        val items = soundItems(Original.loaded(file))
        for ((_, data) in items) {
            val t = tune(data)
            bytes(t.header)
            bytes(t.track)
        }
        items.size
    }

    @Test
    fun samples() = assertDecoded("sample") { file ->
        val items = soundItems(Original.loaded(file))
        for ((_, data) in items) {
            val s = sample(data)
            i32(s.rate, s.once, s.repeat)
            bytes(s.pcm)
        }
        items.size
    }

    @Test
    fun namesInALibrary() {
        assertEquals(
            listOf("BEEP1", "BEEP2", "CURSOR1", "CURSOR1B", "CURSOR2", "CURSOR2B"),
            soundItems(Original.loaded("mnu.afx")).map { it.first },
        )
    }

    @Test
    fun theMenusMusic() {
        val (name, data) = soundItems(Original.loaded("mnu.adl")).single()
        assertEquals("", name)
        assertEquals(10 to 4576, tune(data).let { it.header.size to it.track.size })
    }

    @Test
    fun aSample() {
        val s = sample(Original.loaded("fx/bomb1.sfx"))
        assertEquals(listOf(8007, 5378, 0, 5378), listOf(s.rate, s.once, s.repeat, s.pcm.size))
    }

    @Test
    fun cutFilesAreRefused() {
        assertFailsWith<ImportException> { tune(Original.loaded("mnu.adl").copyOf(20)) }
        assertFailsWith<ImportException> { sample(Original.loaded("fx/bomb1.sfx").copyOf(100)) }
        assertFailsWith<ImportException> { soundItems(Original.loaded("mnu.afx").copyOf(100)) }
    }
}
