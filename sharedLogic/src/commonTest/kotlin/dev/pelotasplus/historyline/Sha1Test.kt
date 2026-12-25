package dev.pelotasplus.historyline

import dev.pelotasplus.historyline.data.sha1
import kotlin.test.Test
import kotlin.test.assertEquals

class Sha1Test {
    @Test
    fun abc() {
        assertEquals("a9993e364706816aba3e25717850c26c9cd0d89d", sha1("abc".encodeToByteArray()))
    }
}
