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
        "LUMEN" to "CgkIl7z62rkSEAIQBg",
        "RICOCHET" to "CgkIl7z62rkSEAIQEA",
        "BOOMTOWN_10" to "CgkIl7z62rkSEAIQBw",
        "BOOMTOWN_15" to "CgkIl7z62rkSEAIQCA",
        "BOOMTOWN_20" to "CgkIl7z62rkSEAIQCQ",
        "LUCKY_21" to "CgkIl7z62rkSEAIQCg",
        "WORD_VAULT" to "CgkIl7z62rkSEAIQCw",
        // Paste its ID here once the leaderboards action has created it, which only works from main.
        "WORD_VAULT_TIMED" to "",
        "WORD_ALCHEMY" to "CgkIl7z62rkSEAIQDA",
        "SNUG" to "CgkIl7z62rkSEAIQEQ",
        "DODGE" to "CgkIl7z62rkSEAIQDQ",
    )

    /** The leaderboards that exist on Google Play. */
    val live: Map<String, String> = ids.filterValues { it.isNotEmpty() }

    /** [game]'s leaderboard ID, or null if it has none or several (one per length in Boomtown, one per mode in Word Vault). */
    fun idFor(game: Game): String? =
        live.filterKeys { it == game.name || it.startsWith(game.name + "_") }.values.singleOrNull()
}
