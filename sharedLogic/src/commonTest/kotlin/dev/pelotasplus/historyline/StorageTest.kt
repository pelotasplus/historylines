package dev.pelotasplus.historyline

import dev.pelotasplus.historyline.flow.MemoryStorage
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull

class StorageTest {
    @Test
    fun theCaseOfANameDoesNotMatter() {
        val storage = MemoryStorage()
        assertNull(storage.read("00.HI"))
        val answers = mutableListOf<Boolean>()
        storage.write("00.hi", byteArrayOf(1)) { answers += it }
        storage.write("00.HI", byteArrayOf(2)) { answers += it }
        assertEquals(listOf(true, true), answers)
        assertContentEquals(byteArrayOf(2), storage.read("00.hi"))
        assertContentEquals(byteArrayOf(2), storage.read("00.HI"))
    }
}
