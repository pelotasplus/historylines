package dev.pelotasplus.historyline.flow

import dev.pelotasplus.historyline.data.GameFiles
import dev.pelotasplus.historyline.data.Point
import dev.pelotasplus.historyline.flow.View.Mode
import dev.pelotasplus.historyline.flow.View.Sign
import dev.pelotasplus.historyline.flow.View.Step
import dev.pelotasplus.historyline.render.BattleArt
import dev.pelotasplus.historyline.render.BattlePainter
import dev.pelotasplus.historyline.render.Framebuffer
import dev.pelotasplus.historyline.render.Marks
import dev.pelotasplus.historyline.render.MenuPainter
import dev.pelotasplus.historyline.render.Palette
import dev.pelotasplus.historyline.rules.Result
import dev.pelotasplus.historyline.rules.TypeFlag
import dev.pelotasplus.historyline.rules.has
import dev.pelotasplus.historyline.rules.sameSide

/** A battle as the original's main loop plays it, frame by frame, see THE MAIN LOOP in historyline.chani. */
internal class BattleLoop(
    private val scene: Scene,
    private val files: GameFiles,
    private val battle: Battle,
    private val input: BattleInput,
    private val storage: Storage = MemoryStorage(),
    fights: FightShow = FightShow(files),
    private val mouse: MouseStyle = MouseStyle(),
) {
    private val art = BattleArt(files, battle.isWinter)
    private val desk = Desk(scene, art, battle)
    val views = desk.views
    val page = scene.page
    val marks get() = desk.marks
    private val state = battle.state
    private val painter = desk.painter
    private val pen = desk.pen
    val palette = Palette(files.read("0${battle.settings.palette}.pal"))
    private val hand by lazy { MenuPainter(files).let { palette.matched(it.pointer, it.palette) } }
    private val map = MapHand(desk)
    val holders = HolderHand(desk)
    val pointer = PointerHand(desk, map, holders)
    private val turn = TurnShow(desk, input, palette, Films(files), fights)
    val hasMusic get() = desk.hasMusic
    private val pads = List(2) { Pad() }
    private var computers = computers(haveEnded = false)

    /** The player waits for the end of the computer's thoughts. */
    private var thinksAlone = false

    /** What lies under the cursors of the overviews. */
    private val under = arrayOfNulls<ByteArray>(2)
    private var key = 0
    private var click: Click? = null
    private var hasMoved = false
    var results: List<Result>? = null
        private set
    private var isOver = false
    private var frameTicks = FRAME
    private var hasMouse = true
    private val hasJoystick = BooleanArray(2) { true }
    private var mouseWay = FIRST_MOUSE_WAY
    private var mouseSpeed = battle.settings.mouseSpeed
    private var sequences = if (battle.settings.hasBattleScenes) Sequences.ALL else Sequences.NONE

    private fun computers(haveEnded: Boolean) =
        List(2) { side -> if (battle.settings.isComputer[side]) ComputerHand(desk, holders, views[side], haveEnded) else null }

    /** The first page of a saved battle. */
    fun begin(loaded: Loaded) {
        desk.hasMusic = loaded.hasMusic
        desk.hasEffects = loaded.hasEffects
        for (cell in 0 until state.hexes.size) desk.marks.setByte(cell, loaded.marks.byte(cell))
        begin(loaded.places, loaded.signs)
    }

    /** The first page. With [signs] both sides have ended the phase. */
    fun begin(places: List<View.Place>? = null, signs: List<Sign>? = null) {
        computers = computers(haveEnded = signs != null)
        page.show(art.screen)
        for (view in views) {
            if (places == null) view.center(state.hexes, state.headquarters[view.side].cell + state.hexes.width)
            else view.goTo(places[view.side], state.hexes)
            desk.window(view)
            painter.emptyLine(view.side)
            if (signs != null) view.set(Mode.ENDED, sign = signs[view.side])
        }
        setUpMouse()
    }

    private fun setUpMouse() {
        input.isPointing = mouse.isPointing
        scene.isPointerShown = mouse.isPointing
        scene.hand = if (mouse.isPointing) hand else null
        if (mouse.isPointing) input.mouse(null, 0) else input.mouse(battle.settings.mouseSide.takeIf { hasMouse }, mouseWay)
    }

    private fun followStyle() {
        if (mouse.isPointing == input.isPointing) return
        for (view in views) if (computers[view.side] == null) {
            pointer.forget(view)
            if (view.isChoosing) map.cancel(view, isSilent = true)
        }
        setUpMouse()
    }

    suspend fun Scene.play() {
        input.forgetClicks()
        while (!isOver) {
            ticks = 0
            key = 0
            followStyle()
            click = input.takeClick()
            if (click != null) thinksAlone = false
            hasMoved = input.takeMove()
            for (view in views) half(view)
            desk.step()
            views.forEach(::cursor)
            views.forEach(pointer::draw)
            flip()
            desk.endFrame()
            untilTicks(frameTicks)
        }
        input.isPointing = false
        isPointerShown = false
        scene.hand = null
    }

    private fun cursor(view: View) {
        if (view.mode == Mode.OVERVIEW) under[view.side] = page.half(view.left)
        painter.cursor(view)
    }

    private suspend fun Scene.half(view: View) {
        val side = view.side
        input.takeKey().let { if (it != 0) key = it }
        val computer = computers[side]
        val pad = if (computer == null) input.pad(battle.playerOf(side)) else Controls.Record().apply { isFireUp = true }
        if (input.takeLoss()) views.filter { computers[it.side] == null }.forEach(::dropSign)
        val buttons = if (computer == null) pads[side].read(pad) else buttons(computer, side)
        val click = if (input.isPointing && computer == null) {
            pointer.play(view, pad, buttons, input.hand, hasMoved, this@BattleLoop.click?.takeIf { it.at.x / View.HALF == side })
        } else null
        if (!buttons.isDirection && view.mode == Mode.MAP && !pointer.isOpen(side)) unitLine(view)
        if (key == ESCAPE && !desk.areKeysBlocked) askForTheEnd() else functionKey()
        if (view.mode == Mode.MAP) map.play(view, pad, buttons, scrolls = computer != null || !input.isPointing)
        if (view.mode == Mode.SIGNS) map.signs(view, buttons)
        when (view.mode) {
            Mode.OVERVIEW -> overview(view, pad, buttons, click)
            Mode.DETAILS -> details(view, pad, buttons.fire || click != null)
            else -> Unit
        }
        if (view.mode == Mode.HOLDER && !pointer.rests(side)) holders.play(view, pad, buttons)
        if (view.mode == Mode.ENDED) ended(view, buttons.fire || click?.isRight == true, isOn = click?.isRight == false)
        if (view.mode == Mode.OVER) over()
        desk.playEffect(side)
    }

    private fun dropSign(view: View) {
        val isOpen = view.mode == Mode.SIGNS || view.mode == Mode.HOLDER && (view.step == Step.SLOT_SIGNS || view.step == Step.LIST_SIGNS)
        if (isOpen) view.sign = Sign.CURSOR
    }

    private suspend fun Scene.buttons(computer: ComputerHand, side: Int): Buttons {
        if (thinksAlone) {
            input.takePress()
            val before = page.pixels.copyOf()
            painter.line(side, 0x64)
            flip()
            before.copyInto(page.pixels)
            do {
                computer.next()
                retraces(1)
            } while (computer.isThinking && !input.isPressed)
            desk.hasMessage.fill(false)
            thinksAlone = false
        } else computer.next()
        desk.tell(side, computer.message)
        if (computer.isThinking && !desk.isAttacking(side)) painter.progress(side, battle.progress(side))
        return computer.buttons
    }

    /** What is known of the unit under the cursor; in the phase of attack its target flashes. */
    private fun unitLine(view: View) {
        val side = view.side
        val index = state.maps[side].unit(view.cell)
        val there = state.units.getOrNull(index) ?: return
        if (there.flags2 has TypeFlag.MAN_BUILT || !painter.isSeen(there, side) || desk.hasMessage[side]) return
        val unit = state.units[state.front(index)]
        if (desk.isAttacking(side) && unit.target != 0 && sameSide(side, unit.flags)) {
            val target = unit.target shr 1
            desk.timers.start(Timers.Kind.HEX, 1, target)
            val wasMarked = desk.marks.has(target, Marks.Kind.TARGET, side)
            desk.marks.set(target, Marks.Kind.TARGET, side)
            desk.hex(side, target)
            desk.marks.set(target, Marks.Kind.TARGET, side, wasMarked)
        }
        painter.unitLine(side, unit)
        desk.clearLine(side, 5)
    }

    // ---- keys for both sides

    private suspend fun Scene.askForTheEnd() {
        desk.say(0, 0x3E)
        desk.say(1, 0x3F)
        flip()
        var answer = input.answer()
        while (answer == null) {
            retraces(1)
            answer = input.answer()
        }
        if (answer) {
            isOver = true
            return
        }
        for (side in 0..1) desk.clearLine(side, 5)
        input.forgetFire()
        input.forgetClicks()
        // Else the other side asks again, which fire answers as long as it is held.
        if (input.isPointing) key = 0
    }

    private suspend fun Scene.functionKey() {
        if (key == F4) {
            desk.say(0, 0x59)
            pen.number(art.frequencies[0], 0x63, 0xBD)
            pen.number(art.frequencies[1], 0x79, 0xBD)
            desk.clearLine(0, 5)
            return
        }
        if (desk.areKeysBlocked) return
        var side = 0
        var frames = 7
        val text = when (key) {
            F2 -> {
                frames = 5
                desk.hasMusic = !desk.hasMusic
                if (desk.hasMusic) play(battle.music) else stopMusic()
                if (desk.hasMusic) 0x55 else 0x56
            }
            F3 -> {
                frames = 5
                desk.hasEffects = !desk.hasEffects
                if (desk.hasEffects) 0x57 else 0x58
            }
            F5 -> {
                hasJoystick[0] = !hasJoystick[0]
                if (hasJoystick[0]) 0x66 else 0x65
            }
            F6 -> {
                side = 1
                hasJoystick[1] = !hasJoystick[1]
                if (hasJoystick[1]) 0x68 else 0x67
            }
            F7 -> {
                if (input.isPointing) return
                hasMouse = !hasMouse
                mouseWay = FIRST_MOUSE_WAY
                setUpMouse()
                if (hasMouse) 0x69 else 0x6A
            }
            F8 -> {
                if (!hasMouse || input.isPointing) return
                mouseSpeed = (mouseSpeed + 1) % MOUSE_WAYS.size
                mouseWay = MOUSE_WAYS[mouseSpeed]
                setUpMouse()
                0x6B + mouseSpeed
            }
            F9 -> {
                frames = 5
                sequences = Sequences.entries[(sequences.ordinal + 1) % 3]
                sequences.text
            }
            else -> return
        }
        desk.say(side, text, frames)
        desk.blockKeys()
    }

    // ---- overview and details

    private fun overview(view: View, pad: Controls.Record, buttons: Buttons, click: Click?) {
        val hexes = state.hexes
        val scale = desk.overview.scale
        if (view.step == Step.OPENING) {
            view.overviewColumn = hexes.column(view.corner)
            view.overviewRow = hexes.row(view.corner)
            desk.overview.screen(view)
            desk.effect(0)
            pads[view.side].pauses = Pad.OVERVIEW
            view.step = Step.FREE
        } else {
            page.setHalf(view.left, under[view.side]!!)
            if (buttons.fire) return closeOverview(view, pad, goes = true)
            if (click != null) {
                if (!click.isRight) frameAt(view, click.at)
                return closeOverview(view, pad, goes = !click.isRight)
            }
            if (hasMoved) input.hand?.takeIf { it.x / View.HALF == view.side && computers[view.side] == null }?.let { frameAt(view, it) }
            if (buttons.up && view.overviewRow > 0) view.overviewRow -= 2
            if (buttons.down && view.overviewRow < View.lastRow(hexes)) view.overviewRow += 2
            if (buttons.left && view.overviewColumn > 0) view.overviewColumn -= 2
            if (buttons.right && view.overviewColumn < View.lastColumn(hexes)) view.overviewColumn += 2
        }
        view.x = desk.overview.x(view.side) + (view.overviewColumn shl scale)
        view.y = desk.overview.y + (view.overviewRow shl scale)
    }

    /** The window with this place in its middle. */
    private fun frameAt(view: View, at: Point) {
        val scale = desk.overview.scale
        val column = (at.x - desk.overview.x(view.side) shr scale) - View.COLUMNS / 2
        val row = (at.y - desk.overview.y shr scale) - View.ROWS / 2
        view.overviewColumn = column.coerceIn(0, View.lastColumn(state.hexes)) and 1.inv()
        view.overviewRow = row.coerceIn(0, View.lastRow(state.hexes)) and 1.inv()
    }

    /** [goes]: to the frame; else the window stays where it was. */
    private fun closeOverview(view: View, pad: Controls.Record, goes: Boolean) {
        val corner = if (goes) view.overviewRow * state.hexes.width + view.overviewColumn else view.corner
        view.set(Mode.MAP, Step.FIRE_IS_DOWN)
        view.goTo(View.Place(corner, view.column, view.row), state.hexes)
        desk.window(view)
        pads[view.side].pauses = Pad.BATTLE
        pad.isFireUp = false
    }

    private fun details(view: View, pad: Controls.Record, isClosing: Boolean) {
        val side = view.side
        if (view.step == Step.OPENING) {
            val there = state.maps[side].unit(view.cell)
            val unit = state.units.getOrNull(there)
            view.step = Step.FREE
            if (unit != null && painter.isSeen(unit, side)) {
                view.unit = state.front(there)
                painter.unitScreen(view, view.unit)
            } else painter.information(view, facts(side))
            desk.effect(0)
        }
        if (isClosing) {
            view.set(Mode.MAP, Step.FIRE_IS_DOWN)
            pad.isFireUp = false
            desk.window(view)
        }
    }

    private fun facts(side: Int) = BattlePainter.Facts(
        battle.round, battle.code, battle.best, battle.score, desk.isAttacking(side), battle.showsOwnDepotsOnly,
        List(2, battle.orders::income), state.attackers[side].size, battle.settings.moveLimit,
    )

    // ---- the end of a phase

    /** [isBack] takes the end back, [isOn] goes on once both have ended. */
    private suspend fun Scene.ended(view: View, isBack: Boolean, isOn: Boolean) {
        val side = view.side
        if (isBack) {
            view.set(Mode.MAP)
            desk.tell(side, 0x34)
            frameTicks = FRAME
        } else if (views[1 - side].mode != Mode.ENDED) {
            desk.say(side, if (desk.isAttacking(side)) 0x33 else 0x32)
            if (computers[side] != null) return
            thinksAlone = computers[1 - side]?.isThinking == true
            if (computers[1 - side] != null) frameTicks = 0
        } else if (key == F1 || isOn || computers.none { it == null }) {
            frameTicks = FRAME
            key = 0
            isPointerShown = false
            results = with(turn) { play(sequences) }
            input.forgetClicks()
            isPointerShown = input.isPointing
            computers.forEach { it?.beginTurn() }
            if (results != null) views.forEach { it.mode = Mode.OVER }
        } else {
            frameTicks = FRAME
            if (key == D) save()
            else {
                desk.say(0, 0x52)
                desk.say(1, 0x3F)
            }
        }
    }

    private suspend fun Scene.save() {
        val left = views[0]
        desk.window(left)
        painter.dim(left)
        painter.text(0x24, 0x24, 0x1E, art.first)
        painter.text(0x20, 0x42, 0x1D, art.first)
        painter.text(0x2E, 0x88, 0x1C, art.first)
        flip()
        var number = input.digit()
        while (number == null) {
            retraces(1)
            number = input.digit()
        }
        var text = 0x5A
        if (number >= 0) {
            val save = saved(files, battle, views.map { it.place }, views.map { it.sign }, desk.marks, desk.hasMusic, desk.hasEffects)
            val isDone = write(storage, saveName(number), save.bytes)
            desk.window(left)
            flip()
            text = if (isDone) 0x5B else 0x5C
        }
        desk.say(0, text)
        desk.clearLine(0, 5)
        desk.blockKeys(4)
        input.forgetClicks()
        desk.window(left)
        flip()
        key = 0
    }

    /** Shown and waited for in the part of each side. */
    private suspend fun Scene.over() {
        val results = results!!
        val (winner, loser) = when {
            Result.HEADQUARTERS_TAKEN in results -> 0x3C to 0x3D
            Result.WON in results -> 0x41 to 0x42
            else -> 0x42 to 0x42
        }
        for (side in 0..1) desk.say(side, if (results[side] == Result.HEADQUARTERS_TAKEN || results[side] == Result.WON) winner else loser)
        flip()
        with(turn) { waitForPress() }
        isOver = true
    }

    private companion object {
        const val FRAME = 4
        const val FIRST_MOUSE_WAY = 10
        val MOUSE_WAYS = listOf(50, 10, 3)
        const val ESCAPE = 1
        const val D = 0x20
        const val F1 = 0x3B
        const val F2 = 0x3C
        const val F3 = 0x3D
        const val F4 = 0x3E
        const val F5 = 0x3F
        const val F6 = 0x40
        const val F7 = 0x41
        const val F8 = 0x42
        const val F9 = 0x43

        fun Framebuffer.half(left: Int): ByteArray = ByteArray(View.HALF * BattlePainter.BOTTOM) { pixels[Framebuffer.WIDTH * (it / View.HALF) + left + it % View.HALF] }

        fun Framebuffer.setHalf(left: Int, half: ByteArray) = half.forEachIndexed { n, value -> pixels[Framebuffer.WIDTH * (n / View.HALF) + left + n % View.HALF] = value }
    }
}
