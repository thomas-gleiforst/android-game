package com.thomasgleiforst.androidgame.common

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

/** Best scores per game, stored on the device only. */
class HighScores(context: Context) {
    private val prefs = context.getSharedPreferences("high_scores", Context.MODE_PRIVATE)

    fun best(key: String): Int = prefs.getInt(key, 0)

    /** Records [score] if it beats the stored best. Returns the (possibly new) best. */
    fun submit(key: String, score: Int): Int {
        val best = best(key)
        if (score > best) {
            prefs.edit().putInt(key, score).apply()
            return score
        }
        return best
    }

    /** Forgets the best for [key]. For testing in debug builds. */
    fun reset(key: String) = prefs.edit().remove(key).apply()
}

@Composable
fun rememberHighScores(): HighScores {
    val context = LocalContext.current.applicationContext
    return remember { HighScores(context) }
}
