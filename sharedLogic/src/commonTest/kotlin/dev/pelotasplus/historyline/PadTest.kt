package dev.pelotasplus.historyline

import dev.pelotasplus.historyline.flow.Buttons
import dev.pelotasplus.historyline.flow.Controls
import dev.pelotasplus.historyline.flow.Pad
import kotlin.test.Test
import kotlin.test.assertEquals

class PadTest {
    private val pad = Pad()

    private fun frames(count: Int, press: Controls.Record.() -> Unit): List<Buttons> =
        List(count) { pad.read(Controls.Record().apply(press)) }

    private val none = Buttons(0)

    @Test
    fun aHeldDirectionComesWithPauses() {
        val up = Buttons(Buttons.UP)
        assertEquals(listOf(up, none, up, none, none, up, none, up, none, up), frames(10) { up() })
    }

    @Test
    fun inTheOverviewEveryPauseIsOne() {
        pad.pauses = Pad.OVERVIEW
        val up = Buttons(Buttons.UP)
        assertEquals(listOf(up, none, up, none, up, none, up), frames(7) { up() })
    }

    @Test
    fun anotherDirectionComesAtOnce() {
        frames(4) { up() }
        assertEquals(listOf(Buttons(Buttons.UP or Buttons.LEFT)), frames(1) { up(); left = true })
        assertEquals(listOf(Buttons(Buttons.LEFT)), frames(1) { left = true })
    }

    @Test
    fun fireIsNeverDelayedAndTakesThePausesAway() {
        assertEquals(List(5) { Buttons(Buttons.FIRE) }, frames(5) { fire = true })
        assertEquals(List(5) { Buttons(Buttons.FIRE or Buttons.UP) }, frames(5) { fire = true; up() })
    }

    @Test
    fun leftBeforeRightAndUpBeforeDown() =
        assertEquals(listOf(Buttons(Buttons.LEFT or Buttons.UP)), frames(1) { left = true; right = true; up = true; down = true })

    @Test
    fun readingClears() {
        val record = Controls.Record().apply { up = true; fire = true; isFireUp = true; second = true }
        pad.read(record)
        assertEquals(listOf(false, false, true, true), record.run { listOf(up, fire, isFireUp, second) })
    }

    private fun Controls.Record.up() { up = true }
}
