package dev.pelotasplus.historyline

import dev.pelotasplus.historyline.flow.Battle
import dev.pelotasplus.historyline.flow.BattleInput
import dev.pelotasplus.historyline.flow.BattleLoop
import dev.pelotasplus.historyline.flow.Controls
import dev.pelotasplus.historyline.flow.Machine
import dev.pelotasplus.historyline.flow.Sound
import dev.pelotasplus.historyline.flow.View

/**
 * A battle of the original in which a computer plays. Ours thinks in other steps, so each half is compared as the row of
 * its different pictures, without the line of a computer.
 */
internal class Plan(private val name: String) {
    private val rows = recording(name)
    private val first = Memory("$name-first", "frames")
    private val settings = first.settings
    private val parts = Part.entries.filter { it.ordinal < 2 || !settings.isComputer[it.ordinal - 2] }

    /** The pads of the human by phase. */
    private val pads: List<ArrayDeque<List<String>>> = buildList {
        add(ArrayDeque())
        for (row in rows) {
            if (row[0] == "turn") add(ArrayDeque())
            if (row[0] == "pad") last().addLast(row)
        }
    }

    private inner class Recorded(private val battle: Battle) : BattleInput {
        lateinit var views: List<View>
        private var phase = 0
        private var looks = 0
        private var attacker = battle.attacker
        private val now: ArrayDeque<List<String>>?
            get() {
                if (attacker != battle.attacker) phase++
                attacker = battle.attacker
                return pads.getOrNull(phase)
            }

        override val isPressed = false
        override val hasKey = false
        override fun pad(player: Int) = now?.removeFirstOrNull()?.let { recorded(it[2]) } ?: Controls.Record().apply { isFireUp = true }

        /** The end of the turn some looks after both have ended their phase. */
        override fun takeKey(): Int {
            if (!now.isNullOrEmpty() || views.any { it.mode != View.Mode.ENDED }) looks = 0 else looks++
            return if (looks == LOOKS) F1 else 0
        }
        override fun answer() = null
        override fun digit() = null
        override fun takePress() = false
        override fun forgetFire() = Unit
        override fun takeLoss() = false
        override fun mouse(player: Int?, speed: Int) = Unit
    }

    private fun MutableList<String>.show(picture: String) {
        if (lastOrNull() != picture) add(picture)
    }

    /** Null if the app shows the same. */
    fun difference(): String? {
        val theirs = parts.associateWith { mutableListOf<String>() }
        for (row in rows) if (row[0] == "frame") for (part in parts) theirs.getValue(part).show(row[3 + part.ordinal])
        val ours = parts.associateWith { mutableListOf<String>() }
        val seeds = rows.filter { it[0] == "fight" }.map(::Seed).iterator()
        val battle = Battle(Original.files, settings, first.chance(), state = first.state, attacker = first.attacker, clock = { seeds.next().ticks })
        val input = Recorded(battle)
        lateinit var loop: BattleLoop
        val machine = Machine(Original.files) {
            loop = BattleLoop(this, Original.files, battle, input)
            input.views = loop.views
            with(loop) {
                begin(first.views.map { it.place })
                play()
            }
        }
        val effects = mutableListOf<String>()
        repeat(MOST_STEPS) {
            val flips = machine.flips
            effects += machine.step(emptyList()).filterIsInstance<Sound.Effect>().map { "${it.number}" }
            if (machine.flips == flips) return@repeat
            for (part in parts) {
                val mine = ours.getValue(part)
                mine.show(part.hash(machine.page))
                val at = mine.lastIndex
                val other = theirs.getValue(part)
                if (at < other.size && mine[at] != other[at]) {
                    java.io.File(System.getProperty("java.io.tmpdir"), "$name.idx").writeBytes(machine.page.pixels)
                    val frame = rows.filter { it[0] == "frame" }.indexOfFirst { it[3 + part.ordinal] == other[at] }
                    return "$name: picture $at of ${part.name} (first in frame $frame of the original) differs, ours is " +
                        "${other.indexOf(mine[at])} of theirs, step $it\n" + loop.views.joinToString("\n") { "${it.mode} ${it.step} ${it.sign} at ${it.column},${it.row} in ${it.corner}" }
                }
            }
            if (parts.all { ours.getValue(it).size >= theirs.getValue(it).size }) {
                val wanted = rows.filter { it[0] == "effect" }.groupingBy { it[1] }.eachCount()
                val given = effects.groupingBy { it }.eachCount()
                return if (wanted == given) null else "$name: effects $given, but the original has $wanted"
            }
        }
        return "$name: only ${ours.map { (part, it) -> "${it.size} of ${theirs.getValue(part).size} ${part.name}" }}\n" + loop.views.joinToString("\n") { "${it.mode} ${it.step} ${it.sign} at ${it.column},${it.row} in ${it.corner}" }
    }

    private companion object {
        const val LOOKS = 10
        const val F1 = 0x3B
        const val MOST_STEPS = 40_000
    }
}
