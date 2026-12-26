package dev.pelotasplus.historyline.audio

/**
 * AdLib and Sound Blaster with the original's driver. Time passes only by [next]. Not thread safe: whoever asks from
 * another thread must lock around it.
 */
class SoundCard {
    private val chip = Opl2()
    private val driver = AdlibDriver(chip::write)
    private val mixer = SampleMixer()
    private val waiting = ArrayDeque<SoundOrder>()
    private var tickPhase = 0L
    private var fadePhase = 0
    private var samplePhase = 0
    private var sample = 0

    /** What follows the end of music waits until it has faded, as the original's program does. */
    fun give(orders: List<SoundOrder>) {
        for (order in orders) {
            if (order is SoundOrder.StopMusic) waiting.removeAll { it !is SoundOrder.Silence }
            waiting += order
            obey()
        }
    }

    /** From -1 to 1 without clipping, [Opl2.RATE] a second. */
    fun next(): Float {
        tickPhase += TIMER_HZ
        while (tickPhase >= driver.timer.toLong() * Opl2.RATE) {
            tickPhase -= driver.timer.toLong() * Opl2.RATE
            driver.tick()
        }
        if (driver.isFading && ++fadePhase >= Opl2.RATE / 10) {
            fadePhase = 0
            driver.fadeStep()
            obey()
        }
        samplePhase += SampleMixer.RATE
        if (samplePhase >= Opl2.RATE) {
            samplePhase -= Opl2.RATE
            sample = mixer.next()
        }
        return chip.next() * ADLIB + sample * SAMPLES
    }

    private fun obey() {
        while (!driver.isStopping) obey(waiting.removeFirstOrNull() ?: return)
    }

    private fun obey(order: SoundOrder) {
        when (order) {
            is SoundOrder.Play -> mixer.prepare(order.channel, order.sample, order.volume, order.times, order.step)
            is SoundOrder.PlayTune -> driver.prepare(order.channel, order.tune, order.volume, times = 1)
            SoundOrder.Start -> {
                mixer.start()
                driver.start()
            }
            is SoundOrder.Silence -> {
                mixer.stop(order.channel)
                driver.stop(order.channel)
            }
            is SoundOrder.PlayMusic -> {
                fadePhase = 0
                driver.playMusic(order.tune, order.fade)
            }
            is SoundOrder.LoopMusic -> driver.loopMusic(order.from, order.to)
            is SoundOrder.StopMusic -> {
                fadePhase = 0
                driver.stopMusic(order.fade)
            }
        }
    }

    private companion object {
        const val TIMER_HZ = 1_193_182L

        // The game does not say how loud they are: as loud as possible without clipping anywhere, and both the same.
        const val ADLIB = 6.8f / 32768
        const val SAMPLES = 1f / 71
    }
}

/** What is left of orders that could not be heard: no effects, and the last word about the music. */
fun List<SoundOrder>.stillWanted(): List<SoundOrder> {
    val last = indexOfLast { it is SoundOrder.PlayMusic || it is SoundOrder.StopMusic }
    val loop = drop(last + 1).lastOrNull { it is SoundOrder.LoopMusic }.takeIf { getOrNull(last) !is SoundOrder.StopMusic }
    return filterIsInstance<SoundOrder.Silence>() + listOfNotNull(getOrNull(last), loop)
}
