package dev.pelotasplus.historyline

import dev.pelotasplus.historyline.flow.Film
import dev.pelotasplus.historyline.flow.Films
import dev.pelotasplus.historyline.flow.Input
import dev.pelotasplus.historyline.flow.Machine
import kotlin.test.Test
import kotlin.test.assertEquals

class FilmsTest {
    private fun machine(name: String): Machine {
        val parts = name.split('-')
        val numbers = parts.drop(1).map { it.toInt() }
        val film = when (parts[0]) {
            "depot" -> if (numbers[0] == 0) Film.DEPOT_LEFT else Film.DEPOT_RIGHT
            "order" -> if (numbers[0] == 0) Film.ORDER_GERMAN else Film.ORDER_FRENCH
            else -> Film.valueOf(parts[0].uppercase())
        }
        return Machine(Original.files) { with(Films(Original.files)) { show(film, numbers.firstOrNull() ?: 0, numbers.lastOrNull() ?: 0) } }
    }

    @Test
    fun allPictures() = assertDecoded("scene") { name ->
        val machine = machine(name)
        var last = ByteArray(64000)
        var count = 0
        while (!machine.isOver) {
            machine.step(emptyList())
            if (machine.page.pixels.contentEquals(last)) continue
            last = machine.page.pixels.copyOf()
            bytes(last)
            count++
        }
        count
    }

    @Test
    fun aKeyDoesNotEndAFilm() {
        fun steps(inputs: (Int) -> List<Input>): Int {
            val machine = machine("destroyed")
            return generateSequence(0) { it + 1 }.first { machine.step(inputs(it)); machine.isOver }
        }
        assertEquals(steps { emptyList() }, steps { if (it % 200 == 50) listOf(Input.KeyDown(1)) else if (it % 200 == 60) listOf(Input.KeyUp(1)) else emptyList() })
    }
}
