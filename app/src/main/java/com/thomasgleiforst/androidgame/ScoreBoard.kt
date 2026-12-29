package com.thomasgleiforst.androidgame

import androidx.compose.ui.graphics.toArgb
import com.thomasgleiforst.androidgame.boomtown.BoomtownState
import com.thomasgleiforst.androidgame.common.HighScores
import com.thomasgleiforst.androidgame.common.ScoreEntry
import com.thomasgleiforst.androidgame.common.ScoreText
import com.thomasgleiforst.androidgame.hillrider.Garage
import com.thomasgleiforst.androidgame.hillrider.HillMap
import com.thomasgleiforst.androidgame.wordvault.WordVaultState

/** Collects every game's best scores, including the extra ones some games keep. */
class ScoreBoard(private val scores: HighScores, private val garage: Garage) {

    fun entry(game: Game): ScoreEntry =
        ScoreEntry(game.title, top(game), game.scoreLabel, game.accent.toArgb(), details(game))

    /** The best to lead with: for Word Vault, the better of its two modes. */
    private fun top(game: Game): Int =
        if (game == Game.WORD_VAULT) maxOf(scores.best(game.name), scores.best(WordVaultState.TIMED_BEST_KEY)) else scores.best(game.name)

    fun all(): List<ScoreEntry> = Game.entries.map(::entry)

    private fun details(game: Game): List<String> = when (game) {
        Game.HILL_RIDER -> {
            // Only worth listing once more than one map has a best.
            val maps = HillMap.entries.filter { garage.mapBest(it) > 0 }
            if (maps.size < 2) emptyList()
            else listOf(maps.joinToString("  ·  ") { "${it.title} ${ScoreText.value(garage.mapBest(it), game.scoreLabel)}" })
        }
        Game.OVERFLOW -> {
            val zen = scores.best(OVERFLOW_ZEN_KEY)
            if (zen > 0) listOf("Zen: ${ScoreText.value(zen, game.scoreLabel)}") else emptyList()
        }
        Game.LUMEN -> {
            val solved = scores.best(LUMEN_ZEN_KEY)
            if (solved > 0) listOf("Zen: $solved boards solved") else emptyList()
        }
        Game.WORD_VAULT -> {
            listOf("Timed" to scores.best(WordVaultState.TIMED_BEST_KEY), "Zen" to scores.best(game.name))
                .filter { it.second > 0 }
                .map { (mode, best) -> "$mode: ${ScoreText.value(best, game.scoreLabel)}" }
        }
        Game.BOOMTOWN -> {
            val perLength = BoomtownState.ROUND_CHOICES.filter { scores.best(BoomtownState.bestKey(it)) > 0 }
                .map { "${BoomtownState.roundsLabel(it)}: ${ScoreText.value(scores.best(BoomtownState.bestKey(it)), game.scoreLabel)}" }
            val wins = scores.best(BoomtownState.WINS_KEY)
            perLength + if (wins > 0) listOf("Wins: $wins") else emptyList()
        }
        else -> emptyList()
    }

    private companion object {
        /** Where Overflow's Zen mode keeps its own best (OverflowState.ZEN_BEST_KEY). */
        const val OVERFLOW_ZEN_KEY = "OVERFLOW_ZEN"
        /** Where Lumen counts every board solved in Zen mode (LumenState.ZEN_SOLVED_KEY). */
        const val LUMEN_ZEN_KEY = "LUMEN_ZEN"
    }
}
