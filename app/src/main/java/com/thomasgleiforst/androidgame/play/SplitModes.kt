package com.thomasgleiforst.androidgame.play

import com.thomasgleiforst.androidgame.common.SavableGame
import com.thomasgleiforst.androidgame.lumen.LumenState
import com.thomasgleiforst.androidgame.overflow.OverflowState
import com.thomasgleiforst.androidgame.wordvault.WordBank
import com.thomasgleiforst.androidgame.wordvault.WordVaultState

/**
 * Zen used to be a mode inside a game, sharing its one saved run. Each version is its own game
 * now, so a run saved by an older app (on this device, in the cloud or in a file) may be in the
 * other version's place.
 */
object SplitModes {
    /** Where runs used to be shared, and where the version that has moved out keeps its own. */
    val MOVED = mapOf("OVERFLOW" to "OVERFLOW_ZEN", "LUMEN" to "LUMEN_ZEN", "WORD_VAULT" to "WORD_VAULT_TIMED")

    /** [runs] with each run under the version it belongs to. A run already there stays. */
    fun fix(runs: Map<String, String>): Map<String, String> {
        val out = runs.toMutableMap()
        for ((from, to) in MOVED) {
            val run = runs[from] ?: continue
            if (!movedOut(from, run)) continue
            out.remove(from)
            out.putIfAbsent(to, run)
        }
        return out
    }

    private fun movedOut(game: String, run: String): Boolean {
        fun <T : SavableGame> check(state: T, moved: (T) -> Boolean) = state.loadFromString(run) && moved(state)
        return when (game) {
            "OVERFLOW" -> check(OverflowState()) { it.zen }
            "LUMEN" -> check(LumenState()) { it.zen }
            else -> check(WordVaultState(WordBank(emptyList(), emptyList()))) { it.timed }
        }
    }
}
