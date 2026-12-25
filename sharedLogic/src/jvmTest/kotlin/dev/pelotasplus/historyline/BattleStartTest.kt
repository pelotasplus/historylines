package dev.pelotasplus.historyline

import dev.pelotasplus.historyline.rules.BattleState
import dev.pelotasplus.historyline.rules.battleState
import kotlin.test.Test
import kotlin.test.assertEquals

class BattleStartTest {
    /** Generator and jobs as a battle starts with them. */
    private fun BattleState.atFirst() = sequence {
        yieldAll(parts())
        yield("chance" to byteArrayOf(1, 0, 0x19, 1, 0, 0))
        val job = byteArrayOf(0, 0, 0, 0, -1, -1, 0, 0, 0)
        units.forEachIndexed { n, unit -> if (!unit.isDead) yield("jobs $n" to job + job) }
    }

    @Test
    fun recorded() {
        for (level in listOf(0, 9, 19, 62, 71)) {
            val memory = Memory("map-${level.toString().padStart(2, '0')}").state
            val ours = battleState(Original.files, level)
            memory.raw.fill(0)                                   // two of the images were not taken from a battle's start
            assertSame(memory, ours, "level $level")
        }
    }

    @Test
    fun everyLevelTwice() {
        for (level in 0..71) {
            val expected = plays.getValue(level).first { it.moment == "start" }.sha1
            val first = battleState(Original.files, level)
            assertEquals(expected, sha1Of(first.atFirst()), "level $level")
            first.units.forEach { it.men = 0; it.pos.fill(0) }
            first.maps.forEach { it.setGround(0, 77); it.clearUnits() }
            first.counts.forEach { it.fill(9) }
            assertEquals(expected, sha1Of(battleState(Original.files, level).atFirst()), "level $level again")
        }
    }
}
