package dev.pelotasplus.historyline.flow

import dev.pelotasplus.historyline.data.Point
import dev.pelotasplus.historyline.render.MenuPainter

internal const val CODE_LENGTH = 5
internal const val ESCAPE = 0x01
private const val BACKSPACE = 0x0E
private const val CURSOR = ']'.code.toByte()
private const val END: Byte = 0
private const val HEIGHT = 0x18
private const val BLINK = 15

/**
 * A code is typed over [code] in the text at [at], and returned. A letter typed while the cursor is on is drawn over it
 * and leaves a rest behind, as in the original (menu_entry).
 */
internal suspend fun Scene.enterCode(painter: MenuPainter, at: Point, code: String): String {
    val first = MenuPainter.CODE_AT
    val text = painter.codeText(code).copyOf(first + CODE_LENGTH + 2)
    var place = first
    var isCursorHidden = true
    var turns = 0

    fun shown() = text.copyOf(text.indexOf(END))
    fun clear() = painter.ground(page, MenuPainter.Ground.MENU, at.x, at.y - 2, painter.width(shown()), HEIGHT)
    fun write() = painter.write(page, at.x, at.y, shown())
    fun endHere(hasCursor: Boolean) {
        if (hasCursor) text[place] = CURSOR
        text[if (hasCursor) place + 1 else place] = END
    }

    clear()
    text[place] = END
    text[place + 1] = CURSOR
    write()
    controls.isTyping = true
    while (true) {
        val key = controls.key
        controls.key = null
        val letter = key?.letter?.uppercaseChar()
        if (letter != null && letter in 'A'..'Z' && place < first + CODE_LENGTH) {
            text[place++] = letter.code.toByte()
            endHere(isCursorHidden)
            play(Sound.Effect(MOVED))
        } else if (letter == '\r' || key?.scan == ESCAPE) {
            break
        } else if (key?.scan == BACKSPACE && place > first) {
            clear()
            place--
            endHere(isCursorHidden)
            play(Sound.Effect(MOVED))
        }
        if (key != null) write()
        if (turns > BLINK) {
            if (!isCursorHidden) clear()
            endHere(hasCursor = isCursorHidden)
            isCursorHidden = !isCursorHidden
            write()
            turns = 0
        } else {
            turns++
        }
        flip()
    }
    play(Sound.Effect(CHOSEN))
    controls.isTyping = false
    return text.decodeToString(first, first + CODE_LENGTH)
}
