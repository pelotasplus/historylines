package dev.pelotasplus.historyline.flow

internal interface BattleInput {
    /** Read and cleared by the battle. */
    fun pad(player: Int): Controls.Record

    /** The scan code of the last key, 0 for none. */
    fun takeKey(): Int

    /** To the question whether to end the battle; null as long as there is none. */
    fun answer(): Boolean?

    /** To the question for the number of a saved game: 0 to 9, or -1 to go back; null as long as there is none. */
    fun digit(): Int?

    /** Whether fire or a key was pressed; it stays so until somebody takes it. */
    val isPressed: Boolean

    /** Whether a key waits to be taken; fire does not count. */
    val hasKey: Boolean
    fun takePress(): Boolean
    fun forgetFire()

    /** Whether the keyboard was lost since the last call: what was held then has not been let go by the player. */
    fun takeLoss(): Boolean
    fun mouse(player: Int?, speed: Int)
}
