package dev.pelotasplus.historyline

import dev.pelotasplus.historyline.render.FirstBattle
import dev.pelotasplus.historyline.render.Palette
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals

class FirstBattleTest {
    private val first by lazy { FirstBattle(Original.files) }

    /** The recording was made a little later: it has the two cursors and their message bars. */
    @Test
    fun battle() {
        val theirs = Original.capture("boot/battle-later.idx")
        val ours = first.frame.pixels
        fun leftOut(x: Int, y: Int) = (x in 16..39 && y in 84..107) || (x in 240..263 && y in 132..155) ||
            (y in 188..196 && (x in 5..148 || x in 165..308))
        assertEquals(emptyList(), ours.indices.filter { ours[it] != theirs[it] && !leftOut(it % 320, it / 320) })
        assertContentEquals(Original.capture("boot/battle-later.pal"), first.palette.vga(Palette.FULL))
    }
}
