package dev.pelotasplus.historyline.data

class Step(val x: Int, val y: Int)

class Cover(val attack: Int, val defence: Int)

/** The numbers of the rules that are inside hl.exe. Lists of two: for even and for odd columns. */
internal class RuleTables(
    /** Percent, by the direction from the helped attacker around the enemy. */
    val surround: List<Int>,
    val depotSteps: List<List<Step>>,
    val depotShape: List<List<Step>>,
    /** Three for each step to the target: by column of the digger, then x -1 to 1, then y -1 to 1. */
    val trenchSteps: List<Step>,
    val trenchPieces: List<Int>,
    /** By [Ground.cover]. */
    val cover: List<Cover>,
    /** Which neighbours of a headquarters are guarded, in this order. */
    val guards: List<Int>,
    /** Where a follower goes, seen from its leader. */
    val beside: List<Int>,
) {
    constructor(hl: DosProgram) : this(
        surround = hl.at(STATE, 0x0011).numbers(6),
        depotSteps = listOf(hl.at(STATE, 0x0029), hl.at(STATE, 0x003D)).map { it.steps(10) },
        depotShape = listOf(hl.at(STATE, 0x0051), hl.at(STATE, 0x0059)).map { it.steps(4) },
        trenchSteps = hl.at(STATE, 0x0061).let { b -> List(TRENCHES) { Step(b.s8(2 * it), b.s8(2 * it + 1)) } },
        trenchPieces = hl.at(STATE, 0x00CD).let { b -> List(TRENCHES) { b.u16(2 * it) } },
        cover = hl.at(0x3C41, 0x0008).let { b -> List(9) { Cover(b.s8(2 * it), b.s8(2 * it + 1)) } },
        guards = hl.at(0x3C3C, 0x0006).numbers(6),
        beside = hl.at(0x3C3F, 0x0004).numbers(6),
    )

    companion object {
        private const val STATE = 0x3473
        private const val TRENCHES = 54

        private fun Bytes.numbers(count: Int) = List(count) { u8(it) }
        private fun Bytes.steps(count: Int) = List(count) { Step(s8(it), s8(count + it)) }
    }
}
