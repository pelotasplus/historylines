package dev.pelotasplus.historyline.ui

import dev.pelotasplus.historyline.audio.SoundOrder

/** The device's sound output. Without one, or if it fails, the game is silent. */
interface Speaker {
    /** False until first set: nothing is heard, and the sounds stand still. */
    var isOn: Boolean

    fun give(orders: List<SoundOrder>)

    /** Called every frame while it is on. */
    fun onFrame()

    fun close()
}

expect fun Speaker(): Speaker

internal object Silence : Speaker {
    override var isOn = false
    override fun give(orders: List<SoundOrder>) = Unit
    override fun onFrame() = Unit
    override fun close() = Unit
}
