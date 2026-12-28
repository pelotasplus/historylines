package dev.pelotasplus.historyline.flow

import dev.pelotasplus.historyline.rules.Hexes
import dev.pelotasplus.historyline.rules.Holder
import dev.pelotasplus.historyline.rules.Orders
import dev.pelotasplus.historyline.rules.Reach

/** What a side looks at and does in its half of the screen. */
internal class View(val side: Int) {
    enum class Mode { MAP, SIGNS, HOLDER, OVERVIEW, DETAILS, ENDED, OVER }

    enum class Step {
        /** The mode has just been entered. */
        OPENING,

        /** On the map. */
        FREE, FIRE_IS_DOWN, GOAL, GOAL_REFUSED, WAY, WAY_REFUSED, TARGET, TARGET_REFUSED,

        /** In a building or transport. */
        SLOT, SLOT_SIGNS, LIST, LIST_SIGNS,
    }

    /** The pictures of the cursor. */
    enum class Sign { ATTACK, NOTHING, DETAILS, OVERVIEW, MOVE, CURSOR, WINDOW, BUILD, REPAIR, END, ENTER, SMALL_WINDOW }

    /** A place of the window on the map and of the cursor in it. */
    class Place(val corner: Int, val column: Int, val row: Int)

    var mode = Mode.MAP
    var step = Step.FREE
    var sign = Sign.CURSOR
    var allowed: Set<Sign> = emptySet()

    /** The cell at the upper left of the window. */
    var corner = 0

    /** Of the cursor in the window. */
    var column = 0
    var row = 0

    /** Where the cursor was put last. */
    var cell = 0
        private set
    var x = 0
    var y = 0

    /** Who moves or attacks. */
    var unit = 0
    var reach: Reach? = null
    var way: Orders.Way? = null

    /** While a unit from [holder] chooses its goal. */
    var leaving: Orders.Leaving? = null
    var holder: Holder? = null

    /** Where the window was before it went to the building of [leaving]. */
    var before: Place? = null
    var slot = 0
    var listSlot = 0
    var scroll = 0

    /** The window in the overview. */
    var overviewColumn = 0
    var overviewRow = 0

    /** The computer wants another unit instead. */
    var givesUp = false

    /** Since the last choice. */
    var hasLetGo = false

    val isChoosing get() = mode == Mode.MAP && step >= Step.GOAL && step <= Step.TARGET_REFUSED
    val left get() = side * HALF
    val place get() = Place(corner, column, row)

    fun putCursor(hexes: Hexes) {
        x = left + COLUMN * column
        y = ROW * row + ROW / 2 * (column and 1)
        cell = corner + row * hexes.width + column
    }

    fun goTo(place: Place, hexes: Hexes) {
        corner = place.corner
        column = place.column
        row = place.row
        putCursor(hexes)
    }

    /** The window has even numbers only and stays on the map. */
    fun center(hexes: Hexes, cell: Int) {
        val left = ((hexes.column(cell) - 4) and 1.inv()).coerceAtLeast(0).coerceAtMost(lastColumn(hexes))
        val top = ((hexes.row(cell) - 4) and 1.inv()).coerceAtLeast(0).coerceAtMost(lastRow(hexes))
        goTo(Place(top * hexes.width + left, hexes.column(cell) - left, hexes.row(cell) - top), hexes)
    }

    /** Puts the cursor on [slot]. */
    fun point(slot: Int) {
        x = left + SLOT_X + SLOT_WIDTH * slot
        y = SLOT_Y - SLOT_LIFT * (slot and 1)
    }

    fun set(mode: Mode, step: Step = Step.FREE, sign: Sign = Sign.CURSOR) {
        this.mode = mode
        this.step = step
        this.sign = sign
    }

    companion object {
        const val COLUMNS = 9
        const val ROWS = 7
        const val HALF = 160
        const val COLUMN = 16
        const val ROW = 24
        const val SLOT_X = 13
        const val SLOT_Y = 0x8B
        const val SLOT_WIDTH = 17
        const val SLOT_LIFT = 12

        fun lastColumn(hexes: Hexes) = hexes.width - 10
        fun lastRow(hexes: Hexes) = hexes.height - 8
    }
}
