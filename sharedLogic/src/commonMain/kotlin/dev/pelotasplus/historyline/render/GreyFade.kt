package dev.pelotasplus.historyline.render

/** From the [colours] over grey to black and back. Only those of the map and the lines change; a step is a retrace. */
internal class GreyFade(private val colours: Palette) {
    private val grey = colours.grey()
    private val black = Palette(ByteArray(3 * 256))

    fun toBlack(): Sequence<Palette> = colours.towards(grey, MANY, SHORT) + colours.towards(black, MANY, LONG, grey)

    fun fromBlack(): Sequence<Palette> = sequence {
        var last = colours
        for (step in colours.towards(grey, FEW, LONG, black)) yield(step.also { last = it })
        yieldAll(last.towards(colours, MANY, SHORT, grey))
    }

    /** All others stay as in this one. The last step is one short of [to]. */
    private fun Palette.towards(to: Palette, ground: IntRange, steps: Int, from: Palette = this): Sequence<Palette> =
        (0 until steps).asSequence().map { n -> with(ground, from, to, n, steps).with(LINES, from, to, n, steps) }

    companion object {
        /** At which a colour is its value by 4. */
        const val BRIGHTNESS = 0x100
        private const val SHORT = 32
        private const val LONG = 64
        private val FEW = 0..0x3F
        private val MANY = 0..0x40
        private val LINES = 0x90..0xCF
    }
}
