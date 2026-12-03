package com.thomasgleiforst.androidgame.common

import java.util.Locale

/**
 * One game's best score, ready to share. [details] are extra bests shown under the main one,
 * such as Hill Rider's best per map. [accent] is an ARGB colour for the score card.
 */
data class ScoreEntry(
    val title: String,
    val best: Int,
    val unit: String,
    val accent: Int,
    val details: List<String> = emptyList(),
) {
    val played: Boolean get() = best > 0 || details.isNotEmpty()
}

/** The plain-text versions of shared scores, for messages and the clipboard. */
object ScoreText {
    const val APP = "Game Lab"

    fun value(best: Int, unit: String, locale: Locale = Locale.getDefault()): String =
        String.format(locale, "%,d", best) + " " + unit

    /** "My best in Game Lab's Overflow: 4,210 pts", plus any detail lines. */
    fun forGame(entry: ScoreEntry, locale: Locale = Locale.getDefault()): String = buildString {
        if (!entry.played) {
            append("I haven't set a best in $APP's ${entry.title} yet. Your turn first?")
            return@buildString
        }
        append("My best in $APP's ${entry.title}: ${value(entry.best, entry.unit, locale)}")
        entry.details.forEach { append("\n").append(it) }
    }

    /** Every played game's best, then the ones not tried yet. */
    fun overall(entries: List<ScoreEntry>, locale: Locale = Locale.getDefault()): String = buildString {
        append("My $APP best scores\n")
        val played = entries.filter { it.played }
        if (played.isEmpty()) append("\nNothing yet. Time to play!")
        played.forEach { e ->
            append("\n${e.title}: ${value(e.best, e.unit, locale)}")
            e.details.forEach { append("\n  ").append(it) }
        }
        val untried = entries.filterNot { it.played }
        if (played.isNotEmpty() && untried.isNotEmpty()) {
            append("\n\nNot tried yet: ").append(untried.joinToString { it.title })
        }
    }
}
