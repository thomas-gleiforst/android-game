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
        ScoreEntry(game.title, scores.best(game.name), game.scoreLabel, game.accent.toArgb(), details(game))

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
            val timed = scores.best(WordVaultState.TIMED_BEST_KEY)
            if (timed > 0) listOf("Timed: ${ScoreText.value(timed, game.scoreLabel)}") else emptyList()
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
