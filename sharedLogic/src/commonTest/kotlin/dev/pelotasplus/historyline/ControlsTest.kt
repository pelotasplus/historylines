package dev.pelotasplus.historyline

import dev.pelotasplus.historyline.data.Bytes
import dev.pelotasplus.historyline.flow.Controls
import dev.pelotasplus.historyline.flow.Input
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

const val SPACE = 0x39
const val UP = 0x48

/** Space fires, Up is up; D is up for player 2. */
internal val keyTables = Bytes(
    intArrayOf(
        SPACE, 0, 0, 0, 0, 0xFF, SPACE,
        UP, 0, 0, 0xFF, 0, 0, 0,
        0,
    ).toTable(Controls.TABLE_SIZE) + intArrayOf(0x20, 0, 0, 0xFF, 0, 0, 0, 0).toTable(8),
)

private fun IntArray.toTable(size: Int) = ByteArray(size) { getOrElse(it) { 0 }.toByte() }

class ControlsTest {
    private val controls = Controls(keyTables)
    private val space = Input.KeyDown(SPACE)
    private val spaceUp = Input.KeyUp(SPACE)

    private fun give(vararg inputs: Input) = inputs.forEach(controls::give)
    private fun ticks(count: Int) = repeat(count) { controls.tick() }

    @Test
    fun aShortPressCounts() {
        give(space, spaceUp)
        ticks(4)
        assertTrue(controls.players[0].fire)
        assertFalse(controls.players[1].fire)
        controls.clear()
        ticks(4)
        assertFalse(controls.players[0].fire)
    }

    @Test
    fun aHeldKeyGoesOnFiring() {
        give(space)
        ticks(4)
        controls.clear()
        assertFalse(controls.players[0].fire)
        ticks(4)
        assertTrue(controls.players[0].fire)
    }

    @Test
    fun directionsOfBothPlayers() {
        give(Input.KeyDown(UP), Input.KeyDown(0x20))
        ticks(4)
        assertEquals(listOf(true, true), controls.players.map { it.up })
        assertFalse(controls.isAny && controls.key == null)
    }

    @Test
    fun aHeldKeyComesAgain() {
        fun taken() = controls.key?.scan.also { controls.key = null }
        give(space)
        controls.tick()
        assertEquals(SPACE, taken())
        ticks(35)
        assertNull(controls.key)
        controls.tick()
        assertEquals(SPACE, taken())
        ticks(6)
        assertNull(controls.key)
        controls.tick()
        assertEquals(SPACE, taken())
        give(Input.KeyDown(UP))
        controls.tick()
        assertEquals(UP, taken())
        give(Input.KeyUp(UP))
        ticks(50)
        assertNull(controls.key)
    }

    @Test
    fun lettersComeOnlyWhileTyping() {
        give(Input.KeyDown(0x1E, 'a'), Input.KeyUp(0x1E))
        controls.tick()
        assertNull(controls.key!!.letter)
        controls.isTyping = true
        give(Input.KeyDown(0x1E, 'a'), Input.KeyUp(0x1E))
        controls.tick()
        assertEquals('a', controls.key!!.letter)
    }

    @Test
    fun lettersTypedAtOnceAllCome() {
        controls.isTyping = true
        give(Input.KeyDown(0x2E, 'c'), Input.KeyUp(0x2E), Input.KeyDown(0x17, 'i'), Input.KeyUp(0x17))
        ticks(3)
        val letters = List(3) { controls.key?.letter.also { controls.key = null; controls.tick() } }
        assertEquals(listOf('c', 'i', null), letters)
    }

    /** The original does not see what happens to the keys while a code is typed. */
    @Test
    fun aKeyLetGoWhileTypingStaysHeld() {
        give(space)
        controls.isTyping = true
        give(spaceUp)
        controls.isTyping = false
        controls.clear()
        ticks(4)
        assertTrue(controls.players[0].fire)
        give(space, spaceUp)
        ticks(8)
        controls.clear()
        ticks(4)
        assertFalse(controls.players[0].fire)
    }

    @Test
    fun aKeyHeldWhenTypingEndsCountsOnceItRepeats() {
        controls.isTyping = true
        give(space)
        controls.tick()
        controls.isTyping = false
        controls.clear()
        ticks(32)
        assertFalse(controls.players[0].fire)
        ticks(8)
        assertTrue(controls.players[0].fire)
    }

    @Test
    fun lettingGoOfEverything() {
        give(space, Input.Button(isRight = false, isDown = true), Input.LetGo)
        ticks(50)
        assertFalse(controls.isAny)
        give(space, spaceUp, Input.LetGo)
        ticks(4)
        assertFalse(controls.isAny)
        give(space)
        controls.isTyping = true
        give(Input.LetGo)
        controls.isTyping = false
        ticks(50)
        assertFalse(controls.isAny)
    }

    @Test
    fun thePointerStaysInItsBox() {
        fun at(x: Int, y: Int): Pair<Int, Int> = give(Input.Pointer(x, y)).let { controls.x to controls.y }
        assertEquals(8 to 4, at(0, 0))
        assertEquals(298 to 192, at(319, 199))
        assertEquals(100 to 50, at(100, 50))
    }

    @Test
    fun buttons() {
        give(Input.Button(isRight = true, isDown = true), Input.Button(isRight = true, isDown = false))
        controls.tick()
        assertTrue(controls.rightButton)
        assertFalse(controls.leftButton)
        controls.clear()
        controls.tick()
        assertFalse(controls.isAny)
        give(Input.Button(isRight = false, isDown = true))
        controls.tick()
        controls.clear()
        controls.tick()
        assertTrue(controls.leftButton)
    }
}
