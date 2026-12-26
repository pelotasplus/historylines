package dev.pelotasplus.historyline.web

import dev.pelotasplus.historyline.flow.Storage

/** The database answers late, so everything is read at the start; [put] stores a file for good. */
internal class BrowserStorage(
    private val put: (name: String, bytes: ByteArray, onDone: (Boolean) -> Unit) -> Unit = BrowserFiles::saveWritten,
) : Storage {
    private val files = mutableMapOf<String, ByteArray>()

    val names: List<String> get() = files.keys.sorted()

    fun open(onOpen: () -> Unit) = BrowserFiles.loadWritten {
        files += it
        onOpen()
    }

    override fun read(name: String): ByteArray? = files[name.uppercase()]

    override fun write(name: String, bytes: ByteArray, onDone: (Boolean) -> Unit) = put(name.uppercase(), bytes) { isStored ->
        if (isStored) files[name.uppercase()] = bytes
        onDone(isStored)
    }
}
