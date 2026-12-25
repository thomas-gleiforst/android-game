package com.thomasgleiforst.androidgame.play

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Switch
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.thomasgleiforst.androidgame.common.ScreenHeader

/** Where cloud save and leaderboards are turned on and off. Says what each one sends first. */
@Composable
fun PlayGamesScreen(link: PlayGamesLink, onBack: () -> Unit) {
    PlayGamesContent(
        cloudOn = link.cloudOn,
        boardsOn = link.boardsOn,
        hasBoards = Leaderboards.live.isNotEmpty(),
        busy = link.busy,
        status = link.status,
        onCloud = { if (it) link.turnOnCloud() else link.turnOffCloud() },
        onBoards = { if (it) link.turnOnBoards() else link.turnOffBoards() },
        onShowBoards = { link.showLeaderboard() },
        onDelete = link::deleteCloudSave,
        onBack = onBack,
    )
}

@Composable
fun PlayGamesContent(
    cloudOn: Boolean,
    boardsOn: Boolean,
    /** False until the leaderboards exist on Google Play; then only cloud save is offered. */
    hasBoards: Boolean,
    busy: Boolean,
    status: String,
    onCloud: (Boolean) -> Unit,
    onBoards: (Boolean) -> Unit,
    onShowBoards: () -> Unit,
    onDelete: () -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    var confirmDelete by remember { mutableStateOf(false) }
    Box(
        Modifier.fillMaxSize().background(Color(0xFF101418)).safeDrawingPadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            Modifier.widthIn(max = 560.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            ScreenHeader(if (hasBoards) "Cloud save & leaderboards" else "Cloud save", onBack)
            Text(
                if (hasBoards) "Both are optional and off until you turn them on. They use your Google Play Games profile. " +
                    "Every game still works offline without them."
                else "Optional, and off until you turn it on. It uses your Google Play Games profile. " +
                    "Every game still works offline without it.",
                color = Color(0xFFB0BEC5),
            )
            if (status.isNotEmpty()) Text(status, color = Color(0xFFFFE082))

            Option(
                "Cloud save", cloudOn, !busy, onCloud,
                "Keeps your best scores, unfinished games and Hill Rider garage in your Google account, so they " +
                    "follow you to a new phone or a tablet. If two devices both have progress, bests, coins and " +
                    "unlocks are combined, and cars and unfinished games come from the one you played last.",
            ) {
                CardAction("Delete my cloud save", Color(0xFFEF9A9A), enabled = !busy) { confirmDelete = true }
            }
            if (hasBoards) Option(
                "Leaderboards", boardsOn, !busy, onBoards,
                "Posts your best scores, including the ones you already have, next to your Play Games name. " +
                    "Who can see them depends on your Play Games profile settings.",
            ) {
                if (boardsOn) CardAction("Show leaderboards", Color(0xFF90CAF9), onClick = onShowBoards)
            }
        }
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete your cloud save?") },
            text = { Text("This deletes the copy in your Google account and turns cloud save off. Progress on this device stays.") },
            confirmButton = { TextButton(onClick = { confirmDelete = false; onDelete() }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

/** A card with a switch. Tapping anywhere on its title or text flips it; [action] sits below that. */
@Composable
private fun Option(
    title: String,
    on: Boolean,
    enabled: Boolean,
    onChange: (Boolean) -> Unit,
    about: String,
    action: @Composable () -> Unit,
) {
    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF1C2329)), modifier = Modifier.fillMaxWidth()) {
        Column(
            Modifier
                .toggleable(value = on, enabled = enabled, role = Role.Switch, onValueChange = onChange)
                .padding(start = 18.dp, top = 18.dp, end = 18.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Switch(checked = on, onCheckedChange = null, enabled = enabled)
            }
            Text(about, color = Color(0xFFCFD8DC))
        }
        // The button's own padding lines its text up with the text above.
        Box(Modifier.padding(start = 6.dp, bottom = 8.dp)) { action() }
    }
}

@Composable
private fun CardAction(text: String, color: Color, enabled: Boolean = true, onClick: () -> Unit) {
    TextButton(onClick = onClick, enabled = enabled) { Text(text, color = if (enabled) color else color.copy(alpha = 0.4f)) }
}
