package com.thomasgleiforst.androidgame.home

import com.thomasgleiforst.androidgame.Game

/** One thing that's new. With a [game], its title shows in that game's colour. */
data class NewsItem(val title: String, val text: String, val game: Game? = null)

/** What one major update brought. [id] goes up by one each time and is never reused. */
data class Release(val id: Int, val items: List<NewsItem>)

/**
 * The "What's new" pop-up on the home page. Each release shows once, and someone who skipped
 * some updates sees them together. Only add one for a major update, such as a new game or a big
 * change to one: small fixes don't need a pop-up. Newest first.
 */
object ReleaseNotes {
    val all = listOf(
        Release(
            2,
            listOf(
                NewsItem(
                    "New game: Shortcut",
                    "Drivers wear tracks over the grass wherever they want to go. Pave the right ones to keep the town moving.",
                    Game.SHORTCUT,
                ),
            ),
        ),
        Release(
            1,
            listOf(
                NewsItem(
                    "New game: Snug",
                    "Fit pieces onto the board to fill rows and columns. Clear gems to earn spins for awkward pieces.",
                    Game.SNUG,
                ),
                NewsItem(
                    "New game: Ricochet",
                    "Aim a stream of balls and break the numbered bricks before they reach you.",
                    Game.RICOCHET,
                ),
                NewsItem(
                    "Word Vault: race the clock",
                    "Every word you crack wins time. Words now grow a letter every ten vaults.",
                    Game.WORD_VAULT_TIMED,
                ),
                NewsItem(
                    "New main menu",
                    "Games are grouped by type. The Zen versions are now games of their own.",
                ),
            ),
        ),
    )
}
