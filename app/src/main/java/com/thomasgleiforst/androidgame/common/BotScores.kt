package com.thomasgleiforst.androidgame.common

/**
 * Scores to beat: each game's test bot, best of 10 games (BotScoresTest prints this table).
 * Keys are the high-score keys: the Game name, or Boomtown's per-length key.
 * When a game's rules or balance change, run BotScoresTest and paste its table here.
 */
object BotScores {
    private val scores = mapOf(
        "HILL_RIDER" to 708,
        "DROP_MERGE" to 26852,
        "TINY_TOWERS" to 43,
        "CASCADE" to 95541,
        "OVERFLOW" to 118890,
        "LUMEN" to 3900,
        "RICOCHET" to 7220,
        "BOOMTOWN_10" to 1940,
        "BOOMTOWN_15" to 2925,
        "BOOMTOWN_20" to 3766,
        "LUCKY_21" to 8059,
        "WORD_VAULT" to 8900,
        "WORD_VAULT_TIMED" to 3275,
        "WORD_ALCHEMY" to 2325,
        "SNUG" to 118350,
        "TOLL_BRIDGE" to 32220,
        "DODGE" to 110,
    )

    /** Boomtown's headline best is its top over every length, so its bot score is too. */
    private val boomtownTop = scores.filterKeys { it.startsWith("BOOMTOWN_") }.values.max()

    /** The bot's best for [key], or 0 if no bot plays that mode (Zen, Boomtown endless). */
    fun of(key: String): Int = if (key == "BOOMTOWN") boomtownTop else scores[key] ?: 0

    fun has(key: String) = of(key) > 0

    fun beaten(key: String, score: Int) = has(key) && score > of(key)

    private fun plain(n: Int) = "%,d".format(n)

    /** For a score bar: "Bot 8,059", or "Bot beaten!" once [score] passes it. Empty with no bot. */
    fun bar(key: String, score: Int, format: (Int) -> String = ::plain): String = when {
        !has(key) -> ""
        beaten(key, score) -> "Bot beaten!"
        else -> "Bot ${format(of(key))}"
    }

    /** For the end of a run: whether [score] beat the bot. Empty with no bot. */
    fun verdict(key: String, score: Int, format: (Int) -> String = ::plain): String = when {
        !has(key) -> ""
        beaten(key, score) -> "You beat the bot's ${format(of(key))}!"
        else -> "Bot's best: ${format(of(key))}. Beat it next time!"
    }

    /** [verdict] on a line of its own, to add under a game-over message. */
    fun verdictLine(key: String, score: Int, format: (Int) -> String = ::plain): String =
        verdict(key, score, format).let { if (it.isEmpty()) "" else "\n$it" }

    /** For the menu: "Bot: 8,059 pts", marked once your [best] has beaten it. */
    fun menuLine(key: String, best: Int, unit: String): String = when {
        !has(key) -> ""
        beaten(key, best) -> "Bot: ${plain(of(key))} $unit  ·  beaten ✓"
        else -> "Bot: ${plain(of(key))} $unit  ·  beat it!"
    }
}
