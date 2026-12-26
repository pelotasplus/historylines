package dev.pelotasplus.historyline.render

import dev.pelotasplus.historyline.computer.Chance
import dev.pelotasplus.historyline.data.EventList
import dev.pelotasplus.historyline.data.FightEvent
import dev.pelotasplus.historyline.data.FightFlag
import dev.pelotasplus.historyline.data.Picture
import dev.pelotasplus.historyline.data.Pose
import dev.pelotasplus.historyline.data.SequenceParts
import dev.pelotasplus.historyline.flow.Sound
import dev.pelotasplus.historyline.rules.has
import kotlin.math.abs

/** The pictures of a battle sequence, one step after the other (play_sequence); it knows no time. */
internal class FightFilm(
    private val parts: SequenceParts, fighters: Fighters, background: Framebuffer, private val stage: FightStage, private val chance: Chance,
) {
    private enum class Man { NONE, STANDS, FALLEN }

    private class Running(val event: FightEvent) {
        var end = event.end
        var next = 0

        /** The first of several comes twice when they begin again. */
        fun picture(): Int {
            if (next == event.pictures.size) {
                next = 0
                return event.pictures[0]
            }
            return event.pictures[next++]
        }
    }

    private class Group(sequence: EventList, type: Int, val delay: Int, val effects: List<Int>, val before: Int, val after: Int) {
        val events = sequence.events.map(::Running)
        val pictures = sequence.pictures
        val men = Array(PLACES) { if (it <= before) Man.STANDS else Man.NONE }
        val isMoving = BooleanArray(PLACES) { it in 1..before }
        val grounds = arrayOfNulls<Kept>(PLACES)
        val keepsGround = type !in KEEP_NO_GROUND
        var left = before
        var shots = before
        var moving: Int? = null
        var isSilent = false

        val losses get() = left - after
    }

    private class Kept(val left: Int, val top: Int, val width: Int, val pixels: ByteArray)

    private class Page(background: Framebuffer) {
        val picture = Framebuffer().also { background.pixels.copyInto(it.pixels) }
        private val under = mutableListOf<Kept>()

        /** In columns of four pixels, as the original has them. */
        fun keep(x: Int, y: Int, width: Int, height: Int): Kept {
            val start = x shr 2 shl 2
            val left = start.coerceIn(0, Framebuffer.WIDTH)
            val right = (start + 4 * ((width shr 2) + 2)).coerceIn(left, Framebuffer.WIDTH)
            val top = y.coerceIn(0, Framebuffer.HEIGHT)
            val rows = (y + height).coerceIn(top, Framebuffer.HEIGHT) - top
            val kept = ByteArray((right - left) * rows)
            for (row in 0 until rows) {
                val at = (top + row) * Framebuffer.WIDTH
                picture.pixels.copyInto(kept, row * (right - left), at + left, at + right)
            }
            return Kept(left, top, right - left, kept)
        }

        fun put(kept: Kept) {
            if (kept.width == 0) return
            for (row in 0 until kept.pixels.size / kept.width) {
                kept.pixels.copyInto(picture.pixels, (kept.top + row) * Framebuffer.WIDTH + kept.left, row * kept.width, (row + 1) * kept.width)
            }
        }

        fun remember(x: Int, y: Int, width: Int, height: Int) {
            under += keep(x, y, width, height)
        }

        fun restore() {
            while (under.isNotEmpty()) put(under.removeLast())
        }
    }

    private class Job(val picture: Picture, val pose: Pose, val stays: Boolean) {
        val width = Framebuffer.scaled(picture.width, pose.scaleX)
        val height = Framebuffer.scaled(picture.height, pose.scaleY)
        val left = pose.x - width / 2
        val top = pose.y - height / 2
    }

    private val groups = parts.groups(fighters.types.first, fighters.types.second).let { (attack, defence) ->
        val (left, right) = fighters.types.toList().map { parts.looks[it + 1] }
        listOf(
            Group(attack, fighters.types.first, left.attackFrom, left.effects, fighters.before.first, fighters.after.first),
            Group(defence, fighters.types.second, right.defenceFrom, right.effects, fighters.before.second, fighters.after.second),
        )
    }
    private val isNear = fighters.isNear
    private val pages = List(2) { Page(background) }
    private var shown = 0
    private var pagesToMark = 0
    private val heard = mutableListOf<Sound>()

    /** 0 before the first. */
    var step = 0
        private set

    /** What the step just done plays, in order. */
    val sounds: List<Sound> get() = heard
    val isRising get() = step < BRIGHT
    val light get() = if (isRising) 4 * step + 3 else 255

    /** The next picture, or null for a step that is not shown. */
    fun advance(everySecond: Boolean): Framebuffer? {
        step++
        heard.clear()
        val page = pages[shown % 2]
        val jobs = mutableListOf<Job>()
        for (n in 1 downTo 0) {
            for (running in groups[n].events) run(n, running, page)?.let(jobs::add)
            engine(n)
        }
        val marks = pagesToMark > 0
        if (marks) {
            stage.losses(page.picture, groups.map { group -> group.men.count { it == Man.FALLEN } }, groups.map { it.left })
            pagesToMark--
        }
        if (everySecond && !marks && step % 2 == 0 && jobs.none { it.stays }) return null
        for (job in jobs) {
            if (!job.stays) page.remember(job.left - 1, job.top - 1, job.width + 2, job.height + 3)
            page.picture.drawScaled(job.picture, job.pose.x, job.pose.y, job.pose.scaleX, job.pose.scaleY)
        }
        shown++
        pages[shown % 2].restore()
        return page.picture
    }

    private fun run(n: Int, running: Running, page: Page): Job? {
        val group = groups[n]
        val event = running.event
        val start = event.start + group.delay
        val end = running.end + group.delay
        if (step !in start..end || !(event.flags has group.men[event.man].flag)) return null
        if (event.flags has FightFlag.NEAR_ONLY && !isNear) return null
        if (event.flags has FightFlag.HITS && step == end) {
            hit(n, event)
            play(n, HIT, LOUD, 1)
        }
        if (event.flags has FightFlag.SHOOTS && step == start) play(n, SHOT, LOUD, 1)
        val isLying = event.flags has FightFlag.DIES && event.flags has FightFlag.STAYS && end > STEPS + 1
        if (isLying) running.end = step + 2
        val stays = event.flags has FightFlag.STAYS && step + 1 >= end
        if (stays) group.isMoving[event.man] = false
        val job = Job(group.pictures[running.picture()], if (stays) event.to else between(event, step - start, end - start), stays)
        if (stays) rest(group, event.man, job, page)
        return job
    }

    /** Keeps the ground under a man who stops, and puts it back when he has fallen. */
    private fun rest(group: Group, man: Int, job: Job, page: Page) {
        val ground = group.grounds[man]
        when {
            man !in 1..6 || !group.keepsGround -> Unit
            ground == null -> group.grounds[man] = page.keep(job.left, job.top, job.width, job.height + 1)
            group.men[man] == Man.FALLEN -> page.put(ground)
        }
    }

    private fun between(event: FightEvent, now: Int, whole: Int): Pose {
        fun at(from: Int, to: Int) = if (whole == 0) from else from + (to - from) * now / whole
        val (from, to) = event.from to event.to
        return Pose(at(from.x, to.x), at(from.y, to.y), at(from.scaleX, to.scaleX), at(from.scaleY, to.scaleY))
    }

    // ---- losses

    /** Spreads the losses, which are known before, over the shots. */
    private fun hit(shooting: Int, event: FightEvent) {
        val from = groups[shooting]
        val struck = groups[1 - shooting]
        val rest = struck.losses
        if (rest > 0) {
            val count = when {
                from.shots == 1 -> rest
                rest > from.shots -> chance.next() % rest
                else -> if (chance.next() and 0xFF > 0x80) 1 else 0
            }
            fall(struck, count, event.to.x)
        }
        from.shots--
        if (from.shots == 0 && struck.losses > 0) fall(struck, struck.losses, event.to.x)
        pagesToMark = 2
    }

    /** Those who stand nearest to the shot. */
    private fun fall(group: Group, count: Int, x: Int) {
        repeat(count) {
            val nearest = group.events.map { it.event }.filter { it.flags has FightFlag.DIES && group.men[it.man] == Man.STANDS }
                .minByOrNull { abs(it.to.x - x) } ?: return
            group.men[nearest.man] = Man.FALLEN
            group.left--
        }
    }

    // ---- sounds

    private fun play(group: Int, effect: Int, volume: Int, times: Int) {
        val number = groups[group].effects[effect]
        if (parts.effects[number].sample.isNotBlank()) heard += Sound.InFight(4 * group + effect, number, volume, times)
    }

    private fun engine(n: Int) {
        val group = groups[n]
        if (group.left == 0) {
            if (!group.isSilent) heard += Sound.StopChannel(n, startsOthers = true)
            group.isSilent = true
            return
        }
        val moving = group.isMoving.count { it }
        if (moving == group.moving) return
        group.moving = moving
        play(n, ENGINE, 0x28 * moving + 0x0F shr n, 1000)
    }

    private val Man.flag
        get() = when (this) {
            Man.NONE -> FightFlag.EMPTY
            Man.STANDS -> FightFlag.STANDS
            Man.FALLEN -> FightFlag.DIES
        }

    companion object {
        const val STEPS = 749
        private const val BRIGHT = 0x40
        private const val PLACES = 7
        private const val ENGINE = 0
        private const val SHOT = 1
        private const val HIT = 2
        private const val LOUD = 0xFF

        /** The balloon, trains and large ships. */
        private val KEEP_NO_GROUND = (23..26) + (31..35)
    }
}
