package dev.pelotasplus.historyline.flow

import dev.pelotasplus.historyline.data.Bytes
import dev.pelotasplus.historyline.data.Point
import kotlin.math.abs

/** Keyboard and mouse as the original sees them, see INPUT in historyline.chani. */
internal class Controls(keyTables: Bytes) : BattleInput {
    /** Collected until somebody clears it. */
    class Record {
        var left = false
        var right = false
        var up = false
        var down = false
        var fire = false

        /** Fire was pressed again soon after a short press. */
        var second = false

        /** Set at every look without fire. */
        var isFireUp = false

        private var looksDown = 0
        private var looksUp = 0
        private var hasFirst = false
        private var hasFirstEnded = false

        fun clearPad() {
            left = false
            right = false
            up = false
            down = false
            fire = false
        }

        /** Counts as down only if it already was at the look before. */
        internal fun look(isDown: Boolean, wasDown: Boolean) {
            if (isDown) {
                fire = true
                if (looksDown < LONG_PRESS && !hasFirst) {
                    hasFirst = true
                    hasFirstEnded = false
                }
                if (looksDown >= LONG_PRESS || hasFirstEnded) {
                    second = second || looksDown < LONG_PRESS
                    hasFirst = false
                    hasFirstEnded = false
                }
            } else {
                isFireUp = true
                if (looksDown > 0) hasFirstEnded = true else hasFirst = false
            }
            if (isDown && wasDown) looksDown++
            else if (++looksUp > PAUSE) {
                looksDown = 0
                looksUp = 0
            }
        }
    }

    /** [letter] is what the game gets while a code is typed, [typed] what the key says anyway. */
    class Key(val scan: Int, val letter: Char?, val typed: Char?)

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
    private val wasFire = BooleanArray(2)
    private var leftForPad = false
    private var mousePlayer: Int? = null
    private var mouseSpeed = 0
    /** Where the mouse is, once it is known. */
    private var pointer: Pair<Int, Int>? = null
    private var centre = 0 to 0
    private var isPushingTheEdge = false
    private var isLost = false
    private val clicks = ArrayDeque<Click>()
    private var hasMoved = false

    override var isPointing = false
        set(value) {
            if (field == value) return
            field = value
            hasMoved = false
            clicks.clear()
        }

    /** The BIOS has the keyboard: the game gets letters, but does not see keys go up and down. */
    var isTyping = false
        set(value) {
            field = value
            key = null
            pending.clear()
        }

    /** Whether a key that nobody takes is gone at the next tick. */
    var losesKeys = false

    val isAny: Boolean get() = key != null || players.any { it.fire } || leftButton || rightButton

    fun clear() {
        key = null
        players.forEach { it.fire = false }
        leftButton = false
        rightButton = false
        clicks.clear()
    }

    override fun pad(player: Int) = players[player]
    override fun takeKey(): Int = key?.scan.also { key = null } ?: 0

    override fun answer(): Boolean? = when {
        key?.typed?.lowercaseChar() == 'y' -> true
        players.any { it.fire } || key?.scan == SPACE -> false
        clicks.removeFirstOrNull() != null -> false
        else -> null
    }

    override fun digit(): Int? = when (val scan = takeKey()) {
        1 -> -1
        in 2..0x0B -> (scan - 1) % 10
        else -> if (clicks.any { it.isRight }) -1 else null
    }.also { clicks.clear() }

    override val hasKey get() = key != null
    override val isPressed get() = key != null || players.any { it.fire } || clicks.isNotEmpty()
    override fun takePress(): Boolean = isPressed.also { if (it) clear() }

    override fun forgetFire() = players.forEach { it.fire = false }
    override fun takeLoss() = isLost.also { isLost = false }

    /** In a battle the mouse is a pad: each way of [speed] is one step, the left button fires. */
    override fun mouse(player: Int?, speed: Int) {
        mousePlayer = player
        mouseSpeed = speed
        centre = pointer ?: centre
        isPushingTheEdge = false
    }

    override val hand get() = pointer?.let { (x, y) -> Point(x, y) }
    override fun takeMove() = hasMoved.also { hasMoved = false }
    override fun takeClick() = clicks.removeFirstOrNull()
    override fun forgetClicks() = clicks.clear()

    fun put(x: Int, y: Int) {
        if (pointer == null) centre = x to y
        pointer = x to y
        isPushingTheEdge = true
        hasMoved = true
        this.x = if (isPointing) x else x.coerceIn(LEFT, RIGHT)
        this.y = if (isPointing) y else y.coerceIn(TOP, BOTTOM)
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
                if (isPointing && input.isDown && !isDown) clicks += Click(hand ?: Point(x, y), input.isRight)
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
        forget()
        isLost = true
        pointer = null
    }

    /** What is still down counts only when it is pressed again. */
    fun forget() {
        clear()
        down.clear()
        wentDown.clear()
        pending.clear()
        held = null
        hasMoved = false
        for (button in listOf(left, right)) {
            button.isDown = false
            button.wentDown = false
        }
    }

    fun tick() {
        if (losesKeys) key = null
        if (pending.isEmpty()) repeatHeld()
        else if (!isTyping || key == null) key = pending.removeFirst().let(::keyOf)
        leftButton = leftButton || left.isDown || left.wentDown
        rightButton = rightButton || right.isDown || right.wentDown
        leftForPad = leftForPad || left.wentDown
        left.wentDown = false
        right.wentDown = false
        if (++ticks % TICKS_A_LOOK == 0) look()
    }

    private fun keyOf(input: Input.KeyDown) = Key(input.scan, if (isTyping) input.letter else null, input.letter)

    private fun repeatHeld() {
        val held = held ?: return
        if (--untilRepeat > 0) return
        untilRepeat = NEXT_REPEAT
        key = keyOf(held)
        press(held.scan)
    }

    private fun look() {
        for ((player, record) in players.withIndex()) {
            val meanings = meanings[player]
            val now = meanings.filter { it.scan in down || it.scan in wentDown }
            val isMouse = player == mousePlayer && !isPointing
            if (now.any { it.left || it.right || it.up || it.down }) {
                if (isMouse) isPushingTheEdge = false
                record.left = now.any { it.left }
                record.right = now.any { it.right }
                record.up = now.any { it.up }
                record.down = now.any { it.down }
            }
            if (isMouse) record.follow()
            val isFire = now.any { it.fire } || isMouse && (left.isDown || leftForPad)
            record.look(isFire, wasFire[player])
            wasFire[player] = isFire
        }
        leftForPad = false
        wentDown.clear()
    }

    private fun Record.follow() {
        val (x, y) = pointer ?: return
        val across = x - centre.first
        val along = y - centre.second
        when {
            abs(across) >= mouseSpeed -> step(across, 0)
            abs(along) >= mouseSpeed -> step(0, along)
            // The original reads a mouse without a screen, a window has edges.
            isPushingTheEdge -> step((if (x <= 0) -1 else 0) + (if (x >= LAST_X) 1 else 0), (if (y <= 0) -1 else 0) + (if (y >= LAST_Y) 1 else 0), false)
        }
    }

    private fun Record.step(across: Int, along: Int, isWay: Boolean = true) {
        if (across == 0 && along == 0) return
        left = across < 0
        right = across > 0
        up = along < 0
        down = along > 0
        if (isWay) centre = pointer!!
    }

    companion object {
        /** Of player 1; that of player 2 follows. */
        const val TABLE_SIZE = 0x63
        private const val KEY_SIZE = 7
        private const val TICKS_A_LOOK = 4
        private const val SPACE = 0x39
        private const val LONG_PRESS = 25
        private const val PAUSE = 10
        private const val LAST_X = 319
        private const val LAST_Y = 199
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
