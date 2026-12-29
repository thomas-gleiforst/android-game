package com.thomasgleiforst.androidgame

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.thomasgleiforst.androidgame.boomtown.BoomtownState
import com.thomasgleiforst.androidgame.common.BotScores
import com.thomasgleiforst.androidgame.common.rememberHighScores
import com.thomasgleiforst.androidgame.hillrider.HillMap
import com.thomasgleiforst.androidgame.lumen.LumenState
import com.thomasgleiforst.androidgame.overflow.OverflowState
import com.thomasgleiforst.androidgame.play.Leaderboards
import com.thomasgleiforst.androidgame.wordvault.WordVaultState

enum class Game(val title: String, val blurb: String, val scoreLabel: String, val accent: Color) {
    HILL_RIDER(
        "Hill Rider",
        "Physics driving over endless hills. Collect coins, unlock parts and build your own car on a grid.",
        "m", Color(0xFF66BB6A),
    ),
    DROP_MERGE(
        "Drop & Merge",
        "Drop numbered tiles into columns. Matching neighbours merge and can chain. Don't fill the board.",
        "pts", Color(0xFF42A5F5),
    ),
    TINY_TOWERS(
        "Tiny Towers",
        "Six towers with upgrade paths against tanks, splitters, healers and bosses. Merge maxed towers into starred giants.",
        "waves", Color(0xFFFFA726),
    ),
    CASCADE(
        "Cascade",
        "Falling blocks with colours. Clear full rows or groups of 6 matching blocks. Pieces stay stuck together, so only what loses its support falls, and it can set off chain reactions.",
        "pts", Color(0xFFAB47BC),
    ),
    OVERFLOW(
        "Overflow",
        "Colour sorting against a dripping pipe. Pour to fill tubes with one colour, and never let a drip land in a full tube.",
        "pts", Color(0xFF26C6DA),
    ),
    LUMEN(
        "Lumen",
        "Turn mirrors to steer a laser through every crystal, and keep it off the mines. Solve boards fast to win more time, or relax in Zen.",
        "pts", Color(0xFFFFCA28),
    ),
    RICOCHET(
        "Ricochet",
        "Aim a stream of balls and let them bounce through numbered bricks. Collect more balls, set off bombs and lasers, and break the bricks before they reach you.",
        "pts", Color(0xFFFF8A65),
    ),
    BOOMTOWN(
        "Boomtown",
        "Buy up a little town against 1 to 3 AI rivals. Charge rent, build up your lots, steer your dice, and haggle for the lots you need. Play 10, 15 or 20 rounds, or endlessly until one player is left.",
        "net worth", Color(0xFFF06292),
    ),
    LUCKY_21(
        "Lucky 21",
        "A card game for one. Deal each card into one of four lanes and hit exactly 21 to clear it. Hold a card for later, chain clears for a bigger multiplier, and don't go bust. Later decks put a clock on every card.",
        "pts", Color(0xFF26A69A),
    ),
    WORD_VAULT(
        "Word Vault",
        "Crack secret words one vault after another. They grow a letter every ten vaults. Coloured letters show what's right and what's close. Race the clock in Timed, or take your time in Zen.",
        "pts", Color(0xFFE0B354),
    ),
    WORD_ALCHEMY(
        "Word Alchemy",
        "Turn one word into another, one real word at a time: change, add or drop a letter, or shuffle them all. Every word costs a drop of elixir, and short, clever chains pour it back.",
        "pts", Color(0xFFB388FF),
    ),
    SNUG(
        "Snug",
        "Fit pieces onto the board to fill rows and columns. Every deal can be placed if you find the order. Clear gems to earn spins, and spend them turning awkward pieces.",
        "pts", Color(0xFF4FC3F7),
    ),
    DODGE(
        "Dodge",
        "Drag to dodge falling blocks. They keep getting faster.",
        "s", Color(0xFFEF5350),
    ),
}

@Composable
fun MenuScreen(
    inProgress: (Game) -> Boolean,
    onPlay: (Game) -> Unit,
    onTutorial: (Game) -> Unit,
    onShareAll: () -> Unit,
    onReportBug: () -> Unit,
    /** Opens the cloud save and leaderboards settings; null hides it from the menu. */
    onPlayGames: (() -> Unit)? = null,
    /** Opens the leaderboards; null hides it from the menu. */
    onLeaderboards: (() -> Unit)? = null,
    /** Goes up when cloud save replaced saved progress, so the cards are drawn again. */
    refreshed: Int = 0,
    /** Opens the screen that exports and imports saves. */
    onSaves: () -> Unit,
    /** Opens the dev tools; null hides the button (release builds). */
    onDevTools: (() -> Unit)? = null,
) {
    val scores = rememberHighScores()
    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0xFF101418))
            .safeDrawingPadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // Test builds keep the old "Prototypes" heading; the Play build shows the app's name.
                Text(
                    if (BuildConfig.DEBUG) "Prototypes" else "Game Labs",
                    color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f),
                )
                MainMenuButton(
                    onLeaderboards = onLeaderboards,
                    onShareAll = onShareAll.takeIf { Game.entries.any { scores.best(it.name) > 0 } },
                    onPlayGames = onPlayGames,
                    onSaves = onSaves,
                    onReportBug = onReportBug,
                )
            }
            Text(if (BuildConfig.DEBUG) "Pick one to try. Everything runs offline." else "Pick a game. Everything runs offline.", color = Color(0xFFB0BEC5))
            Spacer(Modifier.height(4.dp))
            Game.entries.forEach { game ->
                Card(
                    onClick = { onPlay(game) },
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF1C2329)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(18.dp)) {
                        check(refreshed >= 0) // Stored bests aren't Compose state; this redraws the card.
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(game.title, color = game.accent, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                            if (inProgress(game)) {
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    "Resume",
                                    color = Color(0xFF101418),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier
                                        .background(game.accent, RoundedCornerShape(50))
                                        .padding(horizontal = 8.dp, vertical = 2.dp),
                                )
                            }
                            Spacer(Modifier.weight(1f))
                            TextButton(onClick = { onTutorial(game) }) {
                                Text("How to play", color = Color(0xFFCFD8DC), fontSize = 14.sp)
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(game.blurb, color = Color(0xFFCFD8DC))
                        if (game == Game.WORD_VAULT) {
                            // Timed is the default, so it comes first.
                            Spacer(Modifier.height(8.dp))
                            for ((mode, key) in listOf("Timed" to WordVaultState.TIMED_BEST_KEY, "Zen" to game.name)) {
                                val best = scores.best(key)
                                Text(
                                    (if (best > 0) "$mode best: $best ${game.scoreLabel}" else mode) + "  ·  " + BotScores.menuLine(key, best, game.scoreLabel),
                                    color = if (BotScores.beaten(key, best)) Color(0xFFA5D6A7) else Color(0xFF90A4AE), fontSize = 13.sp,
                                )
                            }
                        }
                        val best = scores.best(game.name)
                        if (best > 0 && game != Game.WORD_VAULT) {
                            Spacer(Modifier.height(8.dp))
                            Text("Best: $best ${game.scoreLabel}", color = Color(0xFF90A4AE), fontSize = 13.sp)
                        }
                        val bot = when (game) {
                            // The bot drove the starter car on the first map.
                            Game.HILL_RIDER -> "Bot: ${BotScores.of(game.name)} m on ${HillMap.MEADOW.title} with the starter car"
                            Game.BOOMTOWN -> "Bot vs 3 rivals: " + BoomtownState.ROUND_CHOICES.filter { BotScores.has(BoomtownState.bestKey(it)) }
                                .joinToString("  ·  ") { "${BoomtownState.roundsLabel(it)} \$" + "%,d".format(BotScores.of(BoomtownState.bestKey(it))) }
                            Game.WORD_VAULT -> "" // Listed per mode above.
                            else -> BotScores.menuLine(game.name, best, game.scoreLabel)
                        }
                        if (bot.isNotEmpty()) {
                            if (best <= 0) Spacer(Modifier.height(8.dp))
                            Text(bot, color = if (BotScores.beaten(game.name, best) && game != Game.HILL_RIDER && game != Game.BOOMTOWN) Color(0xFFA5D6A7) else Color(0xFF90A4AE), fontSize = 13.sp)
                        }
                        if (game == Game.OVERFLOW) {
                            val zen = scores.best(OverflowState.ZEN_BEST_KEY)
                            if (zen > 0) Text("Zen best: $zen ${game.scoreLabel}", color = Color(0xFF90A4AE), fontSize = 13.sp)
                        }
                        if (game == Game.BOOMTOWN) {
                            val perLength = BoomtownState.ROUND_CHOICES
                                .filter { scores.best(BoomtownState.bestKey(it)) > 0 }
                                .joinToString("  ·  ") { "${BoomtownState.roundsLabel(it)} \$" + "%,d".format(scores.best(BoomtownState.bestKey(it))) }
                            if (perLength.isNotEmpty()) Text(perLength, color = Color(0xFF90A4AE), fontSize = 13.sp)
                            val wins = scores.best(BoomtownState.WINS_KEY)
                            if (wins > 0) Text("Wins: $wins", color = Color(0xFF90A4AE), fontSize = 13.sp)
                        }
                        if (game == Game.LUMEN) {
                            val solved = scores.best(LumenState.ZEN_SOLVED_KEY)
                            if (solved > 0) Text("Zen: $solved boards solved", color = Color(0xFF90A4AE), fontSize = 13.sp)
                        }
                    }
                }
            }
            if (onDevTools != null) {
                OutlinedButton(onClick = onDevTools) {
                    Text("Dev tools: reset one game or all", color = Color(0xFF90A4AE))
                }
            }
        }
    }
}

/** The same "Menu" button the games have, for everything on the main menu that isn't a game. Null hides an item. */
@Composable
private fun MainMenuButton(
    onLeaderboards: (() -> Unit)?,
    onShareAll: (() -> Unit)?,
    onPlayGames: (() -> Unit)?,
    onSaves: () -> Unit,
    onReportBug: () -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { open = true }, modifier = Modifier.background(Color(0xFF1C2329), RoundedCornerShape(50))) {
            Text("Menu", color = Color.White)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            @Composable
            fun item(text: String, onClick: () -> Unit) =
                DropdownMenuItem(text = { Text(text) }, onClick = { open = false; onClick() })
            if (onLeaderboards != null) item("Leaderboards", onLeaderboards)
            if (onShareAll != null) item("Share my best scores", onShareAll)
            if (onPlayGames != null) item(if (Leaderboards.live.isEmpty()) "Cloud save" else "Cloud save & leaderboards", onPlayGames)
            item("Move or back up saves", onSaves)
            item("Report a bug", onReportBug)
        }
    }
}
