@file:OptIn(ExperimentalWasmJsInterop::class)

package dev.pelotasplus.historyline.web

import org.khronos.webgl.ArrayBuffer
import org.khronos.webgl.Int8Array
import org.khronos.webgl.get
import org.khronos.webgl.set

/** The player's files as one archive in the browser's database. It can refuse, for example in a private window. */
internal object BrowserFiles {
    /** Null if nothing is there. */
    fun load(onDone: (ByteArray?) -> Unit) = inStore("readonly", { it.get("game") }) { onDone(it?.unsafeCast<Int8Array>()?.toByteArray()) }

    fun save(archive: ByteArray, onDone: (Boolean) -> Unit) {
        val data = archive.toInt8Array()
        inStore("readwrite", { it.put(data, "game") }) { onDone(it != null) }
    }

    fun clear() = inStore("readwrite", { it.delete("game") }) {}
}

private external interface Store : JsAny {
    fun get(key: String): JsAny
    fun put(value: JsAny, key: String): JsAny
    fun delete(key: String): JsAny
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

private fun ByteArray.toInt8Array(): Int8Array = Int8Array(size).also { to -> forEachIndexed { i, b -> to[i] = b } }
