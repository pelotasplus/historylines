package dev.pelotasplus.historyline.desktop

import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.io.File
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

class DesktopStorageTest {
    @get:Rule
    val temporary = TemporaryFolder()

    private val folder get() = File(temporary.root, "historyline")
    private val names get() = folder.list().orEmpty().toList()

    private fun write(name: String, vararg bytes: Byte): Boolean {
        val answers = mutableListOf<Boolean>()
        DesktopStorage(folder).write(name, bytes) { answers += it }
        return answers.single()
    }

    private fun read(name: String) = DesktopStorage(folder).read(name)

    @Test
    fun theFolderIsMadeAtTheFirstWrite() {
        assertNull(read("00.HI"))
        assertFalse(folder.exists())
        assertEquals(true, write("00.HI", 1, 2))
        assertContentEquals(byteArrayOf(1, 2), read("00.HI"))
        assertEquals(listOf("00.HI"), names)
    }

    @Test
    fun aFileIsReadBackInEitherCase() {
        folder.mkdirs()
        File(folder, "05.dat").writeBytes(byteArrayOf(3))
        assertContentEquals(byteArrayOf(3), read("05.DAT"))
    }

    @Test
    fun aFileInLowerCaseIsReplacedUnderItsOwnName() {
        folder.mkdirs()
        File(folder, "05.dat").writeBytes(byteArrayOf(3))
        assertEquals(true, write("05.DAT", 4))
        assertEquals(listOf("05.dat"), names)
        assertContentEquals(byteArrayOf(4), read("05.dat"))
    }

    @Test
    fun aFolderThatCannotBeWrittenGivesFalseAndKeepsTheOldFile() {
        write("05.DAT", 1)
        folder.setWritable(false)
        try {
            assertEquals(false, write("05.DAT", 2))
        } finally {
            folder.setWritable(true)
        }
        assertContentEquals(byteArrayOf(1), read("05.DAT"))
        assertEquals(listOf("05.DAT"), names)
    }

    @Test
    fun aFileInPlaceOfTheFolderGivesFalse() {
        folder.writeText("x")
        assertEquals(false, write("05.DAT", 2))
        assertNull(read("05.DAT"))
    }

    @Test
    fun anUnfinishedFileIsNotRead() {
        folder.mkdirs()
        File(folder, "05.DAT.new").writeBytes(byteArrayOf(9))
        assertNull(read("05.DAT"))
        write("05.DAT", 1)
        assertEquals(listOf("05.DAT"), names)
    }
}
