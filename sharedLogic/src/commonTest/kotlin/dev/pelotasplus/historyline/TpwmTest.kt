package dev.pelotasplus.historyline

import dev.pelotasplus.historyline.data.ImportException
import dev.pelotasplus.historyline.data.Tpwm
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class TpwmTest {
    private fun packed(size: Int, vararg rest: Int) =
        "TPWM".encodeToByteArray() + byteArrayOf(size.toByte(), 0, 0, 0) + rest.map { it.toByte() }

    @Test
    fun bytesAndCopies() {
        val r = Tpwm.unpack(packed(5, 0x20, 1, 2, 0x00, 0x02))
        assertContentEquals(byteArrayOf(1, 2, 1, 2, 1), r.data)
        assertEquals(13, r.end)
    }

    @Test
    fun aCopyMayRunPastTheEnd() {
        assertContentEquals(byteArrayOf(7, 7), Tpwm.unpack(packed(2, 0x40, 7, 0x0F, 0x01)).data)
    }

    @Test
    fun aCopyFromBeforeTheStartIsRefused() {
        assertFailsWith<ImportException> { Tpwm.unpack(packed(3, 0x80, 0x00, 0x01)) }
    }

    @Test
    fun cutShort() {
        assertFailsWith<ImportException> { Tpwm.unpack(packed(9, 0x00, 1, 2)) }
    }

    @Test
    fun aHugeSizeIsRefused() {
        assertFailsWith<ImportException> { Tpwm.unpack("TPWM".encodeToByteArray() + byteArrayOf(-1, -1, -1, 127)) }
    }
}
