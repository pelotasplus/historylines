package dev.pelotasplus.historyline

import dev.pelotasplus.historyline.data.GameFiles
import dev.pelotasplus.historyline.data.ShippedFiles
import dev.pelotasplus.historyline.data.Tpwm
import org.junit.Assume.assumeTrue
import java.io.File

/** The original game and what was recorded of it; tests are skipped where they are missing. */
object Original {
    private val game = File(System.getProperty("historyline.game.dir").orEmpty())
    private val captures = File(System.getProperty("historyline.captures.dir").orEmpty())

    val files: GameFiles by lazy { GameFiles.from(ShippedFiles.sha1.keys.associateWith(::file)) }

    fun file(name: String): ByteArray = read(game, name)
    fun capture(name: String): ByteArray = read(captures, name)
    fun captured(folder: String): List<String> = File(captures, folder).list().orEmpty().toList()
    fun loaded(name: String): ByteArray = file(name).let { if (Tpwm.isPacked(it)) Tpwm.unpack(it).data else it }

    private fun read(folder: File, name: String): ByteArray {
        assumeTrue("no $folder", folder.isDirectory)
        return File(folder, name).readBytes()
    }
}
