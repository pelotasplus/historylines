package dev.pelotasplus.historyline

import java.security.MessageDigest

/** A row of plays.tsv, written by ../tools/plays.py. */
class PlayRow(val level: Int, val phase: Int, val moment: String, val commands: Int, val sha1: String)

val plays: Map<Int, List<PlayRow>> by lazy {
    PlayRow::class.java.getResource("/plays.tsv")!!.readText().trim().lines().map { line ->
        val (level, phase, moment, commands, sha1) = line.split('\t')
        PlayRow(level.toInt(), phase.toInt(), moment, commands.toInt(), sha1)
    }.groupBy { it.level }
}

fun sha1Of(parts: Sequence<Pair<String, ByteArray>>): String {
    val digest = MessageDigest.getInstance("SHA-1")
    parts.forEach { digest.update(it.second) }
    return digest.digest().joinToString("") { "%02x".format(it) }
}
