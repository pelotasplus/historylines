package dev.pelotasplus.historyline

import dev.pelotasplus.historyline.data.Column
import dev.pelotasplus.historyline.data.timesFonts
import dev.pelotasplus.historyline.flow.Input
import dev.pelotasplus.historyline.flow.Machine
import dev.pelotasplus.historyline.flow.Sound
import dev.pelotasplus.historyline.flow.intro
import dev.pelotasplus.historyline.render.Palette
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class IntroTest {
    private fun intro() = Machine(Original.files) { intro(Original.files) }

    @Test
    fun theWholeIntro() = ShowLog("show-intro").assertSame(intro())

    @Test
    fun escapeEndsWhatItEnds() {
        for (name in listOf("show-intro-esc", "show-intro-esc-bang", "show-intro-esc-scroll")) ShowLog(name).assertSame(intro())
    }

    @Test
    fun theCapturedFrames() = assertCaptured("intro", intro())

    @Test
    fun escapeAgainAndAgainAlwaysEndsIt() = assertEndsByEscape(::intro)

    @Test
    fun aHeldEscapeEndsIt() {
        val machine = intro()
        machine.step(emptyList())
        machine.step(listOf(Input.KeyDown(1)))
        assertTrue(machine.goOn(3000).isNotEmpty())
        assertTrue(machine.isOver)
    }

    @Test
    fun whatIsPressedInAFadeIsLost() {
        val machine = intro()
        val presses = mapOf(20 to 0x39, 30 to 1, 40 to 0x39)
        machine.goOn(300) { step -> presses[step]?.let { listOf(Input.KeyDown(it), Input.KeyUp(it)) }.orEmpty() }
        assertEquals(Palette.FULL, machine.brightness)
        assertFalse(machine.isOver)
    }

    @Test
    fun otherKeysAndTheMouseDoNothing() {
        fun pages(inputs: (Int) -> List<Input>): List<String> {
            val machine = intro()
            return List(4000) { machine.step(inputs(it)); hash(machine.shown.pixels) }
        }
        assertEquals(pages { emptyList() }, pages {
            when (it % 40) {
                5 -> listOf(Input.KeyDown(0x39), Input.KeyDown(0x1C), Input.Pointer(it % 320, 50))
                20 -> listOf(Input.KeyUp(0x39), Input.KeyUp(0x1C), Input.Button(isRight = false, isDown = true))
                30 -> listOf(Input.Button(isRight = false, isDown = false))
                else -> emptyList()
            }
        })
    }

    @Test
    fun whatTheTextsAskFor() {
        fun programs(file: String, width: Int) = Column(Original.loaded(file), timesFonts(Original.files), emptyList(), width, 0, end = 999).programs
        val countries = programs("intro/buch3.txt", 0x108)
        assertEquals(listOf(1, 2, 3, 4, 5, 6, 11, 7, 8, 9, 10, 100) + (12..21) + 999, countries.values.toList())
        assertEquals(1150, countries.keys.last())
        assertEquals(mapOf(616 to 1, 1014 to 999), programs("extro/warend.txt", 0xF0))
        assertEquals(mapOf(592 to 1, 850 to 999), programs("extro/vertrag.txt", 0xF0))
        assertEquals(mapOf(614 to 999), programs("extro/krater.txt", 0xF0))
        assertEquals(mapOf(2092 to 999), programs("extro/staff.txt", 0x80))
    }
}

internal fun Machine.goOn(retraces: Int, inputs: (Int) -> List<Input> = { emptyList() }): List<Sound> = buildList {
    for (n in 0 until retraces) if (!isOver) addAll(step(inputs(n)))
}

/** Every captured frame comes in its order. */
internal fun assertCaptured(show: String, machine: Machine) {
    val waiting = ArrayDeque(Original.captured("films").filter { it.startsWith("$show-") }.sorted())
    assertTrue(waiting.size > 30)
    var wanted = unpacked("films/${waiting.first()}")
    while (!machine.isOver && waiting.isNotEmpty()) {
        machine.step(emptyList())
        while (machine.page.pixels.contentEquals(wanted)) {
            waiting.removeFirst()
            wanted = unpacked("films/${waiting.firstOrNull() ?: break}")
        }
    }
    assertEquals(emptyList(), waiting.toList())
}

/** Pressed once a second from any moment on, it ends the show in 40 seconds, silent and black. */
internal fun assertEndsByEscape(show: () -> Machine) {
    val length = show().run { generateSequence(1) { it + 1 }.first { step(emptyList()); isOver } }
    for (begin in 0..length step 397) {
        val machine = show()
        val before = machine.goOn(begin)
        val after = machine.goOn(2800) { if (it % 70 == 0) listOf(Input.KeyDown(1)) else if (it % 70 == 10) listOf(Input.KeyUp(1)) else emptyList() }
        assertTrue(machine.isOver, "from $begin")
        val sounds = before + after
        assertTrue(sounds.indexOfLast { it is Sound.Stop } > sounds.indexOfLast { it is Sound.Music || it is Sound.LoopMusic }, "music from $begin")
        val silent = sounds.drop(1 + sounds.indexOfLast { it is Sound.InFilm }).filterIsInstance<Sound.StopChannel>().map { it.channel }
        assertTrue((0..7).all { it in silent } || sounds.none { it is Sound.InFilm }, "samples from $begin")
        assertContentEquals(IntArray(256) { 0xFF shl 24 }, machine.colours, "from $begin")
    }
}
