package dev.pelotasplus.historyline.flow

/** The files that the game writes, such as "00.HI" and "05.DAT". The case of a name does not matter. */
interface Storage {
    fun read(name: String): ByteArray?

    /** [onDone] gets true once the file is stored for good, and false if nothing has changed. */
    fun write(name: String, bytes: ByteArray, onDone: (Boolean) -> Unit)
}

/** Forgets everything with the program. */
class MemoryStorage : Storage {
    private val files = mutableMapOf<String, ByteArray>()

    override fun read(name: String): ByteArray? = files[name.uppercase()]

    override fun write(name: String, bytes: ByteArray, onDone: (Boolean) -> Unit) {
        files[name.uppercase()] = bytes
        onDone(true)
    }
}

/** Waits for the answer. */
internal suspend fun Scene.write(storage: Storage, name: String, bytes: ByteArray): Boolean {
    var answer: Boolean? = null
    storage.write(name, bytes) { answer = it }
    while (true) answer?.let { return it } ?: retraces(1)
}

internal fun listName(level: Int): String = "${level.toString().padStart(2, '0')}.HI"
internal fun saveName(number: Int): String = "${number.toString().padStart(2, '0')}.DAT"
