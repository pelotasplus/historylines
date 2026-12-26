package dev.pelotasplus.historyline.data

/** Each frame changes the picture that the frame before it left. */
class Animation(data: ByteArray) {
    /** [bytes] go to every fourth pixel from [start] on. */
    private class Run(val start: Int, val bytes: ByteArray)

    private val frames: List<List<Run>>

    init {
        val from = Bytes(data)
        val found = mutableListOf<List<Run>>()
        var p = 0
        while (from.ascii(p, 4) == "VDIF") {
            p += 4
            val runs = mutableListOf<Run>()
            for (plane in 0..3) {
                var place = 0
                while (true) {
                    val code = from.u8(p++)
                    if (code == 0xFF) {
                        place = from.u16(p)
                        p += 2
                        if (place >= PLANE) break
                        continue
                    }
                    val isRun = code and 0x80 != 0
                    val length = if (isRun) (code and 0x7F) + 2 else code
                    val bytes = if (isRun) from.u8(p).toByte().let { b -> ByteArray(length) { b } } else from.copy(p, length)
                    p += if (isRun) 1 else length
                    if (place + length > PLANE) throw ImportException("An animation is damaged.")
                    runs += Run(place * 4 + plane, bytes)
                    place += length
                }
            }
            found += runs
        }
        if (from.ascii(p, 4) != "ENDE") throw ImportException("An animation is damaged.")
        frames = found
    }

    val size: Int get() = frames.size

    /** [screen] holds 320 by 200 pixels; the picture is moved by [left]. */
    fun apply(frame: Int, screen: ByteArray, left: Int = 0) {
        for (run in frames[frame]) {
            for ((i, b) in run.bytes.withIndex()) screen[left + run.start + 4 * i] = b
        }
    }

    private companion object {
        const val PLANE = 16000
    }
}
