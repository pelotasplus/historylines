package dev.pelotasplus.historyline.desktop

import dev.pelotasplus.historyline.flow.Storage
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption.REPLACE_EXISTING

/** The files are directly in [folder], as the game names them. */
internal class DesktopStorage(private val folder: File) : Storage {
    override fun read(name: String): ByteArray? = try {
        existing(name).firstOrNull()?.readBytes()
    } catch (e: IOException) {
        System.err.println("Cannot read $name: ${e.message}")
        null
    }

    /** First beside the old file, which is never left half written. */
    override fun write(name: String, bytes: ByteArray, onDone: (Boolean) -> Unit) = onDone(
        try {
            Files.createDirectories(folder.toPath())
            val new = File(folder, "${name.uppercase()}.new")
            new.writeBytes(bytes)
            val old = existing(name).firstOrNull() ?: File(folder, name.uppercase())
            Files.move(new.toPath(), old.toPath(), REPLACE_EXISTING)
            true
        } catch (e: IOException) {
            System.err.println("Cannot write $name: ${e.message}")
            false
        },
    )

    private fun existing(name: String): List<File> = folder.listFiles().orEmpty().filter { it.isFile && it.name.equals(name, ignoreCase = true) }
}
