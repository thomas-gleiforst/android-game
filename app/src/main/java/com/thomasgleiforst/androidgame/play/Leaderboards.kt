package com.thomasgleiforst.androidgame.play

import com.thomasgleiforst.androidgame.Game

/**
 * The Google Play leaderboards. Keys are high-score keys, and match docs/play-store/leaderboards.json,
 * which the "Upload to Google Play" workflow's leaderboards action creates them from. That action
 * prints the IDs to paste here. A leaderboard with no ID yet isn't offered.
 */
object Leaderboards {
    val ids = mapOf(
        "HILL_RIDER" to "CgkIl7z62rkSEAIQAQ",
        "DROP_MERGE" to "CgkIl7z62rkSEAIQAg",
        "TINY_TOWERS" to "CgkIl7z62rkSEAIQAw",
        "CASCADE" to "CgkIl7z62rkSEAIQBA",
        "OVERFLOW" to "CgkIl7z62rkSEAIQBQ",
        "OVERFLOW_ZEN" to "CgkIl7z62rkSEAIQEw",
        "LUMEN" to "CgkIl7z62rkSEAIQBg",
        "LUMEN_ZEN" to "CgkIl7z62rkSEAIQFA",
        "RICOCHET" to "CgkIl7z62rkSEAIQEA",
        "BOOMTOWN_10" to "CgkIl7z62rkSEAIQBw",
        "BOOMTOWN_15" to "CgkIl7z62rkSEAIQCA",
        "BOOMTOWN_20" to "CgkIl7z62rkSEAIQCQ",
        "LUCKY_21" to "CgkIl7z62rkSEAIQCg",
        "WORD_VAULT" to "CgkIl7z62rkSEAIQCw",
        "WORD_VAULT_TIMED" to "CgkIl7z62rkSEAIQEg",
        "WORD_ALCHEMY" to "CgkIl7z62rkSEAIQDA",
        "SNUG" to "CgkIl7z62rkSEAIQEQ",
        "UNDERLINE" to "", // Created once this is on main.
        "DODGE" to "CgkIl7z62rkSEAIQDQ",
    )

    /** The leaderboards that exist on Google Play. */
    val live: Map<String, String> = ids.filterValues { it.isNotEmpty() }

    /** [game]'s leaderboard ID, or null if it has none or several (Boomtown has one per length). */
    fun idFor(game: Game): String? =
        live[game.name] ?: live.filterKeys { Game.ofScore(it) == game }.values.singleOrNull()
}
