@file:OptIn(ExperimentalWasmJsInterop::class)

package dev.pelotasplus.historyline.web

import dev.pelotasplus.historyline.data.GameFiles
import dev.pelotasplus.historyline.data.ImportException
import dev.pelotasplus.historyline.data.Language
import dev.pelotasplus.historyline.data.languageOf
import dev.pelotasplus.historyline.ui.CLICK
import dev.pelotasplus.historyline.ui.Found
import dev.pelotasplus.historyline.ui.GameSource
import dev.pelotasplus.historyline.ui.ORIGINAL
import kotlinx.browser.document
import kotlinx.browser.window
import org.khronos.webgl.ArrayBuffer
import org.w3c.dom.HTMLInputElement
import org.w3c.files.File
import org.w3c.files.FileReader
import org.w3c.files.get
import org.w3c.xhr.ARRAYBUFFER
import org.w3c.xhr.XMLHttpRequest
import org.w3c.xhr.XMLHttpRequestResponseType

/** The folder is read in the browser and sent nowhere. */
internal class BrowserSource(private val kept: (key: String) -> String? = { tryToRead(window, it) }) : GameSource {
    override val storage = BrowserStorage()

    override var language: Language
        get() = languageOf(kept(LANGUAGE))
        set(value) {
            tryToKeep(value.name.lowercase(), window)
        }

    override var isPointing: Boolean
        get() = kept(MOUSE) == CLICK
        set(value) {
            tryToKeep(if (value) CLICK else ORIGINAL, window, MOUSE)
        }

    override fun find(onFound: (Found) -> Unit) = storage.open { findGame(onFound) }

    private fun findGame(onFound: (Found) -> Unit) = BrowserFiles.load { archive ->
        val kept = archive?.let { opened { GameFiles.fromArchive(it) } }
        when {
            kept is Found.Game -> onFound(kept)
            else -> {
                if (archive != null) BrowserFiles.clear()
                findOnServer(onFound)
            }
        }
    }

    override fun choose(onFound: (Found) -> Unit) {
        val input = document.createElement("input") as HTMLInputElement
        input.type = "file"
        input.setAttribute("webkitdirectory", "")
        input.onchange = {
            val chosen = input.files
            val files = (0 until (chosen?.length ?: 0)).mapNotNull { chosen?.get(it) }.associateBy { pathOf(it).substringAfter('/') }
            try {
                // Before anything is read: the folder may be the wrong one, and large.
                readAll(GameFiles.locate(files.keys).mapValues { (_, path) -> files.getValue(path) }, onFound)
            } catch (e: ImportException) {
                onFound(Found.Problem(e.message.orEmpty()))
            }
        }
        input.click()
    }

    private fun readAll(files: Map<String, File>, onFound: (Found) -> Unit) = collect(files.keys, onFound = {
        if (it is Found.Game) BrowserFiles.save(it.files.toArchive()) {}
        onFound(it)
    }) { name, onRead ->
        val reader = FileReader()
        reader.onload = { onRead((reader.result as ArrayBuffer).toByteArray()) }
        reader.onerror = { onRead(null) }
        reader.readAsArrayBuffer(files.getValue(name))
    }

    /** It has the game in game-data/ when the server offers it; any other server answers that it does not. */
    private fun findOnServer(onFound: (Found) -> Unit) = fetch("hl.exe") { program ->
        // Some servers answer a missing file with their start page.
        val isThere = program != null && program.size > 2 && program[0] == 'M'.code.toByte() && program[1] == 'Z'.code.toByte()
        if (isThere) collect(GameFiles.fileNames, onFound, ::fetch) else onFound(Found.Nothing)
    }

    private fun fetch(name: String, onRead: (ByteArray?) -> Unit) {
        val request = XMLHttpRequest()
        request.open("GET", "game-data/$name")
        request.responseType = XMLHttpRequestResponseType.ARRAYBUFFER
        request.onload = { onRead(if (request.status.toInt() == 200) (request.response as ArrayBuffer).toByteArray() else null) }
        request.onerror = { onRead(null) }
        request.send()
    }

    /** Reads all [names] and opens the game with them. */
    private fun collect(names: Set<String>, onFound: (Found) -> Unit, read: (String, (ByteArray?) -> Unit) -> Unit) {
        val contents = mutableMapOf<String, ByteArray>()
        var left = names.size
        var hasFailed = false
        for (name in names) {
            read(name) { content ->
                if (content == null) hasFailed = true else contents[name] = content
                if (--left == 0) {
                    onFound(if (hasFailed) Found.Problem("The files could not be read.") else opened { GameFiles.from(contents) })
                }
            }
        }
    }

    private fun opened(open: () -> GameFiles): Found = try {
        Found.Game(open())
    } catch (e: ImportException) {
        Found.Problem(e.message.orEmpty())
    }

}

/** "chosen folder/sub folder/file". */
private fun pathOf(file: File): String = js("file.webkitRelativePath")

private const val LANGUAGE = "historyline.language"
private const val MOUSE = "historyline.mouse"

/** Browsers can refuse, for example in a private window. */
internal fun tryToRead(window: JsAny, key: String = LANGUAGE): String? = readItem(window, key)

internal fun tryToKeep(value: String, window: JsAny, key: String = LANGUAGE): Boolean = keepItem(window, key, value)

private fun readItem(window: JsAny, key: String): String? = js("{ try { return window.localStorage.getItem(key); } catch (e) { return null; } }")

private fun keepItem(window: JsAny, key: String, value: String): Boolean =
    js("{ try { window.localStorage.setItem(key, value); return true; } catch (e) { return false; } }")
