package dev.pelotasplus.historyline.data

/** What an event of a sequence does; see BATTLE SEQUENCES in historyline.chani. */
internal object FightFlag {
    const val STAYS = 1
    const val DIES = 2
    const val EMPTY = 4
    const val STANDS = 8
    const val HITS = 0x10
    const val SHOOTS = 0x20
    const val NEAR_ONLY = 0x40
    const val LAST = 0x80
}

/** A size of 0x100 is that of the file, more is smaller, less than 0 is mirrored. */
internal class Pose(val x: Int, val y: Int, val scaleX: Int, val scaleY: Int)

/** [pictures] are shown in turn. */
internal class FightEvent(
    val flags: Int, val man: Int, val start: Int, val end: Int, val from: Pose, val to: Pose, val pictures: List<Int>,
)

internal class EventList(val events: List<FightEvent>, val pictures: List<Picture>)

/** The parts of the battle sequences: seq/waw.seq, seq/seq.dat, lib/fight.dat. */
internal class SequenceParts(files: GameFiles) {
    /** [effects]: of the engine, a shot and a hit. */
    class Look(
        val picture: String, val attack: String, val attackFrom: Int, val defence: String, val defenceFrom: Int, val effects: List<Int>,
    )

    class Place(val name: String, val x: Int, val y: Int)
    class Ground(val left: Place, val right: Place)
    class Effect(val sample: String, val tune: String, val rate: Int)

    /** By the type of the unit, the first one blank. */
    val looks: List<Look>

    /** By the cover of the ground. */
    val grounds: List<Ground>
    val effects: List<Effect>

    private val library by lazy { Library(files.read("seq/seq.dat")) }
    private val figures by lazy { Library(files.read("lib/fight.dat")) }
    private val sequences = mutableMapOf<String, EventList>()
    private val pictures = mutableMapOf<String, Picture>()

    init {
        val data = files.read("seq/waw.seq")
        val from = Bytes(data)
        fun text(at: Int, length: Int) = cp437(from.copy(at, length))
        fun place(at: Int) = Place(text(at, 8), from.u16(at + 8), from.u16(at + 10))
        val starts = List(6) { from.u16(2 * it) }
        val sounds = (starts[4] until starts[5] step 4).map { at -> List(3) { from.u8(at + it) } }
        looks = (starts[0] until starts[1] step 20).mapIndexed { n, at ->
            Look(text(at, 8), text(at + 10, 4), from.u16(at + 8), text(at + 16, 4), from.u16(at + 14), sounds[n])
        }
        grounds = (starts[2] until starts[3] step 24).map { Ground(place(it), place(it + 12)) }
        effects = (starts[5]..data.size - 22 step 22).map { Effect(text(it, 10), text(it + 10, 10), from.u16(it + 20)) }
    }

    /** The attack of the left unit and the defence of the right one; types count from 0. */
    fun names(left: Int, right: Int): List<String> {
        val attack = looks[left + 1].attack
        val defence = looks[right + 1].defence
        return listOf((if (defence[1] in FLYING) "F" else "V") + attack.drop(1), (if (attack[1] in FLYING) "B" else "H") + defence.drop(1))
    }

    fun groups(left: Int, right: Int): List<EventList> = names(left, right).map(::sequence)

    fun sequence(name: String): EventList = sequences.getOrPut(name) {
        val data = library.item(library.names.indexOf(name))
        val from = Bytes(data)
        val events = generateSequence(from.u16(2)) { it + EVENT }.takeWhile { from.u8(it) and FightFlag.LAST == 0 }.map { event(from, it) }.toList()
        val names = generateSequence(from.u16(0)) { it + 8 }.takeWhile { it + 8 <= data.size && from.u8(it) != 0 }.map { cp437(from.copy(it, 8)) }
        EventList(events, names.map(::figure).toList())
    }

    fun figure(name: String): Picture = pictures.getOrPut(name) { picture(figures.item(figures.names.indexOf(name)), name) }

    private fun event(from: Bytes, at: Int): FightEvent {
        fun word(n: Int) = from.s16(at + n)
        val picture = word(0x1E)
        val shown = if (word(0x20) == -1) listOf(picture) else generateSequence(picture) { it + 2 }.map(from::s16).takeWhile { it != -1 }.toList()
        return FightEvent(
            from.u8(at), from.u8(at + 1), word(2), word(4),
            Pose(word(6), word(8), word(0x12), word(0x14)), Pose(word(0x0C), word(0x0E), word(0x16), word(0x18)), shown,
        )
    }

    private companion object {
        const val EVENT = 0x22
        const val FLYING = "CY"
    }
}
