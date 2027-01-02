package com.thomasgleiforst.androidgame

import androidx.compose.ui.graphics.Color
import java.time.LocalDate

/**
 * Every game, in menu order. Names are the keys of high scores, saved runs and tutorials, so they
 * can't change: that's why Word Vault's Zen version, the older of the two, is plain WORD_VAULT.
 */
enum class Game(
    val title: String,
    val blurb: String,
    val scoreLabel: String,
    val accent: Color,
    val category: Category,
    /** When it joined the app: the menu shows it under "New" for a while. */
    val added: LocalDate,
) {
    HILL_RIDER(
        "Hill Rider",
        "Physics driving over endless hills. Collect coins, unlock parts and build your own car on a grid.",
        "m", Color(0xFF66BB6A), Category.ARCADE, LocalDate.of(2026, 11, 27),
    ),
    DROP_MERGE(
        "Drop & Merge",
        "Drop numbered tiles into columns. Matching neighbours merge and can chain. Don't fill the board.",
        "pts", Color(0xFF42A5F5), Category.PUZZLE, LocalDate.of(2026, 11, 27),
    ),
    TINY_TOWERS(
        "Tiny Towers",
        "Six towers with upgrade paths against tanks, splitters, healers and bosses. Merge maxed towers into starred giants.",
        "waves", Color(0xFFFFA726), Category.ARCADE, LocalDate.of(2026, 11, 27),
    ),
    CASCADE(
        "Cascade",
        "Falling blocks with colours. Clear full rows or groups of 6 matching blocks. Pieces stay stuck together, so only what loses its support falls, and it can set off chain reactions.",
        "pts", Color(0xFFAB47BC), Category.ARCADE, LocalDate.of(2026, 12, 2),
    ),
    OVERFLOW(
        "Overflow",
        "Colour sorting against a dripping pipe. Pour to fill tubes with one colour, and never let a drip land in a full tube.",
        "pts", Color(0xFF26C6DA), Category.PUZZLE, LocalDate.of(2026, 12, 2),
    ),
    OVERFLOW_ZEN(
        "Overflow Zen",
        "Overflow with no lives and no speed-up. It only ends when a drip finds every tube full.",
        "pts", Color(0xFF80DEEA), Category.PUZZLE, LocalDate.of(2026, 12, 2),
    ),
    LUMEN(
        "Lumen",
        "Turn mirrors to steer a laser through every crystal, and keep it off the mines. Solve boards fast to win more time.",
        "pts", Color(0xFFFFCA28), Category.PUZZLE, LocalDate.of(2026, 12, 7),
    ),
    LUMEN_ZEN(
        "Lumen Zen",
        "Lumen with no clock, no end and free skips. Every board you solve adds to your total.",
        "boards solved", Color(0xFFFFE082), Category.PUZZLE, LocalDate.of(2026, 12, 7),
    ),
    RICOCHET(
        "Ricochet",
        "Aim a stream of balls and let them bounce through numbered bricks. Collect more balls, set off bombs and lasers, and break the bricks before they reach you.",
        "pts", Color(0xFFFF8A65), Category.ARCADE, LocalDate.of(2026, 12, 28),
    ),
    BOOMTOWN(
        "Boomtown",
        "Buy up a little town against 1 to 3 AI rivals. Charge rent, build up your lots, steer your dice, and haggle for the lots you need. Play 10, 15 or 20 rounds, or endlessly until one player is left.",
        "net worth", Color(0xFFF06292), Category.BOARD, LocalDate.of(2026, 12, 15),
    ),
    LUCKY_21(
        "Lucky 21",
        "A card game for one. Deal each card into one of four lanes and hit exactly 21 to clear it. Hold a card for later, chain clears for a bigger multiplier, and don't go bust. Later decks put a clock on every card.",
        "pts", Color(0xFF26A69A), Category.BOARD, LocalDate.of(2026, 12, 18),
    ),
    WORD_VAULT_TIMED(
        "Word Vault",
        "Crack secret words against the clock, one vault after another. They grow a letter every ten vaults. Coloured letters show what's right and what's close, and every crack wins time.",
        "pts", Color(0xFFE0B354), Category.WORD, LocalDate.of(2026, 12, 17),
    ),
    WORD_VAULT(
        "Word Vault Zen",
        "Word Vault without the clock. Think as long as you like, but look after your three keys.",
        "pts", Color(0xFFEBCF94), Category.WORD, LocalDate.of(2026, 12, 17),
    ),
    WORD_ALCHEMY(
        "Word Alchemy",
        "Turn one word into another, one real word at a time: change, add or drop a letter, or shuffle them all. Every word costs a drop of elixir, and short, clever chains pour it back.",
        "pts", Color(0xFFB388FF), Category.WORD, LocalDate.of(2026, 12, 18),
    ),
    SNUG(
        "Snug",
        "Fit pieces onto the board to fill rows and columns. Every deal can be placed if you find the order. Clear gems to earn spins, and spend them turning awkward pieces.",
        "pts", Color(0xFF4FC3F7), Category.PUZZLE, LocalDate.of(2026, 12, 28),
    ),
    UNDERLINE(
        "Underline",
        "Plan a metro by night and watch the rush by day. You can see who travels tomorrow, so lay your lines to match, boost trains when it gets tight and pick an upgrade each evening.",
        "pts", Color(0xFFFF6F7D), Category.PUZZLE, LocalDate.of(2027, 1, 2),
    ),
    DODGE(
        "Dodge",
        "Drag to dodge falling blocks. They keep getting faster.",
        "s", Color(0xFFEF5350), Category.ARCADE, LocalDate.of(2026, 11, 27),
    );

    /** The same game in its other version, Zen or not, for games that have both. */
    val twin: Game?
        get() = when (this) {
            OVERFLOW -> OVERFLOW_ZEN
            OVERFLOW_ZEN -> OVERFLOW
            LUMEN -> LUMEN_ZEN
            LUMEN_ZEN -> LUMEN
            WORD_VAULT -> WORD_VAULT_TIMED
            WORD_VAULT_TIMED -> WORD_VAULT
            else -> null
        }

    companion object {
        /** The game a high-score key belongs to. Extra bests start with their game's name, like "BOOMTOWN_10". */
        fun ofScore(key: String): Game? =
            entries.firstOrNull { it.name == key } ?: entries.firstOrNull { key.startsWith(it.name + "_") }
    }
}
