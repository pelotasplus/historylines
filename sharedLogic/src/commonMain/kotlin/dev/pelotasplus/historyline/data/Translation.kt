package dev.pelotasplus.historyline.data

enum class Language { GERMAN, ENGLISH }

/** Of the word that a platform has kept; German if it is none. */
fun languageOf(word: String?): Language = Language.entries.find { it.name == word?.trim()?.uppercase() } ?: Language.GERMAN

/** What the game speaks now. */
class Speech(var language: Language = Language.GERMAN)

/** Stands for the text of the original. */
internal const val SAME = "="

/** The texts of the game in another language, by the numbers and names of its files. */
internal class Translation(
    val gameTexts: Map<Int, String>,
    val units: List<String>,
    val menu: MenuWords,
    val newUnits: NewUnitWords,
    /** The lines of INTRO/BANG.TXT. */
    val question: List<String>,
    /** The runs of each text that scrolls, by the name of its file. */
    val columns: Map<String, List<String>>,
)

/** By the numbers of MNUDATA.DAT. */
internal class MenuWords(val texts: List<String>, val items: List<ItemWords>, val titles: List<String>)

internal class ItemWords(val choices: List<String>, val help: List<String>)

/** [months] has a thirteenth, which is what the original shows after December. [stories] go by the number of the type. */
internal class NewUnitWords(
    val title: String,
    val months: List<String>,
    val labels: NewUnitLabels,
    val stories: Map<Int, List<String>>,
)

internal class NewUnitLabels(
    val weapons: String,
    val range: String,
    val air: String,
    val sea: String,
    val ground: String,
    val armour: String,
    val speed: String,
    val weight: String,
    val group: String,
)

/** What stands between two marks and is not only blanks, with the number of its font. */
internal class Run(val font: Int, val text: String, val isBehindNumber: Boolean, val start: Int, val end: Int)

/** Of a text of [Column], up to its end. */
internal fun runs(text: ByteArray): List<Run> = buildList {
    var at = 0
    var font = 0
    var isBehindNumber = false
    var start = 0
    fun endRun() {
        var from = start
        var to = at
        while (from < to && text[from] in 0..BLANK) from++
        while (to > from && text[to - 1] in 0..BLANK) to--
        if (from < to) add(Run(font, cp437(text.copyOfRange(from, to)), isBehindNumber && from == start, from, to))
    }
    while (at < text.size) {
        if (text[at] != MARK) {
            at++
            continue
        }
        endRun()
        val kind = text.getOrNull(at + 1)?.toInt()?.toChar()
        at += 2
        if (kind == 'A') at++ else {
            val number = at
            while (at < text.size && text[at] in DIGITS) at++
            if (kind == 'F') font = text.decodeToString(number, at).toInt()
        }
        start = at
        isBehindNumber = kind != 'A'
    }
    at = minOf(at, text.size)
    endRun()
}

/** [words] in place of the runs; blanks and line ends around each stay. */
internal fun withRuns(text: ByteArray, words: List<String>): ByteArray {
    val runs = runs(text)
    require(runs.size == words.size) { "${words.size} runs for ${runs.size}" }
    var at = 0
    var out = ByteArray(0)
    for ((run, word) in runs.zip(words)) {
        out += text.copyOfRange(at, run.start) + if (word == SAME) text.copyOfRange(run.start, run.end) else dosLetters(word)
        at = run.end
    }
    return out + text.copyOfRange(at, text.size)
}

private const val MARK = '^'.code.toByte()
private const val BLANK = 0x20
private val DIGITS = '0'.code.toByte()..'9'.code.toByte()
