package com.thomasgleiforst.androidgame

import com.thomasgleiforst.androidgame.common.KeyValueStore

/**
 * How long each game has been open on this device, and in what order they were last opened, for
 * the main menu's shortcuts. It stays on the device: it isn't part of cloud saves or exports.
 */
class PlayStats(private val store: KeyValueStore, private val clockMs: () -> Long) {
    private var current: Game? = null
    /** When the time still to be counted started, or null while the app is in the background. */
    private var since: Long? = null

    /** [game] was opened. */
    fun start(game: Game) {
        if (game == current) return resume()
        leave()
        current = game
        since = clockMs()
        store.putInt("order_${game.name}", Game.entries.maxOf(::order) + 1)
    }

    /** The app went to the background. */
    fun pause() {
        val game = current ?: return
        val from = since ?: return
        store.putInt("seconds_${game.name}", seconds(game) + ((clockMs() - from) / 1000).toInt().coerceAtLeast(0))
        since = null
    }

    /** The app came back. */
    fun resume() {
        if (current != null && since == null) since = clockMs()
    }

    /** The open game was closed. */
    fun leave() {
        pause()
        current = null
    }

    fun seconds(game: Game) = store.getInt("seconds_${game.name}", 0)

    /** Higher for games opened more recently, 0 for never. */
    fun order(game: Game) = store.getInt("order_${game.name}", 0)

    fun lastPlayed(): Game? = Game.entries.maxBy(::order).takeIf { order(it) > 0 }

    fun mostPlayed(): Game? = Game.entries.maxBy(::seconds).takeIf { seconds(it) > 0 }

    companion object {
        /** "2 h 5 min", "12 min" or "under a minute". */
        fun timeText(seconds: Int): String {
            val minutes = seconds / 60
            return when {
                minutes < 1 -> "under a minute"
                minutes < 60 -> "$minutes min"
                minutes % 60 == 0 -> "${minutes / 60} h"
                else -> "${minutes / 60} h ${minutes % 60} min"
            }
        }
    }
}
