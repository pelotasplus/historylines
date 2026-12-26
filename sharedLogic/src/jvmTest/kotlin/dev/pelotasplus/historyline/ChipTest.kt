package dev.pelotasplus.historyline

import dev.pelotasplus.historyline.audio.Opl2
import java.util.zip.CRC32
import kotlin.test.Test
import kotlin.test.assertEquals

class ChipTest {
    /** All tunes and effects of the game, and random instruments and notes, see ../tools/chip.py. */
    @Test
    fun equalsNukedOpl3SampleForSample() {
        val names = Original.captured("sound/chip").filter { it.endsWith(".regs") }.sorted()
        assertEquals(47, names.size)
        names.parallelStream().forEach { name ->
            assertEquals(lines(name.replace(".regs", ".crc")), play(lines(name)), name)
        }
    }

    private fun lines(name: String) = Original.capture("sound/chip/$name").decodeToString().trim().lines()

    /** A CRC of each second. */
    private fun play(lines: List<String>): List<String> {
        val chip = Opl2()
        val result = mutableListOf<String>()
        val crc = CRC32()
        var at = 0
        fun close() {
            result += "%08x".format(crc.value)
            crc.reset()
        }
        for (line in lines) {
            val words = line.split(' ')
            while (at < words[0].toInt()) {
                val sample = chip.next()
                crc.update(sample)
                crc.update(sample shr 8)
                if (++at % Opl2.RATE == 0) close()
            }
            if (words.size == 3) chip.write(words[1].toInt(16), words[2].toInt(16))
        }
        if (at % Opl2.RATE != 0) close()
        return result
    }
}
