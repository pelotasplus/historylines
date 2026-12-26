@file:OptIn(ExperimentalWasmJsInterop::class)

package dev.pelotasplus.historyline.web

import kotlin.js.Promise
import kotlin.test.Test

class BrowserFilesTest {
    /** Saves [data], does [then], and passes if [isExpected] says so about what is loaded after it. */
    private fun afterSaving(data: ByteArray, then: () -> Unit, isExpected: (ByteArray?) -> Boolean): Promise<JsAny?> = promise { resolve, reject ->
        BrowserFiles.save(data) { isSaved ->
            then()
            BrowserFiles.load { found ->
                if (isSaved && isExpected(found)) resolve() else reject("saved: $isSaved, found: ${found?.toList()}")
            }
        }
    }

    @Test
    fun whatIsSavedComesBack(): Promise<JsAny?> =
        afterSaving(byteArrayOf(1, -2, 3), then = {}) { it.contentEquals(byteArrayOf(1, -2, 3)) }

    @Test
    fun clearing(): Promise<JsAny?> = afterSaving(byteArrayOf(1), then = BrowserFiles::clear) { it == null }
}

internal fun promise(body: (resolve: () -> Unit, reject: (String) -> Unit) -> Unit): Promise<JsAny?> =
    js("new Promise((resolve, reject) => body(() => resolve(null), (message) => reject(new Error(message))))")
