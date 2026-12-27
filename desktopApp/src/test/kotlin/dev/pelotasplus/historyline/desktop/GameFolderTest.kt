package dev.pelotasplus.historyline.desktop

import androidx.compose.ui.geometry.Size
import dev.pelotasplus.historyline.audio.SoundOrder
import dev.pelotasplus.historyline.data.ImportException
import dev.pelotasplus.historyline.data.Language
import dev.pelotasplus.historyline.flow.MemoryStorage
import dev.pelotasplus.historyline.ui.Found
import dev.pelotasplus.historyline.ui.GameSource
import dev.pelotasplus.historyline.ui.Speaker
import dev.pelotasplus.historyline.ui.Start
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull

private const val WRONG = "This is not the folder of Historyline 1914-1918: hl.exe is not in it."

class GameFolderTest {
    @get:Rule
    val temporary = TemporaryFolder()

    private val nowhere get() = File(temporary.root, "nowhere")
    private val settings get() = File(temporary.root, "settings/game-folder.txt")

    private val language get() = File(temporary.root, "settings/language.txt")

    private fun shipped() = File(System.getProperty("historyline.game.dir")).also { assumeTrue("no $it", it.isDirectory) }

    private fun source(argument: String? = null, default: File = nowhere, ask: () -> File? = { null }) =
        DesktopSource(argument, default, settings, language, MemoryStorage(), ask) { work, done -> done(work()) }

    private fun GameSource.found(): Found = found(::find)
    private fun found(search: ((Found) -> Unit) -> Unit): Found {
        var answer: Found? = null
        search { answer = it }
        return answer!!
    }

    private fun problem(found: Found) = assertIs<Found.Problem>(found).message

    private fun remember(folder: File) {
        settings.parentFile.mkdirs()
        settings.writeText(folder.path)
    }

    @Test
    fun namesInCapitals() {
        val copy = File(temporary.root, "GAMES/HL")
        for (file in shipped().walk().filter { it.isFile }) {
            file.copyTo(File(copy, file.relativeTo(shipped()).path.uppercase()))
        }
        assertEquals(768, readGame(copy).read("00.pal").size)
        assertEquals(768, readGame(copy.parentFile).read("00.pal").size)
    }

    @Test
    fun wrongFolders() {
        val empty = temporary.newFolder("empty")
        assertEquals(WRONG, assertFailsWith<ImportException> { readGame(empty) }.message)
        val deep = temporary.newFolder("deep")
        File(deep, "a/b").mkdirs()
        File(deep, "a/b/hl.exe").writeText("MZ")
        assertEquals(WRONG, assertFailsWith<ImportException> { readGame(deep) }.message)
    }

    @Test
    fun theArgumentCountsAlone() {
        val empty = temporary.newFolder("empty")
        remember(shipped())
        assertEquals("$WRONG\n$empty", problem(source(empty.path, shipped()).found()))
        assertIs<Found.Game>(source(shipped().path).found())
    }

    @Test
    fun theDefaultFolder() {
        assertIs<Found.Game>(source(default = shipped()).found())
        assertEquals(Found.Nothing, source().found())
    }

    @Test
    fun theRememberedFolder() {
        remember(shipped())
        assertIs<Found.Game>(source().found())
        assertIs<Found.Game>(source(default = temporary.newFolder("empty")).found())
    }

    @Test
    fun theRememberedFolderIsGone() {
        remember(File(temporary.root, "gone"))
        assertEquals("The game's folder is not there any more: ${File(temporary.root, "gone")}", problem(source().found()))
    }

    @Test
    fun aGoodChoiceIsRemembered() {
        assertIs<Found.Game>(found(source(ask = ::shipped)::choose))
        assertEquals(shipped().path, settings.readText())
    }

    @Test
    fun aWrongChoiceIsNotRemembered() {
        val empty = temporary.newFolder("empty")
        assertEquals("$WRONG\n$empty", problem(found(source(ask = { empty })::choose)))
        assertFalse(settings.exists())
    }

    @Test
    fun cancellingGivesNoAnswer() {
        var answer: Found? = null
        source().choose { answer = it }
        assertNull(answer)
    }

    @Test
    fun theGamesFolderStaysAsItIs() {
        fun look() = shipped().walk().map { Triple(it.path, it.length(), it.lastModified()) }.toList()
        val before = look()
        readGame(shipped())
        assertEquals(before, look())
    }

    private fun start(source: GameSource) = Start(source, makeSpeaker = {
        object : Speaker {
            override var isOn = false
            override fun give(orders: List<SoundOrder>) = Unit
            override fun onFrame() = Unit
            override fun close() = Unit
        }
    })

    @Test
    fun theGameStartsAtOnce() {
        assertIs<Start.Page.Playing>(start(source(default = shipped())).apply { begin() }.page)
    }

    private class Waiting(source: GameSource) : GameSource by source {
        var forgotten = 0
        override val waitsForPlayer = true
        override val forget = { forgotten++; Unit }
    }

    @Test
    fun whereThePlayerStartsIt() {
        val start = start(Waiting(source(default = shipped()))).apply { begin() }
        assertIs<Start.Page.Ready>(start.page)
        start.play()
        assertIs<Start.Page.Playing>(start.page)
    }

    @Test
    fun forgetting() {
        val source = Waiting(source(default = shipped()))
        val start = Start(source).apply { begin(); forget() }
        assertEquals(1, source.forgotten)
        assertNull(assertIs<Start.Page.Ask>(start.page).problem)
    }

    @Test
    fun theLanguageIsKept() {
        assertEquals(Language.GERMAN, source().language)
        source().language = Language.ENGLISH
        assertEquals(Language.ENGLISH, source().language)
        assertEquals(Language.ENGLISH, Start(source()).language)
        source().language = Language.GERMAN
        assertEquals(Language.GERMAN, source().language)
        for (text in listOf("", "french", "\u0000")) {
            language.writeText(text)
            assertEquals(Language.GERMAN, source().language)
        }
    }

    @Test
    fun aLanguageThatCannotBeKeptIsNoError() {
        temporary.newFile("settings")
        val start = Start(source())
        start.language = Language.ENGLISH
        assertEquals(Language.ENGLISH, start.language)
        assertEquals(Language.GERMAN, source().language)
    }

    @Test
    fun arguments() {
        assertNull(dataDirArg(arrayOf()))
        assertEquals("a b", dataDirArg(arrayOf("--data-dir", "a b")))
        assertEquals("x", dataDirArg(arrayOf("--data-dir=x")))
        assertFailsWith<IllegalArgumentException> { dataDirArg(arrayOf("--data-dir")) }
    }

    @Test
    fun theWindowHasAnIcon() = assertEquals(Size(512f, 512f), windowIcon().intrinsicSize)
}
