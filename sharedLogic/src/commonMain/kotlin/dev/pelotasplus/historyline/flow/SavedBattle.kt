package dev.pelotasplus.historyline.flow

import dev.pelotasplus.historyline.computer.Chance
import dev.pelotasplus.historyline.computer.Job
import dev.pelotasplus.historyline.computer.Role
import dev.pelotasplus.historyline.data.Block
import dev.pelotasplus.historyline.data.Bytes
import dev.pelotasplus.historyline.data.GameFiles
import dev.pelotasplus.historyline.data.SavedGame
import dev.pelotasplus.historyline.data.levels
import dev.pelotasplus.historyline.render.Marks
import dev.pelotasplus.historyline.rules.BattleState
import dev.pelotasplus.historyline.rules.HOLDER_RECORD
import dev.pelotasplus.historyline.rules.Hexes
import dev.pelotasplus.historyline.rules.Holder
import dev.pelotasplus.historyline.rules.UNIT_RECORD
import dev.pelotasplus.historyline.rules.battleState
import dev.pelotasplus.historyline.rules.holderFrom
import dev.pelotasplus.historyline.rules.isSound
import dev.pelotasplus.historyline.rules.pack
import dev.pelotasplus.historyline.rules.unitFrom

/** A battle in which both sides have ended their phase, and what they looked at. */
internal class Loaded(
    val battle: Battle,
    val places: List<View.Place>,
    val signs: List<View.Sign>,
    val marks: Marks,
    val hasMusic: Boolean,
    val hasEffects: Boolean,
)

/** Null if the file is damaged. [menu] gives what the file does not hold. */
internal fun loaded(files: GameFiles, save: SavedGame, menu: BattleSettings, chance: Chance, lastRoles: List<Role>? = null, clock: (() -> Int)? = null): Loaded? {
    val flags = save.block(Block.FLAGS)
    val number = flags.u16(LEVEL)
    val level = levels(files.read("codes.dat")).getOrNull(number) ?: return null
    if (save.header.ascii(CODE, level.code.length) != level.code) return null
    val state = battleState(files, number)
    if (listOf(state.hexes.width, state.hexes.height) != List(2) { save.block(Block.SIZE).u16(2 + 2 * it) }) return null
    state.takeFrom(save)
    val views = VIEWS.map(save::block)
    val places = views.map(::placeFrom)
    if (!state.isSound() || !places.all { it.isOn(state.hexes) }) return null
    val limit = save.header.u8(SIDES + MOVES)
    val settings = BattleSettings(
        level = number,
        isWinter = save.header.u8(WINTER) != 0,
        isComputer = List(2) { save.header.u16(SIDES + SIDE * it) and COMPUTER != 0 },
        moveLimit = limit.takeIf { it != NO_LIMIT },
        showsOwnDepotsOnly = flags.u16(MODES) and OWN_DEPOTS != 0,
        palette = menu.palette, hasBattleScenes = menu.hasBattleScenes, mouseSide = menu.mouseSide, mouseSpeed = menu.mouseSpeed,
    )
    val battle = Battle(
        files, settings, chance, lastRoles, state,
        attacker = if (views[0].u8(PHASE) == ATTACKS) 0 else 1,
        best = flags.i32(BEST), round = flags.u16(ROUND), score = flags.i32(SCORE), clock = clock,
    )
    battle.memories.moves.takeFrom(save.block(Block.MOVES))
    battle.memories.attacks.takeFrom(save.block(Block.ATTACKS))
    val battleFlags = flags.u16(0)
    return Loaded(
        battle, places, views.map { View.Sign.entries.getOrElse(it.u8(SIGN)) { View.Sign.CURSOR } },
        marksFrom(save.block(Block.MARKS), state.hexes), battleFlags and MUSIC != 0, battleFlags and EFFECTS != 0,
    )
}

internal fun saved(
    files: GameFiles, battle: Battle, places: List<View.Place>, signs: List<View.Sign>, marks: Marks, hasMusic: Boolean, hasEffects: Boolean,
): SavedGame = SavedGame.empty().apply {
    val state = battle.state
    val settings = battle.settings
    put(CODE, battle.code.encodeToByteArray())
    bytes[WINTER] = if (settings.isWinter) -1 else 0
    bytes[SCALE] = if (state.hexes.width > 0x20 || state.hexes.height > 0x28) 1 else 2
    for (side in 0..1) {
        val forces = state.forces[side]
        val computer = if (settings.isComputer[side]) COMPUTER else 0
        val limit = settings.moveLimit ?: NO_LIMIT
        for ((n, value) in listOf(computer, 0, forces.units, forces.factories, forces.depots, state.attackers[side].size, limit).withIndex()) {
            bytes[SIDES + SIDE * side + n] = value.toByte()
        }
    }
    putState(files, state)
    put(Block.PALETTE.start, files.read("0${settings.palette}.pal"))
    putFlags(battle, hasMusic, hasEffects)
    for ((side, view) in VIEWS.withIndex()) putView(view, side, places[side], signs[side], state.hexes, side == battle.attacker)
    for (cell in 0 until state.hexes.size) put(Block.MARKS, markAt(cell, state.hexes), marks.byte(cell))
    putJobs(Block.MOVES, battle.memories.moves)
    putJobs(Block.ATTACKS, battle.memories.attacks)
    for (side in 0..1) if (settings.isComputer[side]) putWaitingComputer(side)
}

private fun BattleState.takeFrom(save: SavedGame) {
    for ((side, block) in MAPS.withIndex()) {
        val from = save.block(block)
        for (cell in 0 until hexes.size) {
            maps[side].setGround(cell, from.u8(2 * cell))
            maps[side].setUnit(cell, from.u8(2 * cell + 1))
        }
    }
    for (n in units.indices) units[n] = unitFrom(save.block(Block.UNITS).at(UNIT_RECORD * n))
    for ((block, holders) in holders()) for (n in holders.indices) holders[n] = holderFrom(save.block(block).at(HOLDER_RECORD * n))
    val flags = save.block(Block.FLAGS)
    used = flags.u8(USED)
    usedFactories = flags.u8(USED + 1)
    usedDepots = flags.u8(USED + 2)
    usedCargos = flags.u8(USED + 3)
    val types = save.block(Block.TYPES)
    for ((n, count) in counts.withIndex()) for (side in 0..1) count[side] = types.u8(TYPE * n + COUNTS + side)
    for (side in 0..1) {
        val from = save.header.at(SIDES + SIDE * side)
        with(forces[side]) { units = from.u8(2); factories = from.u8(3); depots = from.u8(4) }
        raw[side] = save.block(Block.RAW).u16(2 * side)
        val list = save.block(ORDERS[side])
        repeat(from.u8(5)) { attackers[side] += list.u8(it) }
    }
}

private fun SavedGame.putState(files: GameFiles, state: BattleState) {
    for ((side, block) in MAPS.withIndex()) for (at in 0 until 2 * state.hexes.size) put(block, at, state.maps[side].byte(at))
    for ((n, unit) in state.units.withIndex()) put(Block.UNITS.start + UNIT_RECORD * n, unit.pack())
    for ((block, holders) in state.holders()) for ((n, holder) in holders.withIndex()) put(block.start + HOLDER_RECORD * n, holder.pack())
    put(Block.TYPES.start, files.read("unit.dat"))
    for ((n, count) in state.counts.withIndex()) {
        val flags = state.types[n].flags1 and NOT_BUILDABLE.inv() or if (state.isBuildable[n]) 0 else NOT_BUILDABLE
        put(Block.TYPES, TYPE * n + FLAGS_1, flags)
        put(Block.TYPES, TYPE * n + COUNTS, *count)
    }
    for (side in 0..1) {
        put(ORDERS[side], 0, *state.attackers[side].toIntArray())
        putWord(Block.RAW, 2 * side, state.raw[side])
    }
    val (width, height) = state.hexes.width to state.hexes.height
    for ((n, value) in listOf(2 * width * height, width, height).withIndex()) putWord(Block.SIZE, 2 * n, value)
}

private fun SavedGame.putFlags(battle: Battle, hasMusic: Boolean, hasEffects: Boolean) {
    val (state, settings) = battle.state to battle.settings
    val hasRoles = settings.level <= FRENCH_CAMPAIGN.last
    val mode = when (settings.isComputer.count { it }) { 0 -> 2; 1 -> 1; else -> 4 }
    putWord(Block.FLAGS, 0, GOES_ON or (if (hasMusic) MUSIC else 0) or (if (hasEffects) EFFECTS else 0) or if (hasRoles) ROLES else 0)
    putWord(Block.FLAGS, MODES, mode or HAS_SOUND or if (settings.showsOwnDepotsOnly) OWN_DEPOTS else 0)
    put(Block.FLAGS, USED, state.used, state.usedFactories, state.usedDepots, state.usedCargos)
    put(Block.FLAGS, LAST_WINDOW, View.lastColumn(state.hexes) shr 1, View.lastRow(state.hexes) shr 1)
    put(Block.FLAGS, FRAME, TICKS_A_FRAME)
    putWord(Block.FLAGS, ROUND, battle.round)
    putWord(Block.FLAGS, LEVEL, settings.level)
    for ((at, value) in listOf(BEST to battle.best, SCORE to battle.score)) for (n in 0..3) put(Block.FLAGS, at + n, value shr 8 * n)
}

private fun SavedGame.putView(block: Block, side: Int, place: View.Place, sign: View.Sign, hexes: Hexes, attacks: Boolean) {
    val view = View(side).apply { goTo(place, hexes) }
    for ((at, value) in listOf(0 to 2 * view.cell, 2 to 2 * view.corner, COLUMN to view.column, ROW to view.row, 0x10 to view.x, 0x12 to view.y)) {
        putWord(block, at, value)
    }
    put(block, PHASE, if (attacks) ATTACKS else MOVES_NOW, HAS_ENDED)
    put(block, SIGN, sign.ordinal)
    put(block, 0x28, 1, 2, 1)
}

/** Its last command, the end of the phase, waits for the next turn. */
private fun SavedGame.putWaitingComputer(side: Int) {
    put(Block.THOUGHTS, 12 * side, 2, 0, 0, 8, 0, 0, 0, 0, 0, 0xFF, 0xFF, 0)
    put(Block.COMMANDS, 73 * side, 3, 0, 0, 0, 0, 0, 0, 0xFF)
    put(Block.COMMANDS, 73 * side + 0x46, 0, 3, 0)
    put(Block.BUTTONS, 32 * side, 0xFF, 0xFF)
}

private fun MutableList<Job>.takeFrom(from: Bytes) = indices.forEach { n ->
    val job = from.at(JOB * n)
    this[n] = Job(job.u16(0), job.s16(2), job.s16(4), job.s16(6), job.u8(8))
}

private fun SavedGame.putJobs(block: Block, jobs: List<Job>) = jobs.forEachIndexed { n, job ->
    for ((at, value) in listOf(job.goal, job.reach, job.value, job.threat).withIndex()) putWord(block, JOB * n + 2 * at, value)
    put(block, JOB * n + 8, job.kind)
}

internal fun placeFrom(view: Bytes) = View.Place(view.u16(2) / 2, view.u16(COLUMN), view.u16(ROW))

private fun View.Place.isOn(hexes: Hexes) = corner < hexes.size && column in 0 until View.COLUMNS && row in 0 until View.ROWS &&
    hexes.column(corner) <= View.lastColumn(hexes) && hexes.row(corner) <= View.lastRow(hexes)

internal fun marksFrom(from: Bytes, hexes: Hexes) = Marks(hexes.size).also { marks ->
    for (cell in 0 until hexes.size) marks.setByte(cell, from.u8(markAt(cell, hexes)))
}

private fun markAt(cell: Int, hexes: Hexes) = 64 * hexes.row(cell) + hexes.column(cell)

private fun BattleState.holders(): List<Pair<Block, MutableList<Holder>>> =
    listOf(Block.FACTORIES to factories, Block.DEPOTS to depots, Block.HEADQUARTERS to headquarters, Block.CARGOS to cargos)

private val MAPS = listOf(Block.MAP_0, Block.MAP_1)
private val ORDERS = listOf(Block.ORDERS_0, Block.ORDERS_1)
private val VIEWS = listOf(Block.VIEW_0, Block.VIEW_1)

// The head of the file.
private const val CODE = 4
private const val WINTER = 0x0A
private const val SCALE = 0x0B
private const val SIDES = 0x0D
private const val SIDE = 7
private const val MOVES = 6
private const val COMPUTER = 2
private const val NO_LIMIT = 0xFF

// Block.FLAGS
private const val MODES = 2
private const val USED = 8
private const val LAST_WINDOW = 0x0D
private const val FRAME = 0x0F
private const val ROUND = 0x11
private const val LEVEL = 0x17
private const val BEST = 0x87
private const val SCORE = 0x8B
private const val TICKS_A_FRAME = 4
private const val GOES_ON = 3
private const val MUSIC = 0x40
private const val EFFECTS = 0x80
private const val ROLES = 0x400
private const val OWN_DEPOTS = 8
private const val HAS_SOUND = 0x30

// Views
private const val COLUMN = 0x0C
private const val ROW = 0x0E
private const val PHASE = 0x16
private const val SIGN = 0x1B
private const val MOVES_NOW = 1
private const val ATTACKS = 2
private const val HAS_ENDED = 5

// Types of units and jobs
private const val TYPE = 69
private const val FLAGS_1 = 15
private const val COUNTS = 0x3D
private const val NOT_BUILDABLE = 2
private const val JOB = 9
