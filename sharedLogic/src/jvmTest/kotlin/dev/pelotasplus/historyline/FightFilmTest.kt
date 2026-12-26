package dev.pelotasplus.historyline

import dev.pelotasplus.historyline.computer.Chance
import dev.pelotasplus.historyline.data.Bytes
import dev.pelotasplus.historyline.data.SequenceParts
import dev.pelotasplus.historyline.render.FightFilm
import dev.pelotasplus.historyline.render.FightStage
import dev.pelotasplus.historyline.render.Fighters
import dev.pelotasplus.historyline.render.Framebuffer
import java.security.MessageDigest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals

class FightFilmTest {
    private val parts by lazy { SequenceParts(Original.files) }
    private val stage by lazy { FightStage(Original.files, parts) }

    private fun background(fighters: Fighters) = Framebuffer().also { stage.draw(it, fighters) }

    private fun List<Int>.pair(at: Int) = get(at) to get(at + 1)

    @Test
    fun theBackgrounds() = assertDecoded("stage") { name ->
        val n = name.split(' ', ',').map { it.toInt() }
        val men = n.pair(4)
        bytes(background(Fighters(n[0] - 1 to n[1] - 1, n.pair(2), men, men, n[6], isNear = true, isWinter = n[7] == 1)).pixels)
        1
    }

    @Test
    fun theSameAsThePythonModel() = assertDecoded("fight") { name ->
        val n = name.split(' ', ',').map { it.toInt() }
        val fighters = Fighters(n[0] - 1 to n[1] - 1, n.pair(2), n.pair(4), n.pair(6), n[8], isNear = n[9] == 0, isWinter = n[11] == 1)
        val film = FightFilm(parts, fighters, background(fighters), stage, Chance(n[12], n[13], n[14]))
        var shown = 0
        while (film.step < FightFilm.STEPS) {
            val page = film.advance(everySecond = n[10] == 1) ?: continue
            bytes(MessageDigest.getInstance("SHA-1").digest(page.pixels))
            shown++
        }
        shown
    }

    /** Two fights of the running game, from its memory when they began. */
    @Test
    fun theRecordedFights() {
        for (name in listOf("a", "b")) {
            val memory = Bytes(unpacked("fight/fight-$name.mem.gz"))
            val state = memory.at(0x3C420)
            fun pair(at: Int) = state.u16(at) to state.u16(at - 2)
            val types = pair(0x64D)
            val fighters = Fighters(
                types.first - 1 to types.second - 1, pair(0x649), pair(0x645), pair(0x641), state.u8(0x63E), state.u8(0x143) == 0, state.u16(0x64F) != 0,
            )
            val chance = memory.at(0x3E550 + 0x0AF1).let { Chance(it.u16(0), it.u16(2), it.u16(6)) }
            val first = background(fighters)
            assertContentEquals(unpacked("fight/$name-000.idx.gz"), first.pixels)
            val film = FightFilm(parts, fighters, first, stage, chance)
            var shown = 0
            val compared = listOf(1, 2, 40, 70, 100, 130, 160, 200, 260, 320, 400, 500, 640)
            while (shown < compared.last()) {
                val page = film.advance(state.u16(0x144) != 0) ?: continue
                shown++
                if (shown in compared) assertContentEquals(unpacked("fight/$name-%03d.idx.gz".format(shown)), page.pixels, "$name $shown")
            }
        }
    }

    @Test
    fun theLightRises() {
        val fighters = Fighters(18 to 18, 1 to 1, 6 to 6, 6 to 6, 0, isNear = true, isWinter = false)
        val film = FightFilm(parts, fighters, background(fighters), stage, Chance(1, 473))
        val light = generateSequence { film.advance(false); film.light }.take(70).toList()
        assertEquals((1..63).map { 4 * it + 3 } + List(7) { 255 }, light)
    }
}
