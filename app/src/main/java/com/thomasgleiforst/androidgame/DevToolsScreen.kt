package com.thomasgleiforst.androidgame

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.thomasgleiforst.androidgame.common.GameLog
import com.thomasgleiforst.androidgame.common.rememberHighScores
import com.thomasgleiforst.androidgame.hillrider.Garage
import com.thomasgleiforst.androidgame.hillrider.HillMap
import com.thomasgleiforst.androidgame.hillrider.Part
import com.thomasgleiforst.androidgame.boomtown.BoomtownState
import com.thomasgleiforst.androidgame.home.HomePopup
import com.thomasgleiforst.androidgame.home.HomePopups
import com.thomasgleiforst.androidgame.home.ReleaseNotes
import com.thomasgleiforst.androidgame.lumen.LumenState
import com.thomasgleiforst.androidgame.overflow.OverflowState
import com.thomasgleiforst.androidgame.wordvault.WordVaultState

/**
 * Debug builds only: puts scores and Hill Rider progress back so they can be played and
 * tested again. Every button acts straight away, and its effect shows on the line above it.
 */
@Composable
fun DevToolsScreen(garage: Garage, sessions: GameSessions, popups: HomePopups, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val scores = rememberHighScores()
    // Stored values aren't Compose state, so bump this after every change to redraw.
    var changes by remember { mutableIntStateOf(0) }
    fun act(what: String, block: () -> Unit): () -> Unit = {
        block()
        GameLog.log("Dev tools: $what")
        changes++
    }

    Box(
        Modifier.fillMaxSize().background(Color(0xFF101418)).safeDrawingPadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            Modifier.widthIn(max = 560.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            check(changes >= 0) // Read so the whole screen redraws after a change.
            Text("Dev tools", color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.Bold)
            Text("Only in development builds. Changes apply right away and can't be undone.", color = Color(0xFFB0BEC5))
            DevButtons { DevButton("Back to menu", onBack) }

            Section("Home page pop-ups") {
                Line("Opens one now, whether or not it's due. Google Play can't be set up in this build.")
                DevButtons {
                    DevButton("What's new") {
                        popups.preview(HomePopup.WhatsNew(ReleaseNotes.all.flatMap { it.items }))
                        onBack()
                    }
                    DevButton("Google Play") {
                        popups.preview(HomePopup.PlayGames)
                        onBack()
                    }
                }
            }

            Section("Best scores") {
                Game.entries.forEach { game ->
                    ScoreRow(game.title, scores.best(game.name), game.scoreLabel) {
                        act("reset ${game.title} best") { scores.reset(game.name) }()
                    }
                }
                ScoreRow("Overflow Zen", scores.best(OverflowState.ZEN_BEST_KEY), Game.OVERFLOW.scoreLabel) {
                    act("reset Overflow Zen best") { scores.reset(OverflowState.ZEN_BEST_KEY) }()
                }
                ScoreRow("Lumen Zen", scores.best(LumenState.ZEN_SOLVED_KEY), "boards solved") {
                    act("reset Lumen Zen count") { scores.reset(LumenState.ZEN_SOLVED_KEY) }()
                }
                ScoreRow("Word Vault Timed", scores.best(WordVaultState.TIMED_BEST_KEY), Game.WORD_VAULT.scoreLabel) {
                    act("reset Word Vault Timed best") { scores.reset(WordVaultState.TIMED_BEST_KEY) }()
                }
                ScoreRow("Boomtown wins", scores.best(BoomtownState.WINS_KEY), "wins") {
                    act("reset Boomtown wins") { scores.reset(BoomtownState.WINS_KEY) }()
                }
                BoomtownState.ROUND_CHOICES.forEach { r ->
                    val key = BoomtownState.bestKey(r)
                    ScoreRow("Boomtown ${BoomtownState.roundsLabel(r).lowercase()}", scores.best(key), Game.BOOMTOWN.scoreLabel) {
                        act("reset Boomtown $key best") { scores.reset(key) }()
                    }
                }
                DevButtons {
                    DevButton("Reset all best scores", act("reset all best scores") {
                        Game.entries.forEach { scores.reset(it.name) }
                        scores.reset(OverflowState.ZEN_BEST_KEY)
                        scores.reset(LumenState.ZEN_SOLVED_KEY)
                        scores.reset(WordVaultState.TIMED_BEST_KEY)
                        scores.reset(BoomtownState.WINS_KEY)
                        BoomtownState.ROUND_CHOICES.forEach { scores.reset(BoomtownState.bestKey(it)) }
                    })
                }
            }

            Section("Hill Rider money") {
                Line("Coins on ${garage.map.title} (the map you're on): ${garage.coins}")
                DevButtons {
                    DevButton("Set to 0", act("coins to 0") { garage.setCoins(0) })
                    DevButton("+100", act("+100 coins") { garage.addCoins(100) })
                    DevButton("+1,000", act("+1000 coins") { garage.addCoins(1_000) })
                    DevButton("+10,000", act("+10000 coins") { garage.addCoins(10_000) })
                }
            }

            Section("Hill Rider maps") {
                HillMap.ORDER.forEach { m ->
                    val state = if (garage.unlocked(m)) "open" else "locked"
                    val parts = Part.entries.count { it.price > 0 && garage.owns(it, m) }
                    Line("${m.title}: $state, ${garage.coinsOn(m)} coins, best ${garage.mapBest(m)} m, $parts parts bought, build limit ${garage.buildLimitOn(m)}")
                    DevButtons {
                        DevButton("Reset bests", act("reset ${m.title} bests") { garage.resetBests(m) })
                        DevButton("Reset parts and limit", act("reset ${m.title} parts") { garage.resetParts(m) })
                    }
                }
                DevButtons {
                    DevButton("Lock maps again", act("lock maps") { garage.lockMaps() })
                    DevButton("Reset all map bests", act("reset all map bests") { HillMap.entries.forEach(garage::resetBests) })
                }
            }

            Section("Runs in progress") {
                val running = Game.entries.filter(sessions::inProgress)
                if (running.isEmpty()) Line("None saved.")
                running.forEach { game ->
                    Line(game.title)
                    DevButtons { DevButton("Throw away this run", act("discard ${game.title} run") { sessions.discard(game) }) }
                }
            }
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF1C2329)), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            content()
        }
    }
}

@Composable
private fun Line(text: String) = Text(text, color = Color(0xFFCFD8DC), fontSize = 15.sp)

@Composable
private fun ScoreRow(title: String, best: Int, label: String, onReset: () -> Unit) {
    Line("$title: " + if (best > 0) "$best $label" else "none")
    if (best > 0) DevButtons { DevButton("Reset", onReset) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DevButtons(content: @Composable () -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { content() }
}

@Composable
private fun DevButton(text: String, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)) {
        Text(text, color = Color.White, fontSize = 13.sp)
    }
}
