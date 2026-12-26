package dev.pelotasplus.historyline

import dev.pelotasplus.historyline.flow.Machine
import dev.pelotasplus.historyline.flow.extro
import kotlin.test.Test

class ExtroTest {
    private fun extro() = Machine(Original.files) { extro(Original.files) }

    @Test
    fun theWholeExtro() = ShowLog("show-extro").assertSame(extro())

    @Test
    fun escapeEndsWhatItEnds() = ShowLog("show-extro-esc").assertSame(extro())

    @Test
    fun theCapturedFrames() = assertCaptured("extro", extro())

    @Test
    fun escapeAgainAndAgainAlwaysEndsIt() = assertEndsByEscape(::extro)
}
