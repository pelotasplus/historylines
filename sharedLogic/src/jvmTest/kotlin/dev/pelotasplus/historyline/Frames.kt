package dev.pelotasplus.historyline

import dev.pelotasplus.historyline.computer.Chance
import dev.pelotasplus.historyline.data.GameFiles
import dev.pelotasplus.historyline.flow.Battle
import dev.pelotasplus.historyline.flow.BattleInput
import dev.pelotasplus.historyline.flow.BattleLoop
import dev.pelotasplus.historyline.flow.BattleSettings
import dev.pelotasplus.historyline.flow.Controls
import dev.pelotasplus.historyline.flow.Machine
import dev.pelotasplus.historyline.flow.Sound
import dev.pelotasplus.historyline.flow.View
import dev.pelotasplus.historyline.render.Framebuffer
import java.security.MessageDigest

/**
 * A battle of the original frame by frame, see ../tools/frames.py. With other [files] than the original's, which may be
 * in another language, all but the pictures is compared.
 */
internal class Frames private constructor(
    private val name: String, private val rows: List<List<String>>, private val files: GameFiles, private val onPage: (Framebuffer) -> Unit,
) {
    constructor(name: String, files: GameFiles = Original.files, onPage: (Framebuffer) -> Unit = {}) : this(name, recording(name), files, onPage)

    private val hasPictures get() = files === Original.files

    private val first = Memory("$name-first", "frames")
    private val inputs = rows.filter { it[0] in INPUTS }
    private val shown = rows.flatMapIndexed { n, row ->
        val isWithoutItsFilm = row[0] == "scene" && rows[n + 1][0] != "music"
        if (isWithoutItsFilm) List(ROWS_OF_THE_DEPOT) { listOf(ANYTHING) } else listOf(row).filter { it[0] in SHOWN }
    }

    fun row(kind: String, n: Int): Int = rows.indices.filter { rows[it][0] == kind }[n]
    fun isPressed(row: Int) = "ff" in rows[row][2].take(10)
    fun changed(row: Int, column: Int, value: String) =
        Frames(name, rows.mapIndexed { n, r -> if (n == row) r.mapIndexed { i, v -> if (i == column) value else v } else r }, files, onPage)
    fun without(row: Int) = Frames(name, rows.filterIndexed { n, _ -> n != row }, files, onPage)

    /** What was put in, whoever asks for it. */
    private inner class Recorded : BattleInput {
        var next = 0
        private val row get() = inputs.getOrNull(next)
        private fun take(kind: String) = row?.takeIf { it[0] == kind }?.also { next++ }

        override val isPressed = false

        /** A key ends a sequence after all pages that the original showed. */
        override val hasKey: Boolean
            get() {
                val cut = rows.indices.filter { rows[it][0] in INPUTS }.getOrNull(next)?.takeIf { rows[it][0] == "cut" } ?: return false
                return (rows.subList(0, cut).count { it[0] == "frame" } == frame).also { if (it) next++ }
            }

        override fun pad(player: Int): Controls.Record {
            return recorded((take("pad") ?: throw Difference("a pad is read, but the original has $row"))[2])
        }

        override fun takeKey() = row?.takeIf { it[0] == "pad" }?.get(3)?.toInt() ?: 0
        override fun answer() = take("answer")?.let { it[1] == "yes" }
        override fun digit() = take("digit")?.let { it[1].toInt() }
        override fun takePress() = take("pressed") != null
        override fun forgetFire() = Unit
        override fun takeLoss() = false
        override fun mouse(player: Int?, speed: Int) = Unit
    }

    private class Difference(message: String) : Exception(message)

    /** In retraces, ours and the original's, before each page but the first; to be asked for after [difference]. */
    val waits: List<Pair<Int, Double>>
        get() = shown.filter { it[0] == "frame" }.map { it[2].toLong() }.zipWithNext { a, b -> (b - a) / CYCLES_A_RETRACE }
            .let { theirs -> pages.zipWithNext { a, b -> b - a }.zip(theirs) }
    private val pages = mutableListOf<Int>()

    /** At each page. */
    val lights = mutableListOf<Int>()
    val heard = mutableListOf<Sound>()
    private var frame = 0

    /** Null if the app shows the same. */
    fun difference(): String? {
        val input = Recorded()
        val chance = Chance(1, 281)
        val fights = rows.filter { it[0] == "fight" }.map(::Seed).iterator()
        val battle = Battle(
            files, first.settings, chance, state = first.state, attacker = first.attacker,
            clock = { fights.next().also { if (it.w != chance.w) throw Difference("w is ${chance.w}, but the original has ${it.w}") }.ticks },
        )
        lateinit var loop: BattleLoop
        lateinit var firstPage: ByteArray
        val machine = Machine(files) {
            loop = BattleLoop(this, files, battle, input)
            with(loop) {
                begin(first.views.map { it.place }, first.views.map { it.sign }.takeIf { first.views.all { it.mode == View.Mode.ENDED } })
                firstPage = page.pixels.copyOf()
                play()
            }
        }
        var at = 0
        frame = 0
        fun fail(what: String): String {
            val last = inputs.subList(maxOf(0, input.next - 6), input.next).joinToString("\n  ")
            return "$name, frame $frame: $what\nafter\n  $last\n" + loop.views.joinToString("\n") { "${it.mode} ${it.step} ${it.sign} at ${it.column},${it.row} in ${it.corner}, ${it.x},${it.y}" }
        }
        try {
            repeat(MOST_STEPS) {
                if (at == shown.size || machine.isOver) return@repeat
                val flips = machine.flips
                if (it == 1 && hasPictures) differences(unpacked("frames/$name-first.idx.gz"), firstPage)?.let { return fail("the first page: $it") }
                for (sound in machine.step(emptyList())) {
                    if (at == shown.size) break
                    heard += sound
                    val theirs = shown[at++]
                    if (theirs[0] == ANYTHING) continue
                    val ours = sound.row()
                    if (theirs.take(ours.size) != ours) return fail("$ours, but the original has $theirs")
                }
                if (machine.flips == flips || at == shown.size) return@repeat
                pages += it
                lights += machine.brightness
                onPage(machine.page)
                val theirs = shown[at++]
                if (theirs[0] == ANYTHING) return@repeat
                if (theirs[0] != "frame") return fail("a page, but the original has $theirs")
                val wrong = if (hasPictures) Part.entries.filter { it.hash(machine.page) != theirs[3 + it.ordinal] } else emptyList()
                if (wrong.isNotEmpty()) {
                    java.io.File(System.getProperty("java.io.tmpdir"), "$name.idx").writeBytes(machine.page.pixels)
                    return fail("other pictures: ${wrong.joinToString { it.name }}")
                }
                val row = row("frame", frame)
                val light = rows.subList(0, row).lastOrNull { it[0] in LIGHTS }?.takeIf { it[0] == "light" }
                if (light != null && light[1].toInt() != machine.brightness) return fail("light ${machine.brightness}, but the original has $light")
                val before = rows.subList(0, row).count { it[0] in INPUTS }
                if (input.next != before) return fail("${input.next} inputs were read, the original read $before")
                frame++
            }
        } catch (e: Difference) {
            return fail(e.message!!)
        }
        if (at < shown.size) return fail("the end, but the original has ${shown[at]}")
        return runCatching { assertSame(Memory("$name-last", "frames").state, battle.state, "$name at its end") }.exceptionOrNull()?.message
    }

    private fun Sound.row(): List<String> = when (this) {
        is Sound.Effect -> listOf("effect", "$number")
        is Sound.InFilm -> listOf("effect", "$number")
        is Sound.Music -> listOf("music", file)
        is Sound.LoopMusic -> listOf("loop", "$from", "$to")
        is Sound.InFight -> listOf("part", "$channel", "$volume", "$times")
        is Sound.StopChannel -> listOf("silence", "$channel")
        is Sound.Stop -> listOf("stop")
    }

    private fun differences(theirs: ByteArray, ours: ByteArray): String? =
        ours.indices.filter { ours[it] != theirs[it] }.take(5).map { Triple(it % 320, it / 320, "${ours[it]} for ${theirs[it]}") }.takeIf { it.isNotEmpty() }?.toString()

    private companion object {
        val INPUTS = setOf("pad", "answer", "pressed", "digit", "cut")
        val SHOWN = setOf("frame", "effect", "music", "stop", "part", "silence")

        /** After any of these the light is no longer that of a sequence. */
        val LIGHTS = setOf("light", "effect", "music", "stop", "silence")
        const val ANYTHING = "anything"

        /** Music, 18 pages and its end. */
        const val ROWS_OF_THE_DEPOT = 20
        const val CYCLES_A_RETRACE = 141_645.0
        const val MOST_STEPS = 40_000
    }
}

/** The generator when a sequence began; [ticks] is the clock it came from. */
internal class Seed(fight: List<String>) {
    private val a = fight[fight.size - 3].trim('[').toInt()
    private val b = fight[fight.size - 2].toInt()
    val w = fight.last().trim(']').toInt()
    val ticks = (a shl 8 and 0xFF0000) or (b xor (a shr 8))
}

/** The rows of ../tools/frames.py. */
internal fun recording(name: String): List<List<String>> =
    unpacked("frames/$name.jsonl.gz").decodeToString().trim().lines().map { row -> row.trim('[', ']').split(", ").map { it.trim('"') } }

/** [bytes]: the original's record of a pad. */
internal fun recorded(bytes: String): Controls.Record {
    val isSet = bytes.chunked(2).map { it != "00" }
    return Controls.Record().apply {
        left = isSet[0]
        right = isSet[1]
        up = isSet[2]
        down = isSet[3]
        fire = isSet[4]
        second = isSet[5]
        isFireUp = isSet[8]
    }
}

internal enum class Part(val left: Int, val rows: IntRange) {
    LEFT(0, 0..186), RIGHT(160, 0..186), LEFT_LINE(0, 187..199), RIGHT_LINE(160, 187..199);

    fun hash(page: Framebuffer): String {
        val digest = MessageDigest.getInstance("SHA-1")
        for (y in rows) digest.update(page.pixels, 320 * y + left, 160)
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}

internal val Memory.settings: BattleSettings
    get() = image.at(STATE).let { state ->
        BattleSettings(
            state.u16(0x4CC3), isWinter, List(2) { state.u8(0x4D3B + 23 * it) and 2 != 0 }, facts[0].limit, facts[0].hidesDepots,
            palette = 0, hasBattleScenes = image.u8(BATTLE_OFF) == 0, mouseSide = 0, mouseSpeed = image.u8(MOUSE_SPEED),
        )
    }
private const val STATE = 0x34730
private const val MOUSE_SPEED = 0x3964B
private const val BATTLE_OFF = 0x3964D
