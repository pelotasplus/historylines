package dev.pelotasplus.historyline.flow

import dev.pelotasplus.historyline.flow.View.Mode
import dev.pelotasplus.historyline.render.BattleArt
import dev.pelotasplus.historyline.render.BattlePainter
import dev.pelotasplus.historyline.render.HolderPainter
import dev.pelotasplus.historyline.render.Marks
import dev.pelotasplus.historyline.render.OverviewPainter
import dev.pelotasplus.historyline.render.Pen
import dev.pelotasplus.historyline.rules.Flag
import dev.pelotasplus.historyline.rules.Orders

/** What both sides share while they play: the page and what stands on it, timers, effects, the unit that walks. */
internal class Desk(private val scene: Scene, val art: BattleArt, val battle: Battle) {
    val state = battle.state
    val views = List(2, ::View)
    val marks = Marks(state.hexes.size)
    val pen = Pen(scene.page, art.font)
    val painter = BattlePainter(art, pen, state, marks)
    val holders = HolderPainter(painter, state)
    val overview = OverviewPainter(painter, state)
    val timers = Timers()

    /** A message is in the line of the side and nothing else may be written there. */
    val hasMessage = BooleanArray(2)
    private val lingers = BooleanArray(2)
    private var nextEffect: Int? = null
    var hasEffects = true
    var hasMusic = true
    var walk: Orders.Walk? = null
        private set
    private var isStepDue = false

    /** For a moment after a refusal a second click gives the choice up. */
    var isRefusing = false
        private set
    var areKeysBlocked = false
        private set

    fun isAttacking(side: Int) = battle.attacker == side

    // ---- the lines below

    fun say(side: Int, text: Int) {
        painter.line(side, text)
        hasMessage[side] = true
    }

    /** For as long as it takes to read. */
    fun tell(side: Int, text: Int) {
        say(side, text)
        lingers[side] = true
    }

    fun say(side: Int, text: Int, frames: Int) {
        say(side, text)
        clearLine(side, frames)
    }

    fun clearLine(side: Int, frames: Int) = timers.start(if (side == 0) Timers.Kind.LINE_OF_0 else Timers.Kind.LINE_OF_1, frames)

    fun silence(side: Int) {
        painter.emptyLine(side)
        hasMessage[side] = false
    }

    fun forget(side: Int) {
        painter.emptyLine(side)
        lingers[side] = false
    }

    // ---- effects

    /** At the end of the side's part of the frame; the last one counts. */
    fun effect(number: Int) {
        nextEffect = number
    }

    fun playEffect(side: Int) {
        nextEffect?.let { playNow(it, side) }
        nextEffect = null
    }

    fun playNow(number: Int, side: Int) {
        if (hasEffects) scene.play(Sound.Effect(number, if (side == 0) 11 else 9, EFFECT_VOLUME))
    }

    // ---- the map

    fun window(view: View) {
        painter.window(view)
        painter.marks(view)
    }

    fun hex(side: Int, cell: Int) {
        val view = views[side]
        if (view.mode == Mode.MAP || view.mode == Mode.SIGNS || view.mode == Mode.OVER) painter.hex(view, cell, views[0])
    }

    /** Both halves of a long unit. */
    fun halves(unit: Int): List<Int> = state.units[unit].let { if (!it.isLong) listOf(unit) else if (it.isRear) listOf(unit, unit - 1) else listOf(unit, unit + 1) }

    fun mark(unit: Int, kind: Marks.Kind, side: Int, isOn: Boolean = true) {
        val flag = if (kind == Marks.Kind.CHOSEN) Flag.CHOSEN else Flag.ACTED
        for (half in halves(unit)) {
            val it = state.units[half]
            it.flags = if (isOn) it.flags or flag else it.flags and flag.inv()
            marks.set(it.cell(side), kind, side, isOn)
            hex(side, it.cell(side))
        }
    }

    // ---- time

    fun refuse() {
        isRefusing = true
        timers.start(Timers.Kind.REFUSAL, 4)
    }

    fun blockKeys(frames: Int = 10) {
        areKeysBlocked = true
        timers.start(Timers.Kind.KEYS, frames)
    }

    fun begin(walk: Orders.Walk) {
        this.walk = walk
        timers.start(Timers.Kind.STEP, 0)
        effect(0)
    }

    /** Between the parts of the sides and the cursors. */
    fun step() {
        for (side in 0..1) {
            if (lingers[side]) clearLine(side, READING)
            lingers[side] = false
        }
        if (isStepDue) walk()
        isStepDue = false
    }

    private fun walk() {
        val walk = walk ?: return
        val side = walk.side
        val unit = state.units[walk.index]
        val answer = walk.step { hex(side, it) }
        if (answer == null) return timers.start(Timers.Kind.STEP, state.type(unit).stepTicks)
        this.walk = null
        if (unit.isHeld) hex(side, unit.pos[side] shr 1) else mark(walk.index, Marks.Kind.ACTED, side)
        tell(side, answer.text!!)
    }

    fun endFrame() {
        for (timer in timers.next()) when (timer.kind) {
            Timers.Kind.LINE_OF_0 -> silence(0)
            Timers.Kind.LINE_OF_1 -> silence(1)
            Timers.Kind.STEP -> isStepDue = true
            Timers.Kind.HEX -> hex(battle.attacker, timer.cell)
            Timers.Kind.KEYS -> areKeysBlocked = false
            Timers.Kind.REFUSAL -> isRefusing = false
        }
    }

    companion object {
        const val EFFECT_VOLUME = 220
        private const val READING = 25
    }
}
