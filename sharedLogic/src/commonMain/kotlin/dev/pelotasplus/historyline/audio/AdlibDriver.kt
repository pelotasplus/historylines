package dev.pelotasplus.historyline.audio

import dev.pelotasplus.historyline.data.Tune

/**
 * The original's driver for the AdLib: one piece of music and four effects share nine voices. An effect takes the
 * topmost free ones; the music goes on silently there and gets them back afterwards. See MUSIC in historyline.chani.
 */
internal class AdlibDriver(private val write: (register: Int, value: Int) -> Unit) {
    /** What is needed to set a voice of the chip up again. */
    private class Voice {
        var instrument = ByteArray(INSTRUMENT)
        var volume = 0
        var level = 0
        var note = 0
        var owner = 0

        fun copyFrom(other: Voice) {
            instrument = other.instrument
            level = other.level
            note = other.note
        }

        fun copyAllFrom(other: Voice) {
            copyFrom(other)
            volume = other.volume
            owner = other.owner
        }
    }

    private class Track {
        var tune: Tune? = null
        var voices = 0
        var volume = 0
        var times = 0
        var isEndless = false
        var isPrepared = false
        var isRunning = false
        var base = 0
        var at = 0
        var due = 0L
        var speed = SAME_SPEED
    }

    private val voices = List(VOICES) { Voice() }
    private val hidden = List(VOICES) { Voice() }
    private val tracks = List(MUSIC + 1) { Track() }
    private val music get() = tracks[MUSIC]
    private var counter = 0L
    private var isMusicOn = false
    private var musicVolume = 0
    private var taken = 0

    /** For whom the chip is written; from [MUSIC] on, what belongs to voices taken by effects is only noted. */
    private var owner = 0
    private var tempo = 0
    private var fade: Fade? = null
    private var loop: Loop? = null

    /** The period of [tick], in 1/1193182 s. */
    val timer: Int get() = if (tempo == 0) FIRST_TIMER else tempo

    /** Rising or falling: [fadeStep] is due every tenth of a second. */
    val isFading: Boolean get() = fade != null

    /** The original waits as long as this is so. */
    val isStopping: Boolean get() = fade?.isEnd == true

    private class Fade(val from: Int, val to: Int, val steps: Int, val isEnd: Boolean) {
        var step = 0
    }

    /** Places in the track, and what the voices are at the first. */
    private class Loop(val from: Int, val to: Int, val voices: List<Voice>)

    // ---- what the game asks for

    fun prepare(channel: Int, tune: Tune, volume: Int, times: Int) {
        stop(channel)
        if (tune.voices <= VOICES - taken) {
            tracks[channel].prepare(tune, times)
            tracks[channel].volume = volume
        }
    }

    fun start() {
        for (channel in EFFECTS) start(channel)
    }

    fun stop(channel: Int) {
        if (channel !in EFFECTS || !tracks[channel].isRunning) return
        val track = tracks[channel]
        track.isPrepared = false
        track.isRunning = false
        giveBack(channel)
    }

    fun playMusic(tune: Tune, fade: Int, volume: Int = FULL) {
        music.prepare(tune, times = 0)
        loop = null
        isMusicOn = true
        music.volume = if (fade == 0) volume else 0
        start(MUSIC)
        if (fade == 0) setMusicVolume(volume)
        musicVolume = volume
        this.fade = if (fade == 0) null else Fade(0, volume, fade, isEnd = false)
    }

    /** In seconds of the piece's own count. Nothing changes if it has not that many. */
    fun loopMusic(from: Int, to: Int) {
        val tune = music.tune
        if (!isMusicOn || tune == null) return
        val kept = List(VOICES) { Voice() }
        for (voice in kept.take(tune.voices)) voice.volume = musicVolume
        var p = 0
        var time = 0
        fun walk(second: Int, isKept: Boolean): Int? {
            while (time < second * tune.second) {
                val event = tune.track.getOrNull(p++)?.let { it.toInt() and 0xFF } ?: return null
                val voice = kept[(event and 15).coerceAtMost(VOICES - 1)]
                when (event shr 4) {
                    0 -> time += (event and 15 shl 8 or tune.track.u8(p++)) shl 7
                    1 -> {
                        if (isKept) voice.note = tune.track.u16(p)
                        p += 2
                    }
                    2 -> if (isKept) voice.note = voice.note and 0xDFFF
                    3 -> {
                        if (isKept) voice.level = tune.track.u8(p)
                        p++
                    }
                    4 -> {
                        if (isKept) {
                            voice.instrument = tune.track.copyOfRange(p, p + INSTRUMENT)
                            voice.owner = MUSIC
                        }
                        p += INSTRUMENT
                    }
                    6 -> p += 2
                    7 -> p = if (event == END) return null else p + 1 + tune.track.u8(p)
                    else -> time += event and 0x7F
                }
            }
            return p
        }
        val start = walk(from, isKept = true) ?: return
        val end = walk(to, isKept = false) ?: return
        loop = Loop(start, end, kept)
    }

    fun stopMusic(fade: Int) {
        for (channel in EFFECTS) stop(channel)
        if (!isMusicOn) return
        this.fade = if (fade == 0) null else Fade(musicVolume, 0, fade, isEnd = true)
        if (fade == 0) isMusicOn = false
    }

    fun fadeStep() {
        val fade = fade ?: return
        if (++fade.step <= fade.steps) return setMusicVolume((fade.to - fade.from) * fade.step / fade.steps + fade.from)
        this.fade = null
        if (fade.isEnd) {
            isMusicOn = false
            owner = 0
            silence()
        }
    }

    fun tick() {
        counter++
        if (isMusicOn && counter >= music.due) {
            owner = MUSIC
            loop?.takeIf { music.at >= it.to }?.let(::rewind)
            music.play()
        }
        if (taken == 0) return
        owner = EFFECTS.first
        for (channel in EFFECTS) {
            val track = tracks[channel]
            if (track.isRunning && counter >= track.due) track.play()
            owner++
        }
    }

    // ---- tracks

    private fun Track.prepare(tune: Tune, times: Int) {
        this.tune = tune
        this.times = times
        isEndless = times == 0
        voices = tune.voices
        speed = SAME_SPEED
        at = 0
        isPrepared = true
        isRunning = false
    }

    private fun start(channel: Int) {
        owner = channel
        val track = tracks[channel]
        if (!track.isPrepared || track.isRunning) return
        if (channel != MUSIC) {
            if (taken + track.voices > VOICES) return
            taken += track.voices
            track.base = VOICES - taken
        }
        for (v in track.base until track.base + track.voices) {
            if (v < music.voices) {
                hidden[v].copyFrom(voices[v])
                hidden[v].volume = musicVolume
            }
            setVolume(v, 0)
            noteOff(v)
            voices[v].volume = minOf(track.volume, FULL)
        }
        track.isRunning = true
        track.due = counter + START_DELAY
    }

    /** Voices of effects below move up into the gap, and the lowest ones go back to the music. */
    private fun giveBack(channel: Int) {
        val ended = tracks[channel]
        val count = ended.voices
        val lowest = VOICES - taken
        taken -= count
        for (other in EFFECTS) {
            if (other != channel && tracks[other].isPrepared && tracks[other].base < ended.base) tracks[other].base += count
        }
        for (v in ended.base + count - 1 downTo lowest + count) {
            voices[v].copyFrom(voices[v - count])
            voices[v].volume = voices[v - count].volume
            voices[v].owner = voices[v - count].owner
            owner = voices[v].owner
            restore(v, voices[v])
        }
        for (v in lowest until lowest + count) {
            if (v < music.voices) {
                voices[v].volume = musicVolume
                voices[v].level = hidden[v].level
                voices[v].owner = MUSIC
                owner = MUSIC
                restore(v, hidden[v])
            } else {
                noteOff(v)
                setVolume(v, 0)
            }
        }
    }

    private fun restore(voice: Int, from: Voice) {
        val note = from.note
        noteOff(voice)
        setInstrument(voice, from.instrument)
        noteOn(voice, note)
    }

    /** Up to the next wait. A place counts from there, so what follows it is done again if the end is not heard. */
    private fun Track.play() {
        val track = tune!!.track
        val isMusic = this === music
        var p = at
        while (true) {
            val event = track.u8(p++)
            val low = event and 15
            val voice = base + low
            when (event shr 4) {
                0 -> return waitFor(((low shl 8 or track.u8(p++)) shl 7) and 0xFFFF, p)
                1 -> if (voice < VOICES) {
                    val note = track.u16(p)
                    p += 2
                    if (isMusic && isTaken(voice)) hidden[voice].note = note else noteOn(voice, note)
                }
                // The original clears the wrong bit of a hidden note: it is heard again when its voice comes back.
                2 -> if (voice < VOICES) {
                    if (isMusic && isTaken(voice)) hidden[voice].run { note = note and 0xFFDF } else noteOff(voice)
                }
                3 -> {
                    if (voice < VOICES) setLevel(voice, track.u8(p))
                    p++
                }
                4 -> if (voice < VOICES) {
                    setInstrument(voice, track.copyOfRange(p, p + INSTRUMENT))
                    p += INSTRUMENT
                }
                5 -> Unit
                6 -> {
                    setTempo(track.u8(p) shl 8 or track.u8(p + 1), isMusic)
                    p += 2
                }
                7 -> {
                    if (event == END) return end()
                    p += if (low == 0) 3 else 1 + track.u8(p)
                }
                else -> return waitFor(event and 0x7F, p)
            }
        }
    }

    private fun rewind(loop: Loop) {
        music.at = loop.from
        for (v in 0 until music.voices) {
            val kept = loop.voices[v]
            if (isTaken(v)) {
                hidden[v].copyAllFrom(kept)
            } else {
                voices[v].copyAllFrom(kept)
                setInstrument(v, kept.instrument)
                noteOn(v, kept.note)
            }
            setVolume(v, voices[v].volume)
        }
    }

    private fun Track.end() {
        if (!isEndless && --times <= 0) return stop(owner)
        at = 0
        if (this === music) due = counter
    }

    private fun Track.waitFor(ticks: Int, next: Int) {
        due += if (this === music) ticks else ticks * speed shr 8
        at = next
    }

    private fun Track.setTempo(own: Int, isMusic: Boolean) {
        if (isMusic || !isMusicOn && tempo == 0) tempo = own else speed = (own shl 8) / tempo
    }

    private fun isTaken(voice: Int) = taken > 0 && voice >= VOICES - taken

    private fun setMusicVolume(volume: Int) {
        val before = owner
        musicVolume = volume
        owner = MUSIC
        for (v in 0 until music.voices) setVolume(v, volume)
        owner = before
    }

    // ---- the chip

    private fun noteOn(voice: Int, note: Int) {
        voices[voice].note = note
        write(0xA0 + voice, note and 0xFF)
        write(0xB0 + voice, note shr 8)
    }

    private fun noteOff(voice: Int) {
        voices[voice].note = voices[voice].note and 0xDFFF
        write(0xB0 + voice, voices[voice].note shr 8)
    }

    private fun setInstrument(voice: Int, instrument: ByteArray) {
        if (owner == MUSIC && isTaken(voice)) {
            hidden[voice].instrument = instrument
            return
        }
        voices[voice].instrument = instrument
        val operator = OPERATORS[voice]
        fun part(register: Int, n: Int, quiet: Int = 0) = write(register + operator, instrument.u8(n) or quiet)
        // Quiet until the volume is set, or it clicks.
        part(0x20, 0)
        part(0x40, 1, if (instrument.hearsBoth) QUIET else 0)
        part(0x60, 2)
        part(0x80, 3)
        part(0xE0, 4)
        part(0x23, 5)
        part(0x43, 6, QUIET)
        part(0x63, 7)
        part(0x83, 8)
        write(1, 0x20)
        part(0xE3, 9)
        write(0xC0 + voice, instrument.u8(10))
        voices[voice].owner = owner
        setVolume(voice, voices[voice].volume)
    }

    private fun setLevel(voice: Int, level: Int) {
        if (owner >= MUSIC && isTaken(voice)) {
            hidden[voice].level = level
            return
        }
        voices[voice].level = level
        setVolume(voice, voices[voice].volume)
    }

    private fun setVolume(voice: Int, volume: Int) {
        if (isMusicOn && owner >= MUSIC && isTaken(voice)) {
            hidden[voice].volume = volume
            return
        }
        voices[voice].volume = volume
        val (instrument, level) = voices[voice].run { instrument to level }
        fun quieter(byte: Int) = QUIET - (((QUIET - (byte and QUIET)) * level shr 8) * volume shr 8) or (byte and 0xC0)
        write(0x43 + OPERATORS[voice], quieter(instrument.u8(6)))
        if (instrument.hearsBoth) write(0x40 + OPERATORS[voice], quieter(instrument.u8(1)))
    }

    private fun silence() {
        write(1, 0)
        write(1, 0x20)
        for (operator in OPERATORS) {
            write(0x40 + operator, QUIET)
            write(0x43 + operator, QUIET)
        }
    }

    private companion object {
        const val VOICES = 9
        val EFFECTS = 8..11
        const val MUSIC = 12
        const val INSTRUMENT = 11
        const val FULL = 255
        const val QUIET = 0x3F
        const val SAME_SPEED = 0x100
        const val START_DELAY = 3
        const val FIRST_TIMER = 0x1843
        const val END = 0x77
        val OPERATORS = intArrayOf(0, 1, 2, 8, 9, 10, 16, 17, 18)

        val Tune.voices: Int get() = header.u8(2)

        /** Of the first operator, too, and not only as it changes the second one. */
        val ByteArray.hearsBoth: Boolean get() = u8(10) and 1 != 0

        fun ByteArray.u8(at: Int): Int = this[at].toInt() and 0xFF
        fun ByteArray.u16(at: Int): Int = u8(at) or (u8(at + 1) shl 8)
    }
}
