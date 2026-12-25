package dev.pelotasplus.historyline

import dev.pelotasplus.historyline.data.Bytes
import dev.pelotasplus.historyline.data.DosProgram
import dev.pelotasplus.historyline.data.RuleTables
import dev.pelotasplus.historyline.data.grounds
import dev.pelotasplus.historyline.data.unitTypes
import dev.pelotasplus.historyline.flow.View
import dev.pelotasplus.historyline.render.BattlePainter
import dev.pelotasplus.historyline.render.Marks
import dev.pelotasplus.historyline.rules.BattleState
import dev.pelotasplus.historyline.rules.BattleUnit
import dev.pelotasplus.historyline.rules.Hexes
import dev.pelotasplus.historyline.rules.Holder
import dev.pelotasplus.historyline.rules.Orders
import dev.pelotasplus.historyline.rules.SideMap
import java.io.ByteArrayInputStream
import java.util.zip.GZIPInputStream
import kotlin.test.assertEquals

internal val ruleTables by lazy { RuleTables(DosProgram(Original.loaded("hl.exe"), DosProgram.HL)) }

internal fun unpacked(capture: String): ByteArray = GZIPInputStream(ByteArrayInputStream(Original.capture(capture))).readBytes()

/** The state of a battle in 1 MB of the running game. */
internal class Memory(name: String, folder: String = "battle") {
    val image = Bytes(unpacked("$folder/$name.mem.gz"))
    private val at = image.at(STATE)

    /** Who attacks in the phase the image shows, or attacked in the turn that is about to end. */
    val attacker = if (at.u8(0x4DB0) == 2) 0 else 1
    val score = at.i32(0x4D37)
    val state: BattleState = state()

    private fun pointer(offset: Int) = image.at(at.u16(offset + 2) * 16 + at.u16(offset))

    private fun state(): BattleState {
        val hexes = Hexes(at.u16(0x4CA8), at.u16(0x4CAA))
        val typeData = at.copy(0x9C5, 51 * 69)
        val types = unitTypes(typeData)
        val maps = listOf(0x17BE, 0x17BA).map(::pointer).map { b ->
            SideMap(ByteArray(hexes.size) { b.u8(2 * it).toByte() }, ByteArray(hexes.size) { b.u8(2 * it + 1).toByte() })
        }
        val state = BattleState(hexes, types, types.map { it.flags1 and 2 == 0 }, grounds(at.copy(0x5AB, 175 * 6)), ruleTables, maps)
        types.indices.forEach { t -> for (side in 0..1) state.counts[t][side] = Bytes(typeData, 69 * t + 0x3D).u8(side) }
        for (n in state.units.indices) state.units[n] = unit(at.at(0x18A4 + 26 * n))
        for ((holders, start) in listOf(state.cargos to 0x311E, state.headquarters to 0x38C6, state.depots to 0x38FE, state.factories to 0x3A16)) {
            for (n in holders.indices) holders[n] = holder(at.at(start + 28 * n))
        }
        state.removeDepth = at.u8(0x17FA)
        state.used = at.u8(0x4CB4)
        state.usedFactories = at.u8(0x4CB5)
        state.usedDepots = at.u8(0x4CB6)
        state.usedCargos = at.u8(0x4CB7)
        for (side in 0..1) {
            val b = at.at(0x4D3B + 23 * side)
            state.forces[side].run { units = b.u8(2); factories = b.u8(3); depots = b.u8(4) }
            state.raw[side] = at.u16(0x2BD + 2 * side)
            val list = image.at(b.u16(0x13) * 16 + b.u16(0x11))
            if (side == attacker) repeat(b.u8(0x15)) { state.attackers[side] += list.u8(it) }
        }
        return state
    }

    private fun unit(b: Bytes) = BattleUnit(
        b.u8(0), b.u8(1), b.u8(2), b.u8(3), b.u16(4), b.u16(6), b.u8(8), b.u8(9), b.u8(10),
        intArrayOf(b.u16(11), b.u16(13)), intArrayOf(b.u8(15), b.u8(16)),
        b.u16(17), b.u8(19), b.u8(20), b.u8(21), b.u8(22), b.u16(23), b.u8(25),
    )

    private fun holder(b: Bytes) = Holder(
        List(2) { side -> IntArray(7) { b.u8(7 * side + it) } }, IntArray(4) { b.u16(14 + 2 * it) },
        intArrayOf(b.u8(22), b.u8(23)), b.u8(24), b.u16(25), b.u8(27),
    )

    val isWinter = image.u8(LEVEL + 0x15) != 0
    val views: List<View> by lazy { List(2, ::view) }

    val marks: Marks by lazy {
        val of = at.at(0x3B62)
        val hexes = state.hexes
        Marks(hexes.size).also { marks ->
            for (cell in 0 until hexes.size) for (side in 0..1) for (kind in Marks.Kind.entries) {
                val bits = of.u8(64 * hexes.row(cell) + hexes.column(cell))
                marks.set(cell, kind, side, bits shr side and kind.bit != 0)
            }
        }
    }

    val facts: List<BattlePainter.Facts> by lazy {
        val orders = Orders(state, listOf(null, null))
        List(2) { side ->
            val record = at.at(0x4D3B + 23 * side)
            BattlePainter.Facts(
                round = at.u16(0x4CBD), code = image.at(LEVEL + 0x0F).let { b -> generateSequence(0) { it + 1 }.map(b::u8).takeWhile { it != 0 }.map { it.toChar() }.joinToString("") },
                best = at.u16(0x4D33), score = at.u16(0x4D37), isAttacking = side == attacker, hidesDepots = at.u8(0x4CAE) and 8 != 0,
                income = List(2, orders::income), attacks = record.u8(0x15), limit = record.u8(0x16).takeIf { it < 0xFF },
            )
        }
    }

    private fun view(side: Int) = View(side).apply {
        val b = at.at(0x4D9A + 0x31 * side)
        fun place(offset: Int) = b.u16(offset) / 2
        val inHolder = b.u8(0x17) == 2
        corner = place(2)
        column = if (inHolder) b.u16(4) else b.u16(0x0C)
        row = if (inHolder) b.u16(6) else b.u16(0x0E)
        putCursor(state.hexes)
        x = b.u16(0x10)
        y = b.u16(0x12)
        mode = View.Mode.entries.first { it.ordinal == b.u8(0x17).let { mode -> if (mode == 7) 6 else mode } }
        step = STEPS[b.u8(0x18)] ?: View.Step.FREE
        if (step == View.Step.LIST && b.u8(0x19) == 2) step = View.Step.LIST_SIGNS
        sign = View.Sign.entries[b.u8(0x1B)]
        unit = b.u16(0x1E)
        slot = b.u16(if (step == View.Step.LIST || step == View.Step.LIST_SIGNS) 0x0A else 0x0E)
        listSlot = b.u16(0x0E)
        scroll = b.u16(0x20)
        hasLetGo = b.u8(0x30) != 0
        if (inHolder) holder = holderAt(b.u16(0x26) * 16 + b.u16(0x24))
    }

    private fun holderAt(address: Int): Holder = listOf(
        state.cargos to 0x311E, state.headquarters to 0x38C6, state.depots to 0x38FE, state.factories to 0x3A16,
    ).firstNotNullOf { (holders, start) -> holders.getOrNull((address - STATE - start).takeIf { it >= 0 }?.div(28) ?: -1) }

    /** The list of what can be built. */
    val builds: List<Int> get() = generateSequence(0) { it + 1 }.map { at.u8(0x17C7 + it) }.takeWhile { it != 0xFF }.toList()

    private companion object {
        /** What the steps are in the original. */
        val STEPS = mapOf(
            0x19 to View.Step.FIRE_IS_DOWN, 0x16 to View.Step.GOAL, 0x17 to View.Step.GOAL_REFUSED, 3 to View.Step.WAY,
            0x18 to View.Step.WAY_REFUSED, 0x13 to View.Step.TARGET, 0x1A to View.Step.TARGET_REFUSED,
            0x0A to View.Step.SLOT, 0x0B to View.Step.SLOT_SIGNS, 0x0C to View.Step.LIST,
        )
        const val LEVEL = 0x39540 + 0x112
        const val STATE = 0x34730
    }
}

private fun ByteArray.text() = joinToString(" ") { "%02x".format(it) }

private fun bytes(vararg parts: Any): ByteArray = parts.flatMap { part ->
    when (part) {
        is IntArray -> part.map { it.toByte() }
        is Int -> listOf(part.toByte())
        is Word -> part.values.flatMap { listOf(it.toByte(), (it shr 8).toByte()) }
        else -> error("$part")
    }
}.toByteArray()

private class Word(vararg val values: Int)

/** The 26 bytes of the original. */
internal fun BattleUnit.pack() = bytes(
    moves, xp, men, menAir, Word(flags, flags2), type, number, cargo, Word(*pos), dir,
    Word(target), order, done, holder, other, Word(keptFlags), slot,
)

/** The 28 bytes of the original. */
internal fun Holder.pack() = bytes(inside[0], inside[1], Word(*places), yields, worth, Word(flags), unit)

private fun BattleState.holders() =
    listOf("headquarters" to headquarters, "depot" to depots, "factory" to factories, "cargo" to cargos)

/** All that both sides share and see, in the order in which ../tools/plays.py hashes it: names and bytes. */
internal fun BattleState.parts(): Sequence<Pair<String, ByteArray>> = sequence {
    units.forEachIndexed { n, unit -> if (!unit.isDead) yield("unit $n" to bytes(n) + unit.pack()) }
    for ((name, holders) in holders()) {
        holders.forEachIndexed { n, holder -> if (!holder.isDead) yield("$name $n" to bytes(n) + holder.pack()) }
    }
    maps.forEachIndexed { side, map -> yield("map $side" to ByteArray(2 * hexes.size) { map.byte(it).toByte() }) }
    yield("used units, cargos, depots, factories, depth" to bytes(used, usedCargos, usedDepots, usedFactories, removeDepth))
    yield("forces" to forces.map { bytes(it.units, it.factories, it.depots) }.reduce(ByteArray::plus))
    yield("numbers" to counts.map { bytes(it) }.reduce(ByteArray::plus))
    yield("raw material" to bytes(Word(*raw)))
}

internal fun assertSame(expected: BattleState, actual: BattleState, message: String) {
    val theirs = expected.parts().toMap()
    val ours = actual.parts().toMap()
    val wrong = (theirs.keys + ours.keys).filter { !theirs[it].contentEquals(ours[it]) }
    assertEquals("", wrong.take(8).joinToString("\n") { name ->
        fun text(b: ByteArray?) = when {
            b == null -> "nothing"
            name.startsWith("map") -> {
                val other = (if (b === theirs[name]) ours else theirs)[name]!!
                b.indices.filter { b[it] != other[it] }.take(12).joinToString { "$it: %02x".format(b[it]) }
            }
            else -> b.text()
        }
        "$name\n  expected ${text(theirs[name])}\n  is       ${text(ours[name])}"
    }, message)
}
