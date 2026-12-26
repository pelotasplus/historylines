package dev.pelotasplus.historyline.desktop

import androidx.compose.runtime.remember
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import dev.pelotasplus.historyline.ui.App
import dev.pelotasplus.historyline.ui.Start
import java.io.File
import javax.swing.JFileChooser

private const val TITLE = "Historyline 1914-1918"

fun main(args: Array<String>) {
    // In the menu of macOS, else "MainKt" when Gradle starts it. Before anything of AWT.
    System.setProperty("apple.awt.application.name", TITLE)
    val own = File(System.getProperty("user.home"), ".historyline")
    val source = DesktopSource(dataDirArg(args), File("game-data").absoluteFile, File(own, "game-folder.txt"), DesktopStorage(own), ::askForFolder)
    application {
        val start = remember { Start(source, ::exitApplication) }
        fun close() {
            start.close()
            exitApplication()
        }
        Window(::close, rememberWindowState(size = DpSize(960.dp, 748.dp)), title = TITLE) { App(start) }
    }
}

/** `--data-dir PATH` or `--data-dir=PATH`. */
internal fun dataDirArg(args: Array<String>): String? {
    val i = args.indexOf("--data-dir")
    val path = if (i >= 0) args.getOrNull(i + 1).orEmpty() else args.firstOrNull { it.startsWith("--data-dir=") }?.substringAfter('=') ?: return null
    require(path.isNotBlank()) { "--data-dir needs a path" }
    return path
}

private fun askForFolder(): File? {
    val chooser = JFileChooser()
    chooser.fileSelectionMode = JFileChooser.DIRECTORIES_ONLY
    chooser.dialogTitle = "The folder of Historyline 1914-1918"
    return if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) chooser.selectedFile else null
}
