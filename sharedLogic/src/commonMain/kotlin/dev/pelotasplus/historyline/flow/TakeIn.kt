package dev.pelotasplus.historyline.flow

import dev.pelotasplus.historyline.data.LIST_SIZE
import dev.pelotasplus.historyline.data.SavedGame

private const val SAVES = 10
private const val LEVELS = 72

private val saveNames = List(SAVES, ::saveName).toSet()
private val listNames = List(LEVELS, ::listName).toSet()

/** Stores those of [files] that the DOS game could have written; [onDone] gets the names of the others. */
fun Storage.takeIn(files: List<Pair<String, ByteArray>>, onDone: (refused: List<String>) -> Unit) {
    val isStored = BooleanArray(files.size)
    var left = files.size
    fun done() = onDone(files.indices.filterNot { isStored[it] }.map { files[it].first })
    if (files.isEmpty()) return done()
    for ((n, file) in files.withIndex()) {
        val (name, bytes) = file
        val answer = { isGood: Boolean ->
            isStored[n] = isGood
            if (--left == 0) done()
        }
        if (isWrittenByTheGame(name.uppercase(), bytes)) write(name, bytes, answer) else answer(false)
    }
}

private fun isWrittenByTheGame(name: String, bytes: ByteArray) = when (name) {
    in saveNames -> SavedGame.from(bytes) != null
    in listNames -> bytes.size == LIST_SIZE
    else -> false
}
