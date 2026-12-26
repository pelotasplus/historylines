package dev.pelotasplus.historyline.render

import dev.pelotasplus.historyline.data.GameFiles
import dev.pelotasplus.historyline.data.pictures

/** A font of large letters that are pictures, [gap] pixels apart. */
internal class Letters(files: GameFiles, name: String, private val gap: Int) {
    private val pictures = files.pictures(name)

    fun width(text: ByteArray): Int = text.sumOf { sign -> number(sign)?.let { pictures[it].width + gap } ?: 0 }

    fun write(to: Framebuffer, x: Int, y: Int, text: ByteArray, colour: Int = 0) {
        var at = x
        for (sign in text) {
            val number = number(sign) ?: continue
            to.draw(pictures[number], at, if (number in RAISED) y - 6 else y, colour)
            at += pictures[number].width + gap
        }
    }

    fun writeInTheMiddle(to: Framebuffer, y: Int, text: ByteArray, colour: Int = 0) = write(to, 0xA0 - width(text) / 2, y, text, colour)

    private fun number(sign: Byte): Int? = when (val c = sign.toInt().toChar()) {
        in '0'..'9' -> c - '0'
        in 'A'..'Z' -> c - 'A' + 10
        in 'a'..'z' -> c - 'a' + 10
        else -> SIGNS.indexOf(c).takeIf { it >= 0 }?.plus(36)
    }

    private companion object {
        const val SIGNS = "!?-.$%&#[] "
        val RAISED = 36..43
    }
}
