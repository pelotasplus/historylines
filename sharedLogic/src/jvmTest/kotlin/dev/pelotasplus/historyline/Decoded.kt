package dev.pelotasplus.historyline

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** What the Python tools make of a file; written by ../tools/app_files.py. */
class DecodedRow(val kind: String, val file: String, val count: Int, val sha1: String)

private val rows by lazy {
    DecodedRow::class.java.getResource("/decoded.tsv")!!.readText().trim().lines().map { line ->
        val (kind, file, count, sha1) = line.split('\t')
        DecodedRow(kind, file, count.toInt(), sha1)
    }
}

fun decoded(kind: String): List<DecodedRow> = rows.filter { it.kind == kind }.also { assertTrue(it.isNotEmpty()) }

/** Hashes bytes in the order of the tool. */
class Digest {
    private val digest = MessageDigest.getInstance("SHA-1")

    fun bytes(data: ByteArray) = digest.update(data)
    fun u8(value: Int) = digest.update(value.toByte())
    fun u16(vararg values: Int) = values.forEach { u8(it); u8(it shr 8) }
    fun i32(vararg values: Int) = values.forEach { digest.update(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(it).array()) }
    fun hex(): String = digest.digest().joinToString("") { "%02x".format(it) }
}

/** Compares every file of a kind; [write] hashes it and returns the count. */
fun assertDecoded(kind: String, write: Digest.(String) -> Int) {
    for (row in decoded(kind)) {
        val digest = Digest()
        assertEquals(row.count, digest.write(row.file), row.file)
        assertEquals(row.sha1, digest.hex(), row.file)
    }
}
