package com.thomasgleiforst.androidgame.play

import com.thomasgleiforst.androidgame.Game

/**
 * The Google Play leaderboards. Keys are high-score keys, and match docs/play-store/leaderboards.json,
 * which the "Upload to Google Play" workflow's leaderboards action creates them from. That action
 * prints the IDs to paste here. A leaderboard with no ID yet isn't offered.
 */
object Leaderboards {
    val ids = mapOf(
        "HILL_RIDER" to "",
        "DROP_MERGE" to "",
        "TINY_TOWERS" to "",
        "CASCADE" to "",
        "OVERFLOW" to "",
        "LUMEN" to "",
        "BOOMTOWN_10" to "",
        "BOOMTOWN_15" to "",
        "BOOMTOWN_20" to "",
        "LUCKY_21" to "",
        "WORD_VAULT" to "",
        "WORD_ALCHEMY" to "",
        "DODGE" to "",
    )

    /** The leaderboards that exist on Google Play. */
    val live: Map<String, String> = ids.filterValues { it.isNotEmpty() }

    /** [game]'s leaderboard ID, or null if it has none or several (Boomtown has one per length). */
    fun idFor(game: Game): String? = live[game.name]
}
