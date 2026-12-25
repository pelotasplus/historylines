package dev.pelotasplus.historyline

import dev.pelotasplus.historyline.rules.Result
import dev.pelotasplus.historyline.rules.resolve
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Folder of captures/battle to number of turns. */
val recordedBattles = mapOf(
    "02" to 12, "06" to 12, "47" to 5, "15" to 8, "22" to 10, "32" to 5, "33" to 5, "50" to 4, "54" to 8, "depot" to 5,
)

class TurnEndTest {
    @Test
    fun recorded() {
        var attacks = 0
        for ((battle, turns) in recordedBattles) for (turn in 1..turns) {
            val memory = Memory("turns-$battle/turn$turn-before")
            attacks += memory.state.attackers[memory.attacker].size
            val result = memory.state.resolve(memory.attacker)
            assertSame(Memory("turns-$battle/turn$turn-after").state, memory.state, "map $battle, turn $turn")
            if (battle == "22" && turn == turns) {
                assertEquals(listOf(Result.HEADQUARTERS_LOST, Result.HEADQUARTERS_TAKEN), result.results)
            } else {
                assertNull(result.results, "map $battle, turn $turn")
            }
        }
        assertTrue(attacks > 600, "$attacks")
    }
}
