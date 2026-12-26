package dev.pelotasplus.historyline.flow

import dev.pelotasplus.historyline.render.BoardPainter
import dev.pelotasplus.historyline.render.Fighters
import dev.pelotasplus.historyline.render.GreyFade
import dev.pelotasplus.historyline.render.Marks
import dev.pelotasplus.historyline.render.Palette
import dev.pelotasplus.historyline.rules.Event
import dev.pelotasplus.historyline.rules.Fight
import dev.pelotasplus.historyline.rules.Flag
import dev.pelotasplus.historyline.rules.Result
import dev.pelotasplus.historyline.rules.has

/** The end of a turn as the players see it, see THE END OF A TURN in historyline.chani. */
internal class TurnShow(
    private val desk: Desk, private val input: BattleInput, private val colours: Palette, private val films: Films,
    private val fights: FightShow,
) {
    private val battle = desk.battle
    private val state = desk.state
    private val hexes = state.hexes
    private val painter = desk.painter
    private val page = desk.pen.page
    private val board = BoardPainter(painter)
    private val fade = GreyFade(colours)

    private class Explosion(val cell: Int, var left: Int)

    /** The results, once the battle is over. */
    suspend fun Scene.play(sequences: Sequences): List<Result>? {
        val waiting = battle.attacker
        val mover = 1 - waiting
        val places = desk.views.map { it.cell }
        val isQuiet = state.attackers[waiting].isEmpty()
        var hasStopped = false
        var hasFought = false
        var hasCaptured = false
        var results: List<Result>? = null
        val hasScenes = !isQuiet && sequences != Sequences.NONE
        if (isQuiet) toBlack()
        if (hasScenes) fadeOut()
        desk.marks.fill(0)
        for (side in 0..1) painter.emptyLine(side)
        if (!isQuiet && desk.hasMusic) {
            stopMusic()
            hasStopped = true
        }
        for (event in battle.endingTurn()) when (event) {
            is Event.BeforeFight -> {
                hasFought = true
                fight(event, waiting, hasScenes)
            }
            is Event.Fought -> if (hasScenes) sequence(event.fight, waiting, sequences == Sequences.SOME) else losses(event.fight, waiting)
            is Event.BeforeCapture -> {
                hasCaptured = true
                if (desk.hasMusic) {
                    stopMusic()
                    hasStopped = true
                }
                for (side in 0..1) painter.emptyLine(side)
                capture(event.cell, waiting)
                if (!hasFought) fromBlack() else if (hasScenes) fadeIn()
                with(films) { show(if (mover == 0) Film.DEPOT_LEFT else Film.DEPOT_RIGHT) }
            }
            Event.Captured -> pause(50)
            is Event.Over -> results = event.result.results
        }
        if (hasFought || hasCaptured) {
            page.show(desk.art.screen)
            flip()
            battle.chooseMusic()
        }
        beginTurn()
        if (hasStopped) play(battle.music)
        for ((view, cell) in desk.views.zip(places)) {
            view.center(hexes, cell)
            desk.window(view)
            painter.cursor(view)
        }
        flip()
        if (!hasCaptured) if (isQuiet) fromBlack() else if (hasScenes) fadeIn()
        return results
    }

    private fun beginTurn() {
        for (view in desk.views) {
            view.set(View.Mode.MAP)
            desk.tell(view.side, if (desk.isAttacking(view.side)) 0x36 else 0x35)
        }
        for ((n, unit) in state.units.withIndex()) if (!unit.isDead && unit.flags has Flag.ACTED) {
            for (half in desk.halves(n)) desk.marks.set(state.units[half].cell(unit.side), Marks.Kind.ACTED, unit.side)
        }
    }

    // ---- fights

    private suspend fun Scene.fight(event: Event.BeforeFight, waiting: Int, hasScenes: Boolean) {
        val view = desk.views[1 - waiting]
        desk.marks.fill(Marks.Kind.CHOSEN.bit shl view.side)
        for (half in desk.halves(event.attacker) + desk.halves(event.defender)) {
            desk.marks.set(state.units[half].cell(waiting), Marks.Kind.CHOSEN, view.side, false)
        }
        view.center(hexes, state.units[event.attacker].cell(waiting))
        painter.window(view, waiting)
        painter.marks(view)
        desk.marks.fill(0)
        names(event.attacker, event.defender, waiting)
        flip()
        flip()
        board.begin(event.attacker, event.defender, waiting)
        if (hasScenes) {
            flip()
            fadeIn()
        }
        board.long()
        for (n in 0 until BoardPainter.PLACES) {
            repeat(board.man(n)) { play(Sound.Effect(4, volume = Desk.EFFECT_VOLUME)) }
            flip()
            pause(6)
        }
        pause(12)
        if (hasScenes) {
            waitForPress(150)
            fadeOut()
        }
    }

    private suspend fun Scene.sequence(fight: Fight, waiting: Int, everySecond: Boolean) {
        val (attacker, defender) = state.units[fight.attacker] to state.units[fight.defender]
        fun cover(cell: Int) = state.ground(waiting, cell).cover
        val fighters = Fighters(
            attacker.type to defender.type, cover(attacker.cell(waiting)) to cover(fight.target), fight.menBefore, fight.menAfter,
            waiting, fight.isNear, battle.isWinter,
        )
        battle.reseed()
        with(fights) { play(fighters, battle.memories.chance, everySecond, input) }
        palette = colours
        page.show(desk.art.screen)
        flip()
        flip()
    }

    private suspend fun Scene.losses(fight: Fight, waiting: Int) {
        for (n in BoardPainter.PLACES - 1 downTo 0) {
            repeat(board.loss(n)) { play(Sound.Effect(5, volume = Desk.EFFECT_VOLUME)) }
            flip()
            pause(6)
        }
        waitForPress(70)
        flip()
        names(fight.attacker, fight.defender, waiting)
        flip()
        pause(30)
        val fallen = listOf(fight.attacker, fight.defender).filter(fight::hasFallen)
        if (fallen.isNotEmpty() && desk.hasEffects) explode(fallen, waiting)
        waitForPress(80)
    }

    private fun names(attacker: Int, defender: Int, waiting: Int) {
        painter.unitLine(1 - waiting, state.units[defender])
        painter.unitLine(waiting, state.units[attacker])
    }

    private suspend fun Scene.explode(fallen: List<Int>, waiting: Int) {
        val view = desk.views[1 - waiting]
        val pictures = desk.art.explosions
        val explosions = fallen.flatMap { desk.halves(it).mapIndexed { n, half -> Explosion(state.units[half].cell(waiting), pictures + n) } }
        play(Sound.Effect(5, volume = Desk.EFFECT_VOLUME))
        do {
            val burning = explosions.filter { it.left >= 0 }
            for (it in burning) {
                if (it.left < pictures) painter.explosion(view, it.cell, state.maps[waiting].ground(it.cell), it.left)
                if (--it.left < 0) painter.hex(view, it.cell, desk.views[0], waiting)
            }
            flip()
            pause(2)
        } while (burning.isNotEmpty())
    }

    // ---- captures

    private suspend fun Scene.capture(cell: Int, waiting: Int) {
        val view = desk.views[waiting]
        view.center(hexes, cell)
        painter.window(view)
        val kinds = listOf(0, 1).map { it to desk.marks.has(cell, Marks.Kind.ACTED, it) }
        for ((side, _) in kinds) desk.marks.set(cell, Marks.Kind.ACTED, side)
        painter.marks(view)
        for ((side, isOn) in kinds) desk.marks.set(cell, Marks.Kind.ACTED, side, isOn)
        painter.cover(desk.views[1 - waiting])
        flip()
        pause(30)
    }

    // ---- time and colours

    private suspend fun Scene.toBlack() {
        brightness(GreyFade.BRIGHTNESS)
        for (step in fade.toBlack()) {
            palette = step
            retraces(1)
        }
    }

    private suspend fun Scene.fromBlack() {
        brightness(GreyFade.BRIGHTNESS)
        for (step in fade.fromBlack()) {
            palette = step
            retraces(1)
        }
    }

    /** The original always waits for one more. */
    private suspend fun Scene.pause(count: Int) = retraces(count + 1)

    private suspend fun Scene.waitForPress(most: Int) {
        letGo()
        var left = most
        while (left >= 0 && !input.takePress()) {
            pause(3)
            left -= 3
        }
    }

    private suspend fun Scene.letGo() {
        while (input.isPressed) {
            input.takePress()
            pause(3)
        }
    }

    /** As long as it takes. */
    suspend fun Scene.waitForPress() {
        letGo()
        while (!input.takePress()) pause(3)
    }
}
