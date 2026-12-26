package dev.pelotasplus.historyline

import dev.pelotasplus.historyline.data.EventList
import dev.pelotasplus.historyline.data.SequenceParts
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SequencesTest {
    private val parts by lazy { SequenceParts(Original.files) }

    private fun Digest.text(value: String, length: Int) = bytes(value.encodeToByteArray().copyOf(length))

    @Test
    fun unitsAreAsInThePythonModel() = assertDecoded("looks") {
        for (look in parts.looks) {
            text(look.picture, 8)
            text(look.attack, 4)
            text(look.defence, 4)
            u16(look.attackFrom, look.defenceFrom)
            look.effects.forEach(::u8)
        }
        parts.looks.size
    }

    @Test
    fun groundsAreAsInThePythonModel() = assertDecoded("grounds") {
        for (ground in parts.grounds) {
            text(ground.left.name, 8)
            text(ground.right.name, 8)
            for (side in listOf(ground.left, ground.right)) u16(side.x, side.y)
        }
        parts.grounds.size
    }

    private fun Digest.write(sequence: EventList): Int {
        for (event in sequence.events) with(event) {
            i32(flags, man, start, end, from.x, from.y, to.x, to.y, from.scaleX, from.scaleY, to.scaleX, to.scaleY, pictures.size, *pictures.toIntArray())
        }
        for (picture in sequence.pictures) {
            u16(picture.key and 0xFF, picture.width, picture.height)
            bytes(picture.pixels)
        }
        return sequence.events.size
    }

    @Test
    fun everySequenceIsAsInThePythonModel() = assertDecoded("sequence") { name -> write(parts.sequence(name)) }

    @Test
    fun everyPairOfUnitsHasItsTwoSequences() {
        val known = decoded("sequence").map { it.file }.toSet()
        val asked = (0..50).flatMap { left -> (0..50).flatMap { right -> parts.names(left, right) } }.toSet()
        assertEquals(known, asked)
    }

    @Test
    fun flyingUnitsChangeTheName() {
        fun begins(left: Int, right: Int) = parts.names(left, right).map { it.first() }
        assertEquals(listOf('V', 'B'), begins(5, 17))
        assertEquals(listOf('F', 'H'), begins(17, 5))
        assertEquals(listOf('F', 'B'), begins(5, 6))
        assertEquals(listOf('V', 'H'), begins(17, 18))
    }

    @Test
    fun picturesAreKept() {
        assertTrue(parts.groups(17, 5)[0] === parts.groups(17, 5)[0])
    }
}
