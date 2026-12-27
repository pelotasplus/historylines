package dev.pelotasplus.historyline.data

import dev.pelotasplus.historyline.english.ENGLISH

/** The player's own copy of the game, complete and unchanged. */
class GameFiles private constructor(private val files: Map<String, ByteArray>, private val speech: Speech = Speech()) {
    /** Of the moment; none in German. */
    internal val translation: Translation?
        get() = when (speech.language) {
            Language.GERMAN -> null
            Language.ENGLISH -> ENGLISH
        }

    /** The same files, whose texts are told as [speech] says. [read] gives the German ones in any case. */
    fun speaking(speech: Speech) = GameFiles(files, speech)

    /** Unpacked if it is packed; [name] in small letters with '/', such as "lib/unit.lib". */
    fun read(name: String): ByteArray {
        val data = requireNotNull(files[name]) { "$name is not a file of the game" }
        return if (Tpwm.isPacked(data)) Tpwm.unpack(data).data else data
    }

    /** A text that scrolls, in the language of the moment. */
    internal fun text(name: String): ByteArray = translation?.columns?.get(name)?.let { withRuns(read(name), it) } ?: read(name)

    /** All files in one piece, for platforms that keep them. */
    fun toArchive(): ByteArray {
        val names = files.keys.sorted()
        val out = ByteArray(names.sumOf { 1 + it.length + 4 + files.getValue(it).size })
        var p = 0
        for (name in names) {
            val data = files.getValue(name)
            out[p++] = name.length.toByte()
            for (c in name) out[p++] = c.code.toByte()
            for (shift in 0..24 step 8) out[p++] = (data.size shr shift).toByte()
            data.copyInto(out, p)
            p += data.size
        }
        return out
    }

    companion object {
        private const val PROGRAM = "hl.exe"
        private const val NAMED = 3

        val fileNames: Set<String> get() = ShippedFiles.sha1.keys

        /**
         * The game's files among [paths], which are relative to the chosen folder: known name to path.
         * The game is in that folder or one below it; names may be in capitals.
         */
        fun locate(paths: Collection<String>): Map<String, String> {
            val known = paths.associateBy { it.lowercase() }
            val folder = known.keys.filter { it == PROGRAM || it.endsWith("/$PROGRAM") && it.count { c -> c == '/' } == 1 }
                .map { it.removeSuffix(PROGRAM) }.minOrNull()
                ?: throw ImportException("This is not the folder of Historyline 1914-1918: $PROGRAM is not in it.")
            return ShippedFiles.sha1.keys.mapNotNull { name -> known[folder + name]?.let { name to it } }.toMap()
        }

        fun from(files: Map<String, ByteArray>): GameFiles {
            val expected = ShippedFiles.sha1
            refuse("Files are missing", expected.keys.filter { it !in files })
            refuse("Not the files of the German DOS release", expected.keys.filter { sha1(files.getValue(it)) != expected[it] })
            return GameFiles(files.filterKeys { it in expected })
        }

        fun fromArchive(archive: ByteArray): GameFiles {
            val from = Bytes(archive)
            val files = mutableMapOf<String, ByteArray>()
            var p = 0
            while (p < archive.size) {
                val length = from.u8(p)
                val name = from.ascii(p + 1, length)
                p += 1 + length
                files[name] = from.copy(p + 4, from.i32(p))
                p += 4 + files.getValue(name).size
            }
            return from(files)
        }

        private fun refuse(why: String, names: List<String>) {
            if (names.isEmpty()) return
            val more = if (names.size > NAMED) " and ${names.size - NAMED} more" else ""
            throw ImportException("$why: ${names.sorted().take(NAMED).joinToString(", ")}$more.")
        }
    }
}
