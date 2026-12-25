package dev.pelotasplus.historyline.rules

import dev.pelotasplus.historyline.data.Cover
import dev.pelotasplus.historyline.data.UnitType

internal class Fighter(val type: UnitType, val flags: Int, val men: Int, val menAir: Int, val xp: Int, val cover: Cover) {
    constructor(type: UnitType, unit: BattleUnit, cover: Cover) : this(type, unit.flags, unit.men, unit.menAir, unit.xp, cover)

    /** Aeroplanes count apart from men. */
    val strength get() = if (type.flags1 has TypeFlag.COUNTS_AIR) menAir else men
}

/** What the neighbours add: percent of the attacker's strength and of the defender's armour. */
internal class Support(val attack: Int, val armour: Int) {
    companion object { val NONE = Support(0, 0) }
}

private const val MOST_MEN = 6

/** The men left of the attacker and the defender. */
internal fun fight(attacker: Fighter, defender: Fighter, distance: Int, isAdjacent: Boolean, support: Support): Pair<Int, Int> {
    val menA = attacker.strength.coerceIn(1, MOST_MEN)
    val menD = defender.strength.coerceIn(1, MOST_MEN)
    val xpA = attacker.xp + 1
    val xpD = defender.xp + 1

    var hitA = attacker.type.hits(defender)
    val range = if (defender.flags has Flag.AIR) attacker.type.rangeAir else attacker.type.rangeGround
    if (range > 1) hitA -= 3 * hitA * (distance - 1) / (range * 4)
    hitA = supported(hitA, support.attack)
    val hitD = defender.type.hits(attacker)
    val armourA = attacker.type.armour
    val armourD = supported(defender.type.armour, support.armour)

    val lostD = losses(
        power(menA, hitA, xpA, attacker.cover.attack), power(menD, armourD, xpD, defender.cover.defence, 512),
        armourD, xpA, menD, menA,
    )
    val lostA = losses(
        power(menD, hitD, xpD, defender.cover.attack), power(menA, armourA, xpA, attacker.cover.defence),
        armourA, xpD.coerceIn(2, 6), menA, menD,
    )
    val answers = isAdjacent && !(defender.type.targets has (TypeFlag.UNARMED or TypeFlag.NOT_BESIDE)) &&
        attacker.type.flags has (defender.type.targets and Flag.TARGETS)
    return (if (answers) menA - lostA else attacker.strength) to menD - lostD
}

private fun UnitType.hits(enemy: Fighter) = when {
    enemy.flags has Flag.AIR -> hitAir
    enemy.flags has Flag.WATER -> hitWater
    else -> hitGround
}

private fun supported(value: Int, percent: Int): Int = ((value shl 16) + (value shl 16) / 100 * percent) shr 16

private fun power(men: Int, value: Int, xp: Int, cover: Int, by: Int = 256): Int =
    men * value + men * (value * ((xp shl 8) / 6 + 1)) / by + cover * (value / 2)

private fun losses(attack: Int, defence: Int, armour: Int, xp: Int, men: Int, menAgainst: Int): Int {
    var lost = (attack - defence) / (armour * (8 - xp) / 2)
    if (lost <= 0 && defence / men + armour / 2 < attack) lost = 1
    if (lost in 7..11) lost = 6
    return minOf(lost, 2 * menAgainst).coerceIn(0, men)
}

/** How units beside the two fighters help, as [side] sees the map. */
internal fun BattleState.support(attacker: Int, defender: Int, side: Int): Support {
    // a neighbour beyond the map reads the first byte of the map, which is a ground
    val around = hexes.neighbours(units[defender].cell(side)).map { if (it == null) maps[side].ground(0) else maps[side].unit(it) }
    if (attacker !in around) return Support.NONE
    val forAttack = helpers(attacker, defender, side)
    val forDefence = helpers(defender, attacker, side)
    return Support(
        (1..5).sumOf { if (forAttack[it]) tables.surround[it] else 0 } and 0xFF,
        minOf(DEFENCE_HELP * listOf(1, 5).count { forDefence[it] }, MOST_DEFENCE_HELP),
    )
}

private const val DEFENCE_HELP = 0x50
private const val MOST_DEFENCE_HELP = 0x96

/** Around the [target], beginning where its enemy [friend] is: whether a unit there helps that one. */
private fun BattleState.helpers(friend: Int, target: Int, side: Int): List<Boolean> {
    val at = units[target]
    var start = 0
    val helps = hexes.neighbours(at.cell(side)).mapIndexed { i, cell ->
        val there = if (cell == null) NO_UNIT else maps[side].unit(cell)
        if (there == friend) start = i
        there <= LAST_UNIT && type(units[there]).targets.let { mask ->
            (at.flags has (mask and Flag.TARGETS) || at.flags2 has (mask and TypeFlag.HIDDEN)) &&
                !(mask has TypeFlag.NOT_BESIDE) && sameSide(units[there].flags, units[friend].flags)
        }
    }
    return List(6) { helps[(start + it) % 6] }
}
