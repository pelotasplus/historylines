package dev.pelotasplus.historyline

import dev.pelotasplus.historyline.data.SavedGame
import dev.pelotasplus.historyline.flow.MemoryStorage
import dev.pelotasplus.historyline.flow.Storage
import dev.pelotasplus.historyline.flow.takeIn
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull

class TakeInTest {
    private val save = SavedGame.empty().bytes
    private val list = ByteArray(40)
    private val storage = MemoryStorage()

    private fun takeIn(vararg files: Pair<String, ByteArray>, storage: Storage = this.storage): List<String> {
        lateinit var refused: List<String>
        storage.takeIn(files.toList()) { refused = it }
        return refused
    }

    @Test
    fun savesAndListsAreTaken() {
        assertEquals(emptyList(), takeIn("05.DAT" to save, "00.hi" to list, "71.HI" to list))
        assertContentEquals(save, storage.read("05.DAT"))
        assertContentEquals(list, storage.read("00.HI"))
        assertContentEquals(list, storage.read("71.HI"))
    }

    @Test
    fun othersAreRefusedByName() {
        val others = listOf(
            "10.DAT" to save, "72.HI" to list, "5.DAT" to save, "05.DAT.txt" to save, "HL.EXE" to list, "-1.HI" to list, "+1.DAT" to save,
            "04.DAT" to save.copyOf(save.size - 1), "03.DAT" to save.copyOf().also { it[1] = 6 }, "02.HI" to list + 0,
        )
        assertEquals(others.map { it.first }, takeIn(*others.toTypedArray()))
        for ((name, _) in others) assertNull(storage.read(name), name)
    }

    @Test
    fun aRefusedFileChangesNothingAndTheOthersAreTaken() {
        takeIn("05.DAT" to save)
        val other = save.copyOf().also { it[100] = 1 }
        assertEquals(listOf("05.DAT"), takeIn("05.DAT" to save.copyOf(9), "06.DAT" to other))
        assertContentEquals(save, storage.read("05.DAT"))
        assertContentEquals(other, storage.read("06.DAT"))
    }

    @Test
    fun whatCannotBeStoredIsRefused() {
        val full = object : Storage by storage {
            override fun write(name: String, bytes: ByteArray, onDone: (Boolean) -> Unit) = onDone(name != "05.DAT")
        }
        assertEquals(listOf("05.DAT"), takeIn("05.DAT" to save, "00.HI" to list, storage = full))
    }

    @Test
    fun nothingChosen() = assertEquals(emptyList(), takeIn())
}
