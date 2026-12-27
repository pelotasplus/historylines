package dev.pelotasplus.historyline

import dev.pelotasplus.historyline.data.ColumnLayout
import dev.pelotasplus.historyline.data.GameFiles
import dev.pelotasplus.historyline.data.Newspaper
import dev.pelotasplus.historyline.data.Run
import dev.pelotasplus.historyline.data.SAME
import dev.pelotasplus.historyline.data.dosLetters
import dev.pelotasplus.historyline.data.pictures
import dev.pelotasplus.historyline.data.runs
import dev.pelotasplus.historyline.data.timesFonts
import dev.pelotasplus.historyline.english.ENGLISH
import dev.pelotasplus.historyline.flow.Machine
import dev.pelotasplus.historyline.flow.Scene
import dev.pelotasplus.historyline.flow.Sound
import dev.pelotasplus.historyline.flow.extro
import dev.pelotasplus.historyline.flow.intro
import dev.pelotasplus.historyline.render.Letters
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class EnglishColumnsTest {
    private class Both(val where: String, val german: Run, val english: String)

    private val fonts by lazy { timesFonts(Original.files) }
    private val pairs by lazy {
        ENGLISH.columns.flatMap { (name, words) ->
            runs(Original.files.read(name)).zip(words).mapIndexed { n, (run, word) -> Both("$name, run $n", run, word) }
        }.filter { it.english != SAME }
    }

    private fun assertAll(what: String, isRight: (Both) -> Boolean) =
        assertNone(what, pairs.filterNot(isRight).map { "${it.where}\n  ${it.german.text}\n  ${it.english}" })

    @Test
    fun everyTextIsThere() {
        val months = (8..12).map { "%02d14".format(it) } + (15..17).flatMap { year -> (1..12).map { "%02d$year".format(it) } } + (1..7).map { "%02d18".format(it) }
        assertEquals(48, months.size)
        assertEquals((months.map { "txt/$it.txt" } + SHOW_TEXTS).toSet(), ENGLISH.columns.keys)
        for ((name, words) in ENGLISH.columns) assertEquals(runs(Original.files.read(name)).size, words.size, name)
        assertTrue(pairs.size > 800)
    }

    @Test
    fun everySignIsInItsFont() = assertAll("signs") { pair ->
        dosLetters(pair.english).all { it == ' '.code.toByte() || it == '|'.code.toByte() || it.toInt() and 0xFF in fonts[pair.german.font].letters }
    }

    @Test
    fun noDigitStandsDirectlyBehindANumber() = assertAll("digits") { !it.german.isBehindNumber || !it.english[0].isDigit() }

    /** The months of these are names in German, too. */
    private val withNamesOfMonths = setOf("txt/0814.txt, run 2", "txt/1114.txt, run 6", "txt/1214.txt, run 2")

    @Test
    fun numbersAreTheSame() = assertAll("numbers") { it.where in withNamesOfMonths || numbers(it.german.text) == numbersInEnglish(it.english) }

    private fun plain(numbers: List<String>, rest: String) =
        (numbers + Regex("\\d+").findAll(rest.replace(Regex("(\\d)[.,:](?=\\d)"), "$1")).map { it.value.replace(Regex("^(1[357])00$"), "$1") }).sorted()

    private fun numbers(german: String): List<String> {
        val dates = mutableListOf<String>()
        val rest = Regex("(?<!\\d)(\\d{1,2})\\.(\\d{1,2})\\.(\\d{4}|\\d\\d)?(?!\\d)").replace(german.replace("|", "")) {
            val (day, month, year) = it.destructured
            dates += listOf(day, MONTHS[month.toInt() - 1])
            if (year.isNotEmpty()) dates += if (year.length == 4) year else "19$year"
            " "
        }
        return plain(dates, rest)
    }

    private fun numbersInEnglish(text: String): List<String> {
        val dates = mutableListOf<String>()
        val rest = Regex("(?<!\\d)(\\d{1,2}) (${MONTHS.joinToString("|")})\\b").replace(text.replace("|", "")) {
            dates += it.destructured.toList()
            " "
        }
        return plain(dates, rest)
    }

    @Test
    fun nothingIsLeftOut() = assertAll("lengths") {
        val (theirs, ours) = it.german.text.replace("|", "").length to it.english.replace("|", "").length
        theirs <= 60 || ours in theirs * 6 / 10..theirs * 14 / 10
    }

    @Test
    fun noGermanIsLeft() {
        assertAll("umlauts") { pair -> pair.english.split(' ', '.', ',', '\'').none { word -> word.any { it in "ÄÖÜäöüß" } && word !in pair.german.text } }
        assertAll("words") { pair -> pair.english.split(Regex("[^A-Za-z]+")).none { it.lowercase() in GERMAN_WORDS } }
        assertAll("the same") { it.german.text != it.english || it.english.length < 25 }
    }

    @Test
    fun theQuestionHasRoom() {
        val letters = Letters(Original.files, "intro/chr14.lib", 1)
        assertEquals(7, ENGLISH.question.size)
        assertNone("lines", ENGLISH.question.filter { letters.width(it.encodeToByteArray()) > 300 || it.any { sign -> sign !in 'A'..'Z' && sign !in '0'..'9' && sign !in " !?-." } })
    }

    private class Shown(val collisions: List<String>, val rest: ColumnLayout.Rest)

    /** A line may begin on the last row of a picture, as one of the original does. */
    private fun laidOut(files: GameFiles, name: String, before: ColumnLayout.Rest): Shown {
        val items = if ("txt/$name.dat" in GameFiles.fileNames) files.pictures("txt/$name.dat") else emptyList()
        val layout = ColumnLayout(files.text("txt/$name.txt"), fonts, items, 0x120, before, 9999)
        val rows = layout.run()
        val boxes = layout.pictures.mapIndexed { n, it -> Triple(n, it.x until it.x + it.picture.width, it.y until it.y + it.picture.height) }
        fun meet(a: IntRange, b: IntRange) = maxOf(a.first, b.first) <= minOf(a.last, b.last)
        val collisions = buildList {
            for (a in boxes) for (b in boxes) if (a.first < b.first && meet(a.second, b.second) && meet(a.third, b.third)) add("$name: pictures ${a.first} in ${a.third} and ${b.first} in ${b.third}")
            for (box in boxes) for (line in layout.lines) for ((x, sign) in line.letters) {
                val letter = line.font.letters[sign] ?: continue
                if (sign != ' '.code && letter.width > 0 && meet(box.second, x until x + letter.width) && meet(box.third.first until box.third.last, line.y until line.y + letter.rows)) add("$name: picture ${box.first} in ${box.third}, ${box.second} and a line at ${line.y}: " + line.letters.map { it.second.toChar() }.joinToString(""))
            }
            for (box in boxes) if (box.third.last >= rows) add("$name: picture ${box.first} is cut")
        }
        return Shown(collisions.distinct(), layout.rests.last())
    }

    @Test
    fun picturesAndLettersKeepApart() {
        fun all(files: GameFiles): List<String> {
            var rest = ColumnLayout.Rest()
            return ENGLISH.columns.keys.filter { it.startsWith("txt/") }.map { it.removePrefix("txt/").removeSuffix(".txt") }
                .flatMap { name -> laidOut(files, name, rest).also { rest = it.rest }.collisions }
        }
        assertNone("German", all(Original.files))
        assertNone("English", all(english))
    }

    @Test
    fun theShowsEndAsTheGermanOnes() {
        for (show in listOf<suspend Scene.(GameFiles) -> Unit>({ intro(it) }, { extro(it) })) {
            fun heard(files: GameFiles): List<String> {
                val machine = Machine(files) { show(files) }
                val sounds = machine.goOn(60_000)
                assertTrue(machine.isOver)
                return sounds.filter { it is Sound.Music || it is Sound.LoopMusic || it is Sound.Stop }.map { it::class.simpleName.orEmpty() }
            }
            assertEquals(heard(Original.files), heard(english))
        }
    }

    @Test
    fun theMarksComeInTheSameOrder() {
        for (n in 0 until 48) assertEquals(
            Newspaper(Original.files, n).column.programs.values.filter { it != 9000 }, Newspaper(english, n).column.programs.values.filter { it != 9000 }, "paper $n",
        )
    }

    private companion object {
        val MONTHS = "January February March April May June July August September October November December".split(' ')
        val GERMAN_WORDS = "das und nicht wird werden sind einer eine mit bei nach sich ist den dem zur zum im".split(' ').toSet()
    }
}
