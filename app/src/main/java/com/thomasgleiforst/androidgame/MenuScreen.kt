package com.thomasgleiforst.androidgame

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.thomasgleiforst.androidgame.boomtown.BoomtownState
import com.thomasgleiforst.androidgame.common.BotScores
import com.thomasgleiforst.androidgame.common.HighScores
import com.thomasgleiforst.androidgame.common.ScreenHeader
import com.thomasgleiforst.androidgame.common.rememberHighScores
import com.thomasgleiforst.androidgame.hillrider.HillMap
import com.thomasgleiforst.androidgame.play.Leaderboards
import java.time.LocalDate

/** What the main menu can start, whichever part of it is showing. */
class MenuActions(
    val inProgress: (Game) -> Boolean,
    val onPlay: (Game) -> Unit,
    val onTutorial: (Game) -> Unit,
)

/** The main menu: shortcuts and categories, or the games of the [open] category. */
@Composable
fun MenuScreen(
    actions: MenuActions,
    stats: PlayStats,
    /** The category being looked at, or null for the main page. */
    open: Category?,
    onOpen: (Category?) -> Unit,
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
    today: LocalDate = LocalDate.now(),
) {
    val scores = rememberHighScores()
    check(refreshed >= 0) // Stored progress isn't Compose state; this redraws the menu.
    if (open != null) {
        BackHandler { onOpen(null) }
        // Runs in progress start with the one played last.
        val games = open.games(today, actions.inProgress)
            .let { list -> if (open == Category.IN_PROGRESS) list.sortedByDescending(stats::order) else list }
        MenuPage(maxWidth = 560.dp) {
            ScreenHeader(open.title) { onOpen(null) }
            if (games.isEmpty()) Text("Nothing here right now.", color = Muted)
            games.forEach { GameCard(it, scores, actions) }
        }
        return
    }
    MenuPage(maxWidth = 720.dp) {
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
        Shortcuts(stats, actions)
        val filled = Category.entries.filter { it.dynamic }.map { it to it.games(today, actions.inProgress) }.filter { it.second.isNotEmpty() }
        if (filled.isNotEmpty()) TileRow {
            filled.forEach { (category, games) -> DynamicTile(category, games.size, Modifier.weight(1f).fillMaxHeight()) { onOpen(category) } }
        }
        BoxWithConstraints {
            val columns = if (maxWidth >= 600.dp) 4 else 2
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Category.entries.filterNot { it.dynamic }.chunked(columns).forEach { row ->
                    TileRow {
                        row.forEach { category ->
                            CategoryTile(category, category.games(today, actions.inProgress), Modifier.weight(1f).fillMaxHeight()) { onOpen(category) }
                        }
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

private val TileColor = Color(0xFF1C2329)
private val Muted = Color(0xFFB0BEC5)

/** A scrolling column in the middle of the screen, no wider than [maxWidth]. */
@Composable
private fun MenuPage(maxWidth: Dp, content: @Composable ColumnScope.() -> Unit) {
    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0xFF101418))
            .safeDrawingPadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            Modifier
                .widthIn(max = maxWidth)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
    }
}

/** Tiles side by side, all as tall as the tallest. */
@Composable
private fun TileRow(content: @Composable RowScope.() -> Unit) =
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp), content = content)

/** Straight into the game opened last and the one played longest. Nothing until something was played. */
@Composable
private fun Shortcuts(stats: PlayStats, actions: MenuActions) {
    val last = stats.lastPlayed() ?: return
    val most = stats.mostPlayed()
    TileRow {
        if (most == null || most == last) {
            Shortcut(if (most == null) "Last played" else "Last and most played", last, stats, actions, Modifier.weight(1f).fillMaxHeight())
        } else {
            Shortcut("Last played", last, stats, actions, Modifier.weight(1f).fillMaxHeight())
            Shortcut("Most played", most, stats, actions, Modifier.weight(1f).fillMaxHeight())
        }
    }
}

@Composable
private fun Shortcut(label: String, game: Game, stats: PlayStats, actions: MenuActions, modifier: Modifier) {
    Card(onClick = { actions.onPlay(game) }, colors = CardDefaults.cardColors(containerColor = TileColor), modifier = modifier) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(label, color = Muted, fontSize = 13.sp)
            Text(game.title, color = game.accent, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            if (actions.inProgress(game)) ResumeBadge(game)
            else Text("Played " + PlayStats.timeText(stats.seconds(game)), color = Color(0xFF90A4AE), fontSize = 13.sp)
        }
    }
}

@Composable
private fun DynamicTile(category: Category, count: Int, modifier: Modifier, onClick: () -> Unit) {
    Card(onClick = onClick, colors = CardDefaults.cardColors(containerColor = TileColor), modifier = modifier) {
        Row(Modifier.fillMaxHeight().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            CategoryIcon(category, Modifier.size(28.dp))
            Spacer(Modifier.width(10.dp))
            Column {
                Text(category.title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text(if (count == 1) "1 game" else "$count games", color = Muted, fontSize = 13.sp)
            }
        }
    }
}

@Composable
private fun CategoryTile(category: Category, games: List<Game>, modifier: Modifier, onClick: () -> Unit) {
    Card(onClick = onClick, colors = CardDefaults.cardColors(containerColor = TileColor), modifier = modifier) {
        Column(Modifier.padding(16.dp)) {
            CategoryIcon(category, Modifier.size(44.dp))
            Spacer(Modifier.height(10.dp))
            Text(category.title, color = category.accent, fontSize = 19.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            // A Zen version goes without saying next to its game.
            Text(
                games.filterNot { it.title.endsWith(" Zen") }.joinToString { it.title },
                color = Muted, fontSize = 13.sp, lineHeight = 18.sp,
            )
        }
    }
}

@Composable
private fun ResumeBadge(game: Game, modifier: Modifier = Modifier) = Text(
    "Resume",
    color = Color(0xFF101418),
    fontSize = 12.sp,
    fontWeight = FontWeight.Bold,
    modifier = modifier
        .background(game.accent, RoundedCornerShape(50))
        .padding(horizontal = 8.dp, vertical = 2.dp),
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GameCard(game: Game, scores: HighScores, actions: MenuActions) {
    Card(
        onClick = { actions.onPlay(game) },
        colors = CardDefaults.cardColors(containerColor = TileColor),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // The badge goes under a long title on a narrow screen.
                FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(game.title, color = game.accent, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    if (actions.inProgress(game)) ResumeBadge(game, Modifier.align(Alignment.CenterVertically))
                }
                TextButton(onClick = { actions.onTutorial(game) }) {
                    Text("How to play", color = Color(0xFFCFD8DC), fontSize = 14.sp)
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(game.blurb, color = Color(0xFFCFD8DC))
            val best = scores.best(game.name)
            if (best > 0) {
                Spacer(Modifier.height(8.dp))
                Text(
                    if (game == Game.LUMEN_ZEN) "$best boards solved" else "Best: $best ${game.scoreLabel}",
                    color = Color(0xFF90A4AE), fontSize = 13.sp,
                )
            }
            val bot = when (game) {
                // The bot drove the starter car on the first map.
                Game.HILL_RIDER -> "Bot: ${BotScores.of(game.name)} m on ${HillMap.MEADOW.title} with the starter car"
                Game.BOOMTOWN -> "Bot vs 3 rivals: " + BoomtownState.ROUND_CHOICES.filter { BotScores.has(BoomtownState.bestKey(it)) }
                    .joinToString("  ·  ") { "${BoomtownState.roundsLabel(it)} \$" + "%,d".format(BotScores.of(BoomtownState.bestKey(it))) }
                else -> BotScores.menuLine(game.name, best, game.scoreLabel)
            }
            if (bot.isNotEmpty()) {
                if (best <= 0) Spacer(Modifier.height(8.dp))
                Text(bot, color = if (BotScores.beaten(game.name, best) && game != Game.HILL_RIDER && game != Game.BOOMTOWN) Color(0xFFA5D6A7) else Color(0xFF90A4AE), fontSize = 13.sp)
            }
            if (game == Game.BOOMTOWN) {
                val perLength = BoomtownState.ROUND_CHOICES
                    .filter { scores.best(BoomtownState.bestKey(it)) > 0 }
                    .joinToString("  ·  ") { "${BoomtownState.roundsLabel(it)} \$" + "%,d".format(scores.best(BoomtownState.bestKey(it))) }
                if (perLength.isNotEmpty()) Text(perLength, color = Color(0xFF90A4AE), fontSize = 13.sp)
                val wins = scores.best(BoomtownState.WINS_KEY)
                if (wins > 0) Text("Wins: $wins", color = Color(0xFF90A4AE), fontSize = 13.sp)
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
