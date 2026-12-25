package dev.pelotasplus.historyline

import dev.pelotasplus.historyline.data.Cover
import dev.pelotasplus.historyline.data.UnitType
import dev.pelotasplus.historyline.rules.Fighter
import dev.pelotasplus.historyline.rules.Support
import dev.pelotasplus.historyline.rules.TypeFlag
import dev.pelotasplus.historyline.rules.fight
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CombatTest {
    private fun fighter(type: UnitType = unitType(), men: Int = 6, xp: Int = 0) = Fighter(type, type.flags, men, 0, xp, Cover(0, 0))

    private fun fight(a: Fighter, d: Fighter, isAdjacent: Boolean = true, support: Support = Support.NONE) =
        fight(a, d, if (isAdjacent) 1 else 2, isAdjacent, support)

    @Test
    fun menAreNeverFewerThanNone() {
        for (hit in listOf(1, 50, 255)) for (men in 1..6) for (xp in 0..6) {
            val strong = fighter(unitType(hit = hit, armour = 8), men, xp)
            val (a, d) = fight(strong, fighter(unitType(armour = 8), 7 - men))
            assertTrue(a in 0..men && d in 0..7 - men, "$hit $men $xp: $a $d")
        }
    }

    @Test
    fun whoIsNotBesideGetsNoAnswer() {
        val strong = fighter(unitType(hit = 200))
        assertTrue(fight(fighter(), strong).first < 6)
        assertEquals(6, fight(fighter(), strong, isAdjacent = false).first)
    }

    @Test
    fun artilleryAndTheUnarmedDoNotAnswer() {
        for (targets in listOf(TypeFlag.UNARMED or 4, TypeFlag.NOT_BESIDE or 4, 8)) {
            assertEquals(6, fight(fighter(), fighter(unitType(hit = 200, targets = targets))).first)
        }
    }

    @Test
    fun supportOfAHundredPercentDoublesTheStrength() {
        val enemy = fighter(unitType(armour = 40))
        val twiceAsStrong = fight(fighter(unitType(hit = 100)), enemy).second
        assertEquals(twiceAsStrong, fight(fighter(unitType(hit = 50)), enemy, support = Support(100, 0)).second)
        assertTrue(twiceAsStrong < fight(fighter(unitType(hit = 50)), enemy).second)
    }

    @Test
    fun experienceHelps() {
        val enemy = fighter(unitType(armour = 60))
        assertTrue(fight(fighter(xp = 6), enemy).second < fight(fighter(), enemy).second)
    }
}
