@file:OptIn(ExperimentalWasmJsInterop::class)

package dev.pelotasplus.historyline.web

import dev.pelotasplus.historyline.flow.takeIn
import dev.pelotasplus.historyline.ui.Saves
import kotlinx.browser.document
import org.khronos.webgl.ArrayBuffer
import org.khronos.webgl.Int8Array
import org.w3c.dom.HTMLInputElement
import org.w3c.files.Blob
import org.w3c.files.FileReader
import org.w3c.files.get

internal class BrowserSaves(
    private val storage: BrowserStorage,
    private val choose: (onChosen: (List<Pair<String, ByteArray>>) -> Unit) -> Unit = ::chooseFiles,
) : Saves {
    override val names get() = storage.names

    override fun takeIn(onDone: (refused: List<String>) -> Unit) = choose { storage.takeIn(it, onDone) }

    override fun saveToDisk(name: String) {
        storage.read(name)?.let { download(name, it.toInt8Array()) }
    }
}

private fun chooseFiles(onChosen: (List<Pair<String, ByteArray>>) -> Unit) {
    val input = document.createElement("input") as HTMLInputElement
    input.type = "file"
    input.multiple = true
    input.onchange = {
        val files = (0 until (input.files?.length ?: 0)).mapNotNull { input.files?.get(it) }
        val contents = arrayOfNulls<ByteArray>(files.size)
        for ((n, file) in files.withIndex()) read(file) { content ->
            contents[n] = content
            if (null !in contents) onChosen(files.indices.map { files[it].name to contents[it]!! })
        }
    }
    input.click()
}

/** More than any file of the game's needs; the rest of a large one is not read. */
private const val MOST = 0x10000

/** What cannot be read is empty. */
internal fun read(file: Blob, onRead: (ByteArray) -> Unit) {
    val reader = FileReader()
    reader.onload = { onRead((reader.result as ArrayBuffer).toByteArray()) }
    reader.onerror = { onRead(ByteArray(0)) }
    reader.readAsArrayBuffer(file.slice(0, MOST, ""))
}

private fun download(name: String, data: Int8Array): Unit = js(
    """{
        const link = document.createElement("a");
        link.href = URL.createObjectURL(new Blob([data], { type: "application/octet-stream" }));
        link.download = name;
        link.click();
        setTimeout(() => URL.revokeObjectURL(link.href), 60000);
    }""",
)
