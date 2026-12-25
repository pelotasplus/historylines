package dev.pelotasplus.historyline

import dev.pelotasplus.historyline.data.ShippedFiles
import dev.pelotasplus.historyline.data.sha1
import kotlin.test.Test
import kotlin.test.assertEquals

class UnpackTest {
    @Test
    fun allFiles() {
        for (row in decoded("file")) {
            val data = Original.loaded(row.file)
            assertEquals(row.count, data.size, row.file)
            assertEquals(row.sha1, sha1(data), row.file)
        }
    }

    @Test
    fun shippedNames() {
        assertEquals(513, ShippedFiles.sha1.size)
        for ((name, hash) in ShippedFiles.sha1) assertEquals(hash, sha1(Original.file(name)), name)
    }
}
