package dev.pelotasplus.historyline.rules

/** Bits of units, their types, grounds, buildings and transports, as the original numbers them. */
internal object Flag {
    const val SIDE_1 = 1
    const val NEUTRAL = 2
    const val GROUND = 4
    const val WATER = 8
    const val AIR = 0x10
    const val LONG = 0x40
    const val FRONT = 0x80
    const val CHOSEN = 0x100
    const val ACTED = 0x200
    const val BUILT = 0x400
    const val REPAIRED = 0x800
    const val CARRIER = 0x1000
    const val REAR_OF_CARRIER = 0x2000
    const val IS_LOADED_INTO = 0x3000
    const val HELD = 0x4000
    const val DEAD = 0x8000
    const val TARGETS = 0x3C
}

internal object TypeFlag {
    const val NOT_AFTER_MOVE = 1
    const val COUNTS_AIR = 4

    const val INFANTRY = 1
    const val HIDDEN = 2
    const val MAN_BUILT = 4
    const val BALLOON = 0x10
    const val WORTHLESS = 0x20
    const val CARGO_CLASSES = 0xFC0
    const val DIGS = 0x2000
    const val BUILDS_DEPOT = 0x4000
    const val REPAIRS_ITSELF = 0x8000

    const val NOT_BESIDE = 0x40
    const val UNARMED = 0x80
}

internal object GroundFlag {
    const val HEADQUARTERS = 0x40
    const val DEPOT = 0x100
    const val FACTORY = 0x400
    const val BUILDING = 0x540

    /** Any hex of one, not only the entrance. */
    const val ANY_DEPOT = 0x80
    const val ANY_FACTORY = 0x200
    const val NOT_AIR = 0x4000
    const val FREE = 0x8000
}

internal object HolderFlag {
    const val HEADQUARTERS = 4
    const val FACTORY = 8
    const val DEPOT = 0x10
    const val TRANSPORT = 0x20
}

/** What [BattleUnit.order] says. */
internal object Order {
    const val CARRY = 1
    const val LOAD = 2
    const val MOVE = 3
    const val CAPTURE = 4
    const val ENTER = 5
    const val ATTACK = 9
    const val FOUNDATION = 0x0B
    const val DEPOT = 0x0D
    const val TRENCH = 0x11
}

/** Bits of [BattleUnit.done]. */
internal object Done {
    const val MOVED = 1
    const val ATTACKED = 2
    const val DIES = 4
}

/** Grounds the rules put on the map; one more for side 1 where a side owns them. */
internal object Tile {
    const val HEADQUARTERS = 1
    const val FACTORY = 13
    const val DEPOT = 16
    val depotRest = listOf(20, 18, 19)
    val foundation = listOf(0x15, 0x18, 0x16, 0x17)
    const val SNOW = 0xA5
    const val SNOW_TRENCH = 0x51
}

internal const val NO_UNIT = 0xFF
internal const val INSIDE = 0xF4
internal const val LAST_UNIT = 0xF0

internal infix fun Int.has(bits: Int): Boolean = this and bits != 0

/** Not the same both ways: side 0 takes a neutral [b] for its own, a neutral [a] does not. */
internal fun sameSide(a: Int, b: Int): Boolean = when {
    a has Flag.SIDE_1 -> b has Flag.SIDE_1
    a has Flag.NEUTRAL -> b has Flag.NEUTRAL
    else -> !(b has Flag.SIDE_1)
}
