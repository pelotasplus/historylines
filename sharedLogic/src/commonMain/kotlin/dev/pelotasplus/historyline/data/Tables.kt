package dev.pelotasplus.historyline.data

/** A record of UNIT.DAT; the meaning of each value is in UNITS of historyline.chani. Ranges have 1 added. */
class UnitType(
    val number: Int,
    val name: String,
    val category: String,
    val moves: Int,
    val speed: Int,
    val armour: Int,
    val group: Int,
    val groupAir: Int,
    val classes: Int,
    val targets: Int,
    val rangeAir: Int,
    val rangeGround: Int,
    val hitAir: Int,
    val hitGround: Int,
    val hitWater: Int,
    val flags: Int,
    val flags1: Int,
    val flags2: Int,
    val loads: Int,
    val nearWeight: Int,
    val groundWeight: Int,
    val stepTicks: Int,
    val pictureX: Int,
    val picture: Int,
    val price: Int,
    val room: Int,
    val weight: Int,
)

/** A unit may enter if its type has one of the [classes]. */
class Ground(val flags: Int, val classes: Int, val cost: Int, val costAir: Int, val cover: Int)

internal fun unitTypes(data: ByteArray): List<UnitType> = List(UNIT_TYPES) { n ->
    val b = Bytes(data, 69 * n)
    UnitType(
        number = n,
        category = cp437(b.copy(0x1B, 17)),
        name = cp437(b.copy(0x2C, 17)),
        moves = b.u8(0),
        speed = b.u8(1),
        armour = b.u8(2),
        group = b.u8(3),
        groupAir = b.u8(4),
        classes = b.u8(5),
        targets = b.u16(6),
        rangeAir = b.u8(8),
        rangeGround = b.u8(9),
        hitAir = b.u8(0x0A),
        hitGround = b.u8(0x0B),
        hitWater = b.u8(0x0C),
        flags = b.u16(0x0D),
        flags1 = b.u16(0x0F),
        flags2 = b.u16(0x11),
        loads = b.u16(0x13),
        nearWeight = b.u8(0x15),
        groundWeight = b.u8(0x16),
        stepTicks = b.u8(0x17),
        pictureX = b.u8(0x19),
        picture = b.u8(0x1A),
        price = b.u8(0x3F),
        room = b.u8(0x40),
        weight = b.u8(0x41),
    )
}

internal fun grounds(data: ByteArray): List<Ground> = List(data.size / 6) { n ->
    val b = Bytes(data, 6 * n)
    Ground(b.u16(0), b.u8(2), b.u8(3), b.u8(4), b.u8(5))
}

/** A list of names of 8 letters. */
internal fun names(data: ByteArray): List<String> = List(data.size / 8) { cp437(data.copyOfRange(8 * it, 8 * it + 8)) }

/** GAME.TXT: DOS letters, which the fonts draw by their numbers. */
internal fun gameTexts(data: ByteArray): List<ByteArray> {
    val from = Bytes(data)
    return List(from.u16(0) / 2) { n ->
        val start = from.u16(2 * n)
        var length = 0
        while (from.u8(start + length) != 0) length++
        from.copy(start, length)
    }
}

/** Those of the language of the moment. */
internal fun GameFiles.gameTexts(): List<ByteArray> {
    val german = gameTexts(read("game.txt"))
    val words = translation?.gameTexts ?: return german
    return german.mapIndexed { n, text -> words[n]?.takeIf { it != SAME }?.let(::dosLetters) ?: text }
}

internal fun GameFiles.nameOf(type: UnitType): ByteArray =
    dosLetters(translation?.units?.get(type.number)?.takeIf { it != SAME } ?: type.name)
