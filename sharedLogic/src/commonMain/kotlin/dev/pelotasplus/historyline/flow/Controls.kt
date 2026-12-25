package dev.pelotasplus.historyline.flow

import dev.pelotasplus.historyline.data.Bytes

/** Keyboard and mouse as the original sees them, see INPUT in historyline.chani. */
internal class Controls(keyTables: Bytes) {
    /** Collected until somebody clears it. */
    class Record {
        var left = false
        var right = false
        var up = false
        var down = false
        var fire = false
    }

    class Key(val scan: Int, val letter: Char?)

    private class Meaning(val scan: Int, val left: Boolean, val right: Boolean, val up: Boolean, val down: Boolean, val fire: Boolean)

    private class Button {
        var isDown = false
        var wentDown = false
    }

    private val meanings: List<List<Meaning>> = List(2) { player -> meanings(keyTables.at(TABLE_SIZE * player)) }
    val players: List<Record> = List(2) { Record() }

    /** The last one, until somebody takes it. */
    var key: Key? = null
    var leftButton = false
    var rightButton = false
    var x = LEFT
        private set
    var y = TOP
        private set

    private val down = mutableSetOf<Int>()
    private val wentDown = mutableSetOf<Int>()
    private val pending = ArrayDeque<Input.KeyDown>()
    private var held: Input.KeyDown? = null
    private var untilRepeat = 0
    private val left = Button()
    private val right = Button()
    private var ticks = 0

    /** The BIOS has the keyboard: the game gets letters, but does not see keys go up and down. */
    var isTyping = false
        set(value) {
            field = value
            key = null
            pending.clear()
        }

    val isAny: Boolean get() = key != null || players.any { it.fire } || leftButton || rightButton

    fun clear() {
        key = null
        players.forEach { it.fire = false }
        leftButton = false
        rightButton = false
    }

    fun put(x: Int, y: Int) {
        this.x = x.coerceIn(LEFT, RIGHT)
        this.y = y.coerceIn(TOP, BOTTOM)
    }

    fun give(input: Input) {
        when (input) {
            is Input.KeyDown -> {
                pending += input
                held = input
                untilRepeat = FIRST_REPEAT
                press(input.scan)
            }
            is Input.KeyUp -> {
                if (held?.scan == input.scan) held = null
                if (!isTyping) down -= input.scan
            }
            is Input.Pointer -> put(input.x, input.y)
            is Input.Button -> with(if (input.isRight) right else left) {
                isDown = input.isDown
                wentDown = wentDown || isDown
            }
            Input.LetGo -> letGo()
        }
    }

    private fun press(scan: Int) {
        if (isTyping) return
        down += scan
        wentDown += scan
    }

    private fun letGo() {
        clear()
        down.clear()
        wentDown.clear()
        pending.clear()
        held = null
        for (button in listOf(left, right)) {
            button.isDown = false
            button.wentDown = false
        }
    }

    fun tick() {
        if (pending.isEmpty()) repeatHeld()
        else if (!isTyping || key == null) key = pending.removeFirst().let { Key(it.scan, if (isTyping) it.letter else null) }
        leftButton = leftButton || left.isDown || left.wentDown
        rightButton = rightButton || right.isDown || right.wentDown
        left.wentDown = false
        right.wentDown = false
        if (++ticks % TICKS_A_LOOK == 0) look()
    }

    private fun repeatHeld() {
        val held = held ?: return
        if (--untilRepeat > 0) return
        untilRepeat = NEXT_REPEAT
        key = Key(held.scan, if (isTyping) held.letter else null)
        press(held.scan)
    }

    private fun look() {
        for ((record, meanings) in players.zip(meanings)) {
            val now = meanings.filter { it.scan in down || it.scan in wentDown }
            if (now.any { it.left || it.right || it.up || it.down }) {
                record.left = now.any { it.left }
                record.right = now.any { it.right }
                record.up = now.any { it.up }
                record.down = now.any { it.down }
            }
            if (now.any { it.fire }) record.fire = true
        }
        wentDown.clear()
    }

    companion object {
        /** Of player 1; that of player 2 follows. */
        const val TABLE_SIZE = 0x63
        private const val KEY_SIZE = 7
        private const val TICKS_A_LOOK = 4
        private const val FIRST_REPEAT = 36
        private const val NEXT_REPEAT = 7
        private const val LEFT = 8
        private const val RIGHT = 298
        private const val TOP = 4
        private const val BOTTOM = 192

        private fun meanings(table: Bytes): List<Meaning> =
            generateSequence(0) { it + KEY_SIZE }.takeWhile { table.u8(it) != 0 }.map { at ->
                fun has(n: Int) = table.u8(at + n) != 0
                Meaning(table.u8(at), has(1), has(2), has(3), has(4), has(5))
            }.toList()
    }
}
