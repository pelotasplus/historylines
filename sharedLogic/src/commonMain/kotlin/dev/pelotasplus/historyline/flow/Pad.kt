package dev.pelotasplus.historyline.flow

import kotlin.jvm.JvmInline

@JvmInline
internal value class Buttons(val bits: Int) {
    val up get() = bits and UP != 0
    val down get() = bits and DOWN != 0
    val left get() = bits and LEFT != 0
    val right get() = bits and RIGHT != 0
    val fire get() = bits and FIRE != 0
    val isDirection get() = bits and FIRE.inv() != 0

    companion object {
        const val UP = 1
        const val DOWN = 2
        const val LEFT = 4
        const val RIGHT = 8
        const val FIRE = 0x10
    }
}

/** Gives a held direction again only after pauses, see read_player 0e22:05f6. */
internal class Pad {
    var pauses: List<Int> = BATTLE
    private var next = 0
    private var wait = 0
    private var last = 0

    fun read(record: Controls.Record): Buttons {
        val fire = if (record.fire) Buttons.FIRE else 0
        val across = if (record.left) Buttons.LEFT else if (record.right) Buttons.RIGHT else 0
        val direction = across or if (record.up) Buttons.UP else if (record.down) Buttons.DOWN else 0
        record.clearPad()
        if (wait > 0) {
            wait--
            if (last == direction) return Buttons(fire)
        }
        if (last != direction) next = 0
        wait = pauses[next]
        last = fire or direction
        next = (next + 1).coerceAtMost(pauses.lastIndex)
        return Buttons(fire or direction)
    }

    companion object {
        val BATTLE = listOf(1, 2, 1)
        val OVERVIEW = listOf(1, 1, 1)
    }
}
