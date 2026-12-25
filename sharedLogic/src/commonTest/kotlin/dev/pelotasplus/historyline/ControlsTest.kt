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

    private fun looks(count: Int) = ticks(4 * count)

    @Test
    fun fireIsUpAtEveryLookWithout() {
        val record = controls.players[0]
        give(space)
        looks(2)
        assertFalse(record.isFireUp)
        give(spaceUp)
        looks(1)
        assertTrue(record.isFireUp)
        record.isFireUp = false
        looks(1)
        assertTrue(record.isFireUp)
    }

    private fun isSecond(first: Int, gap: Int, second: Int): Boolean {
        val controls = Controls(keyTables)
        fun looks(count: Int) = repeat(4 * count) { controls.tick() }
        for ((down, up) in listOf(first to gap, second to 0)) {
            controls.give(space)
            looks(down)
            controls.give(spaceUp)
            looks(up)
        }
        return controls.players[0].second
    }

    @Test
    fun aSecondPressSoonAfterTheFirst() {
        assertTrue(isSecond(2, 1, 1))
        assertTrue(isSecond(2, 9, 1))
        assertFalse(isSecond(2, 12, 1))
        assertFalse(isSecond(1, 2, 1))
        assertFalse(isSecond(27, 2, 1))
    }

    private fun moved(vararg to: Pair<Int, Int>, player: Int = 0, speed: Int = 10): List<Int> {
        val controls = Controls(keyTables)
        controls.put(100, 100)
        controls.mouse(player, speed)
        return to.map { (x, y) ->
            controls.give(Input.Pointer(x, y))
            repeat(4) { controls.tick() }
            controls.players[player].run {
                val seen = (if (left) 4 else 0) + (if (right) 8 else 0) + (if (up) 1 else 0) + (if (down) 2 else 0)
                left = false; right = false; up = false; down = false
                seen
            }
        }
    }

    @Test
    fun theWayOfTheMouseAddsUpToTheSpeed() {
        assertEquals(listOf(8, 0), moved(111 to 100, 111 to 100))
        assertEquals(listOf(0, 8), moved(109 to 100, 112 to 100))
        assertEquals(listOf(4, 1, 2), moved(90 to 100, 90 to 90, 90 to 100, player = 1))
        assertEquals(listOf(0), moved(149 to 100, speed = 50))
    }

    @Test
    fun aPointerAtTheEdgeGoesOn() = assertEquals(listOf(4, 4, 4, 8, 1), moved(0 to 100, 0 to 100, 0 to 100, 20 to 0, 20 to 0))

    @Test
    fun aPointerThatRestsAtTheEdgeLeavesTheCursorToTheKeys() {
        val pad = controls.players[0]
        fun seen(): List<Boolean> {
            pad.clearPad()
            looks(2)
            return listOf(pad.left, pad.up)
        }
        give(Input.Pointer(0, 100))
        controls.mouse(0, 10)
        assertEquals(listOf(false, false), seen(), "It was there before the battle")
        give(Input.Pointer(0, 101))
        assertEquals(listOf(true, false), seen())
        give(Input.KeyDown(UP))
        assertEquals(listOf(false, true), seen())
        give(Input.KeyUp(UP))
        assertEquals(listOf(false, false), seen())
    }

    @Test
    fun inABattleTheLeftButtonFires() {
        controls.mouse(1, 10)
        give(Input.Button(isRight = false, isDown = true), Input.Button(isRight = false, isDown = false))
        looks(1)
        assertEquals(listOf(false, true), controls.players.map { it.fire })
        controls.mouse(null, 10)
        controls.players[1].fire = false
        give(Input.Button(isRight = false, isDown = true), Input.Pointer(200, 100))
        looks(1)
        assertFalse(controls.players.any { it.fire || it.right })
        assertTrue(controls.leftButton)
    }
}
