package dev.pelotasplus.historyline.data

/** The pieces of memory that the original saves, in their order. */
internal enum class Block(val length: Int) {
    MAP_0(0x1806), MAP_1(0x1806), ORDERS_0(0xF2), ORDERS_1(0xF2), WORK_0(0x82), WORK_1(0x82), PALETTE(0x320), FLAGS(0x8F),
    VIEW_0(0x31), VIEW_1(0x31), SIZE(6), MARKS(0x1104), FACTORIES(280), DEPOTS(280), HEADQUARTERS(56), CARGOS(1960),
    UNITS(6266), TYPES(3519), ATTACKS(2169), MOVES(2169), THOUGHTS(24), COMMANDS(146), BUTTONS(64), RAW(4);

    /** In the file. */
    val start: Int by lazy { SavedGame.HEADER + entries.take(ordinal).sumOf { it.length } }
}

/** A file such as 05.DAT, see SAVED GAMES in historyline.chani. */
internal class SavedGame private constructor(val bytes: ByteArray) {
    val header get() = Bytes(bytes)
    fun block(block: Block) = Bytes(bytes, block.start)

    fun put(at: Int, data: ByteArray) {
        data.copyInto(bytes, at)
    }

    fun put(block: Block, offset: Int, vararg values: Int) {
        require(offset + values.size <= block.length)
        for ((n, value) in values.withIndex()) bytes[block.start + offset + n] = value.toByte()
    }

    fun putWord(block: Block, offset: Int, value: Int) = put(block, offset, value, value shr 8)

    companion object {
        const val HEADER = 0x1B
        private val size = HEADER + Block.entries.sumOf { it.length }
        private const val KIND = 7

        /** Null if it cannot be one. */
        fun from(bytes: ByteArray?): SavedGame? =
            bytes?.takeIf { it.size == size && it[0].toInt() == 0 && it[1].toInt() == KIND }?.let { SavedGame(it.copyOf()) }

        fun empty() = SavedGame(ByteArray(size).also { it[1] = KIND.toByte() })
    }
}
