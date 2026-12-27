@file:OptIn(ExperimentalWasmJsInterop::class)

package dev.pelotasplus.historyline.web

import dev.pelotasplus.historyline.data.Language
import org.w3c.files.Blob
import kotlin.js.Promise
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull

class BrowserStorageTest {
    private fun test(body: (done: () -> Unit) -> Unit): Promise<JsAny?> = promise { resolve, reject ->
        try {
            body { resolve() }
        } catch (e: Throwable) {
            reject(e.toString())
        }
    }

    private fun reopened(then: (BrowserStorage) -> Unit) = BrowserStorage().apply { open { then(this) } }

    @Test
    fun whatWasWrittenIsThereAfterOpeningAgain(): Promise<JsAny?> = test { done ->
        reopened { first ->
            first.write("05.dat", byteArrayOf(1, -2)) { isWritten ->
                assertEquals(true, isWritten)
                reopened {
                    assertContentEquals(byteArrayOf(1, -2), it.read("05.DAT"))
                    assertContentEquals(byteArrayOf(1, -2), it.read("05.dat"))
                    done()
                }
            }
        }
    }

    @Test
    fun forgettingTheGameKeepsTheSaves(): Promise<JsAny?> = test { done ->
        reopened { first ->
            first.write("06.DAT", byteArrayOf(7)) {
                BrowserFiles.clear()
                reopened {
                    assertContentEquals(byteArrayOf(7), it.read("06.DAT"))
                    done()
                }
            }
        }
    }

    @Test
    fun aRefusedWriteKeepsTheOldFile() {
        var takes = true
        val storage = BrowserStorage { _, _, onDone -> onDone(takes) }
        val answers = mutableListOf<Boolean>()
        storage.write("05.DAT", byteArrayOf(1)) { answers += it }
        takes = false
        storage.write("05.DAT", byteArrayOf(2)) { answers += it }
        storage.write("06.DAT", byteArrayOf(2)) { answers += it }
        assertEquals(listOf(true, false, false), answers)
        assertContentEquals(byteArrayOf(1), storage.read("05.DAT"))
        assertNull(storage.read("06.DAT"))
    }

    @Test
    fun theLanguageIsKept() {
        BrowserSource().language = Language.ENGLISH
        assertEquals(Language.ENGLISH, BrowserSource().language)
        BrowserSource().language = Language.GERMAN
        assertEquals(Language.GERMAN, BrowserSource().language)
    }

    @Test
    fun anUnknownLanguageIsGerman() {
        for (kept in listOf(null, "", "french")) assertEquals(Language.GERMAN, BrowserSource(kept = { kept }).language)
    }

    /** As in a browser that keeps nothing. */
    @Test
    fun aRefusedLanguageIsNoError() {
        assertEquals(false, tryToKeep("english", refusing()))
        assertNull(tryToRead(refusing()))
    }

    @Test
    fun theNamesAreInOrder() {
        val storage = BrowserStorage { _, _, onDone -> onDone(true) }
        for (name in listOf("05.DAT", "00.hi", "01.DAT")) storage.write(name, byteArrayOf(1)) {}
        assertEquals(listOf("00.HI", "01.DAT", "05.DAT"), storage.names)
    }

    @Test
    fun chosenFilesAreTakenInAndTheOthersNamed() {
        val storage = BrowserStorage { _, _, onDone -> onDone(true) }
        val saves = BrowserSaves(storage) { onChosen -> onChosen(listOf("00.hi" to ByteArray(40), "10.DAT" to ByteArray(9))) }
        var refused: List<String>? = null
        saves.takeIn { refused = it }
        assertEquals(listOf("10.DAT"), refused)
        assertEquals(listOf("00.HI"), saves.names)
    }

    @Test
    fun onlyTheBeginningOfAChosenFileIsRead(): Promise<JsAny?> = test { done ->
        read(blob(200_000)) {
            assertEquals(0x10000, it.size)
            read(blob(40)) { small ->
                assertEquals(40, small.size)
                done()
            }
        }
    }
}

private fun blob(size: Int): Blob = js("new Blob([new Uint8Array(size)])")

private fun refusing(): JsAny = js("({ get localStorage() { throw new Error('refused'); } })")
