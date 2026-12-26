@file:OptIn(ExperimentalWasmJsInterop::class)

package dev.pelotasplus.historyline.web

import org.khronos.webgl.ArrayBuffer
import org.khronos.webgl.Int8Array
import org.khronos.webgl.get
import org.khronos.webgl.set

/**
 * The browser's database, with the player's files as one archive and those that the game has written.
 * It can refuse, for example in a private window.
 */
internal object BrowserFiles {
    /** Null if nothing is there. */
    fun load(onDone: (ByteArray?) -> Unit) = inStore("readonly", { it.get("game") }) { onDone(it?.unsafeCast<Int8Array>()?.toByteArray()) }

    fun save(archive: ByteArray, onDone: (Boolean) -> Unit) {
        val data = archive.toInt8Array()
        inStore("readwrite", { it.put(data, "game") }) { onDone(it != null) }
    }

    fun clear() = inStore("readwrite", { it.delete("game") }) {}

    fun saveWritten(name: String, bytes: ByteArray, onDone: (Boolean) -> Unit) {
        val data = bytes.toInt8Array()
        inStore("readwrite", { it.put(data, WRITTEN + name) }) { onDone(it != null) }
    }

    /** By name; none if the database cannot be read. */
    fun loadWritten(onDone: (Map<String, ByteArray>) -> Unit) = inStore("readonly", { it.getAllKeys(written()) }) { keys ->
        inStore("readonly", { it.getAll(written()) }) { files ->
            val names = keys?.unsafeCast<JsArray<JsString>>()?.toList().orEmpty().map { it.toString().removePrefix(WRITTEN) }
            onDone(names.zip(files?.unsafeCast<JsArray<Int8Array>>()?.toList().orEmpty()) { name, file -> name to file.toByteArray() }.toMap())
        }
    }

    private const val WRITTEN = "saved/"
}

private fun written(): JsAny = js("IDBKeyRange.bound('saved/', 'saved/\\uffff')")

private external interface Store : JsAny {
    fun get(key: String): JsAny
    fun put(value: JsAny, key: String): JsAny
    fun delete(key: String): JsAny
    fun getAll(range: JsAny): JsAny
    fun getAllKeys(range: JsAny): JsAny
}

/** Does one [request]; [onDone] gets its result once it is stored for good, or null if anything failed. */
private fun inStore(mode: String, request: (Store) -> JsAny, onDone: (JsAny?) -> Unit): Unit = js(
    """{
        let isDone = false;
        const finish = (result) => { if (!isDone) { isDone = true; onDone(result === undefined ? null : result); } };
        try {
            const opening = indexedDB.open("historyline", 1);
            opening.onupgradeneeded = () => opening.result.createObjectStore("files");
            opening.onerror = opening.onblocked = () => finish(null);
            opening.onsuccess = () => {
                const db = opening.result;
                try {
                    const transaction = db.transaction("files", mode);
                    const asked = request(transaction.objectStore("files"));
                    transaction.oncomplete = () => { db.close(); finish(asked.result); };
                    transaction.onerror = transaction.onabort = () => { db.close(); finish(null); };
                } catch (e) { db.close(); finish(null); }
            };
        } catch (e) { finish(null); }
    }""",
)

internal fun ArrayBuffer.toByteArray(): ByteArray = Int8Array(this).toByteArray()

private fun Int8Array.toByteArray(): ByteArray = ByteArray(length) { this[it] }

internal fun ByteArray.toInt8Array(): Int8Array = Int8Array(size).also { to -> forEachIndexed { i, b -> to[i] = b } }
