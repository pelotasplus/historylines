package dev.pelotasplus.historyline.desktop

import dev.pelotasplus.historyline.data.GameFiles
import dev.pelotasplus.historyline.data.ImportException
import dev.pelotasplus.historyline.data.Language
import dev.pelotasplus.historyline.data.languageOf
import dev.pelotasplus.historyline.flow.Storage
import dev.pelotasplus.historyline.ui.CLICK
import dev.pelotasplus.historyline.ui.Found
import dev.pelotasplus.historyline.ui.GameSource
import dev.pelotasplus.historyline.ui.ORIGINAL
import java.io.File
import java.io.IOException
import javax.swing.SwingUtilities
import kotlin.concurrent.thread

private const val PROGRAM = "hl.exe"

/** Only read, never written. Looks into [folder] and the folders directly in it, no deeper. */
internal fun readGame(folder: File): GameFiles {
    val paths = mutableMapOf<String, File>()
    fun add(prefix: String, entries: List<File>) = entries.filter { it.isFile }.forEach { paths[prefix + it.name] = it }

    val top = entries(folder)
    add("", top)
    for (below in top.filter { it.isDirectory }) {
        val inside = below.listFiles().orEmpty().toList()
        add("${below.name}/", inside)
        if (inside.none { it.name.equals(PROGRAM, ignoreCase = true) }) continue
        for (deeper in inside.filter { it.isDirectory }) add("${below.name}/${deeper.name}/", deeper.listFiles().orEmpty().toList())
    }
    return GameFiles.from(GameFiles.locate(paths.keys).mapValues { (_, path) -> paths.getValue(path).readBytes() })
}

private fun entries(folder: File): List<File> = folder.listFiles()?.toList() ?: throw IOException("cannot list $folder")

/** Works on a thread of its own and calls [done] on the Swing thread. */
internal fun inBackground(work: () -> Found, done: (Found) -> Unit) {
    thread(isDaemon = true) {
        val found = work()
        SwingUtilities.invokeLater { done(found) }
    }
}

/**
 * The folder is [argument] if it is given, else [default] if the game is there, else the one that
 * the player chose before, whose path is in the file [settings]. [languageFile] has the language in small letters, [mouseFile] "click" or "original". [ask] gives null when the player cancels.
 */
internal class DesktopSource(
    private val argument: String?,
    private val default: File,
    private val settings: File,
    private val languageFile: File,
    private val mouseFile: File,
    override val storage: Storage,
    private val ask: () -> File?,
    private val run: (work: () -> Found, done: (Found) -> Unit) -> Unit = ::inBackground,
) : GameSource {
    override var language: Language
        get() = languageOf(kept(languageFile))
        set(value) {
            keep(value.name.lowercase(), languageFile, "The language will be German again")
        }

    override var isPointing: Boolean
        get() = kept(mouseFile)?.trim() == CLICK
        set(value) {
            keep(if (value) CLICK else ORIGINAL, mouseFile, "The mouse will be as in 1992 again")
        }

    private fun kept(file: File): String? = try { file.takeIf { it.isFile }?.readText() } catch (_: IOException) { null }

    override fun find(onFound: (Found) -> Unit) = run({
        when {
            argument != null -> open(File(argument).absoluteFile.normalize())
            hasGame(default) -> open(default)
            else -> remembered()?.let { if (it.isDirectory) open(it) else Found.Problem("The game's folder is not there any more: $it") }
                ?: Found.Nothing
        }
    }, onFound)

    override fun choose(onFound: (Found) -> Unit) {
        val folder = ask() ?: return
        run({ open(folder).also { if (it is Found.Game) remember(folder) } }, onFound)
    }

    private fun open(folder: File): Found = try {
        Found.Game(readGame(folder))
    } catch (e: ImportException) {
        Found.Problem("${e.message}\n$folder")
    } catch (_: IOException) {
        Found.Problem("Cannot read $folder.")
    }

    private fun hasGame(folder: File) = folder.listFiles().orEmpty().any { it.name.equals(PROGRAM, ignoreCase = true) }

    private fun remembered(): File? = try {
        settings.takeIf { it.isFile }?.readText()?.trim()?.ifEmpty { null }?.let(::File)
    } catch (_: IOException) {
        null
    }

    private fun remember(folder: File) = keep(folder.path, settings, "The folder will be asked for again")

    private fun keep(text: String, file: File, otherwise: String) {
        try {
            file.absoluteFile.parentFile.mkdirs()
            file.writeText(text)
        } catch (e: IOException) {
            System.err.println("$otherwise: ${e.message}")
        }
    }
}
