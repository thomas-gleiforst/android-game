package com.thomasgleiforst.androidgame.common

/**
 * A game whose progress can be paused and written to a compact text save.
 * Implementations stay free of Android types so they can be unit tested.
 */
interface SavableGame {
    val isGameOver: Boolean
    /** True once the player has done something worth resuming. */
    val hasProgress: Boolean
    /** Whether the menu marks this game with "Resume". */
    val offerResume: Boolean get() = hasProgress && !isGameOver
    /** While true, update() does nothing. */
    var paused: Boolean
    fun reset()
    fun save(out: SaveWriter)
    /** Restores from [input]. May throw on a corrupt or outdated save. */
    fun load(input: SaveReader)

    fun saveToString(): String = SaveWriter().also { save(it) }.toString()

    /** Loads [data], falling back to a fresh game if it can't be read. */
    fun loadFromString(data: String): Boolean = try {
        load(SaveReader(data))
        true
    } catch (e: Exception) {
        reset()
        false
    }
}

/** Writes values as space-separated tokens. */
class SaveWriter {
    private val sb = StringBuilder()
    private fun token(t: String) = apply { if (sb.isNotEmpty()) sb.append(' '); sb.append(t) }
    fun int(v: Int) = token(v.toString())
    fun float(v: Float) = token(v.toString())
    fun bool(v: Boolean) = token(if (v) "1" else "0")
    override fun toString() = sb.toString()
}

class SaveReader(data: String) {
    private val tokens = data.trim().split(' ').filter { it.isNotEmpty() }.iterator()
    private fun next(): String = if (tokens.hasNext()) tokens.next() else throw IllegalStateException("Save ended early")
    fun int(): Int = next().toInt()
    fun float(): Float = next().toFloat()
    fun bool(): Boolean = next() == "1"
}
