package dev.pelotasplus.historyline

import dev.pelotasplus.historyline.computer.Chance
import dev.pelotasplus.historyline.data.GameFiles
import dev.pelotasplus.historyline.data.Point
import dev.pelotasplus.historyline.flow.Battle
import dev.pelotasplus.historyline.flow.BattleLoop
import dev.pelotasplus.historyline.flow.Controls
import dev.pelotasplus.historyline.flow.Input
import dev.pelotasplus.historyline.flow.Machine
import dev.pelotasplus.historyline.flow.MemoryStorage
import dev.pelotasplus.historyline.flow.MouseStyle
import dev.pelotasplus.historyline.flow.Sound
import dev.pelotasplus.historyline.flow.Storage
import dev.pelotasplus.historyline.flow.View
import dev.pelotasplus.historyline.flow.View.Mode
import kotlin.test.assertEquals
import kotlin.test.assertTrue

internal class Table(
    level: Int, computers: List<Boolean> = listOf(false, false), val storage: Storage = MemoryStorage(), attacker: Int = 1, val mouse: MouseStyle = MouseStyle(),
    files: GameFiles = Original.files,
) {
    val battle = Battle(Original.files, settings(level, computers), Chance(1, 281), attacker = attacker)
    lateinit var loop: BattleLoop
    lateinit var controls: Controls
    val machine = Machine(files) {
        this@Table.controls = controls
        loop = BattleLoop(this, files, battle, controls, storage, mouse = mouse)
        with(loop) {
            begin()
            play()
        }
    }
    val views: List<View> get() = loop.views
    val hexes get() = battle.state.hexes

    init {
        machine.step(emptyList())
    }

    val heard = mutableListOf<Sound>()

    fun wait(steps: Int, vararg inputs: Input) = repeat(steps) { heard += machine.step(if (it == 0) inputs.toList() else emptyList()) }
    fun heardOf(what: () -> Unit): List<Sound> {
        heard.clear()
        what()
        return heard.toList()
    }
    fun down(vararg scans: Int) = wait(20, *scans.map { Input.KeyDown(it) }.toTypedArray())
    fun up(vararg scans: Int) = wait(20, *scans.map { Input.KeyUp(it) }.toTypedArray())
    fun tap(scan: Int) {
        wait(4, Input.KeyDown(scan))
        wait(16, Input.KeyUp(scan))
    }

    /** Fire held, a direction, both let go. */
    fun sign(player: Keys, direction: Int) {
        down(player.fire)
        down(direction)
        up(player.fire)
        up(direction)
    }

    /** In the middle of the hex, whose window comes there if it has to. */
    fun placeOf(side: Int, cell: Int): Point {
        fun column() = hexes.column(cell) - hexes.column(views[side].corner)
        fun row() = hexes.row(cell) - hexes.row(views[side].corner)
        if (column() !in 0 until View.COLUMNS || row() !in 0 until View.ROWS) put(side, cell)
        return Point(160 * side + 16 * column() + 12, 24 * row() + 12 * (column() and 1) + 12)
    }

    fun handAt(x: Int, y: Int, steps: Int = 12) = wait(steps, Input.Pointer(x, y))
    fun point(side: Int, cell: Int): Unit = placeOf(side, cell).let { handAt(it.x, it.y) }

    fun clickAt(x: Int, y: Int, isRight: Boolean = false, steps: Int = 16) {
        wait(1, Input.Pointer(x, y), Input.Button(isRight, true))
        wait(steps, Input.Button(isRight, false))
    }

    fun click(side: Int, cell: Int, isRight: Boolean = false) = placeOf(side, cell).let { clickAt(it.x, it.y, isRight) }

    fun put(side: Int, cell: Int) = views[side].center(hexes, cell)

    fun until(what: String, steps: Int = 4000, test: () -> Boolean) {
        var n = 0
        while (!test()) {
            machine.step(emptyList())
            assertTrue(n++ < steps, "$what does not happen")
        }
    }

    fun half(side: Int) = Part.entries[side].hash(machine.page)
}

internal enum class Keys(val up: Int, val down: Int, val left: Int, val right: Int, val fire: Int) {
    ONE(0x48, 0x50, 0x4B, 0x4D, 0x39), TWO(0x20, 0x2E, 0x2D, 0x2F, 0x38)
}

internal fun Table.end(player: Keys) {
    val side = player.ordinal
    put(side, battle.state.headquarters[side].cell + hexes.width)
    sign(player, player.left)
    assertEquals(Mode.ENDED, views[side].mode)
}
