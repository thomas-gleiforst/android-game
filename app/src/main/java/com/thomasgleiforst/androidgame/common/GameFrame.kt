package com.thomasgleiforst.androidgame.common

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/** Opens the current game's tutorial; null outside a game. */
val LocalTutorial = staticCompositionLocalOf<(() -> Unit)?> { null }

/** Opens the current game's leaderboard; null outside a game or while leaderboards are off. */
val LocalLeaderboard = staticCompositionLocalOf<(() -> Unit)?> { null }

/** How long the screen stays awake in a game with nothing touching it. */
private const val AWAKE_WITHOUT_TOUCH_MS = 5 * 60_000L

/**
 * Full-screen container for a game with a "Menu" button and back-gesture handling.
 * It keeps the screen awake while you play, and lets the phone sleep as usual once nothing
 * has touched the screen for a few minutes. When a score sharer or bug reporter is provided,
 * the Menu button opens a small menu with "How to play", "Share best score" and "Report a bug".
 * When [game] is given, tapping Menu pauses it straight away, so nothing happens behind the menu.
 * With [onRestart] as well, the menu offers "Restart", which asks first if a run is in progress;
 * [restartNote] tells the player what happens to that run.
 */
@Composable
fun GameFrame(
    onExit: () -> Unit,
    background: Color = Color(0xFF101418),
    game: SavableGame? = null,
    onRestart: (() -> Unit)? = null,
    restartNote: () -> String = { "Your score so far still counts towards your best." },
    content: @Composable BoxScope.() -> Unit,
) {
    BackHandler(onBack = onExit)
    val touch = remember { TouchClock() }
    KeepScreenAwake(touch)
    Box(
        Modifier
            .fillMaxSize()
            .background(background)
            // Watches touches without taking them away from the game.
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        touch.lastTouch = System.currentTimeMillis()
                        touch.held = event.changes.any { it.pressed }
                    }
                }
            }
    ) {
        content()
        val report = LocalBugReport.current
        val shareScore = LocalScoreShare.current
        val tutorial = LocalTutorial.current
        val leaderboard = LocalLeaderboard.current
        val hasMenu = report != null || shareScore != null || onRestart != null || tutorial != null || leaderboard != null
        var menuOpen by remember { mutableStateOf(false) }
        var confirmRestart by remember { mutableStateOf(false) }
        Box(
            Modifier
                .safeDrawingPadding()
                .align(Alignment.TopEnd)
                .padding(8.dp)
        ) {
            TextButton(
                onClick = {
                    game?.let { if (it.hasProgress && !it.isGameOver) it.paused = true }
                    if (hasMenu) menuOpen = true else onExit()
                },
                modifier = Modifier.background(Color(0x66000000), RoundedCornerShape(50)),
            ) {
                Text("Menu", color = Color.White)
            }
            if (hasMenu) {
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(text = { Text("Back to menu") }, onClick = { menuOpen = false; onExit() })
                    if (game != null && onRestart != null) {
                        DropdownMenuItem(
                            text = { Text("Restart") },
                            // Nothing to restart on a fresh game.
                            enabled = game.hasProgress || game.isGameOver,
                            onClick = {
                                menuOpen = false
                                if (game.isGameOver) onRestart() else {
                                    game.paused = true
                                    confirmRestart = true
                                }
                            },
                        )
                    }
                    if (tutorial != null) {
                        DropdownMenuItem(text = { Text("How to play") }, onClick = { menuOpen = false; tutorial() })
                    }
                    if (shareScore != null) {
                        DropdownMenuItem(text = { Text("Share best score") }, onClick = { menuOpen = false; shareScore() })
                    }
                    if (leaderboard != null) {
                        DropdownMenuItem(text = { Text("Leaderboard") }, onClick = { menuOpen = false; leaderboard() })
                    }
                    if (report != null) {
                        DropdownMenuItem(text = { Text("Report a bug") }, onClick = { menuOpen = false; report() })
                    }
                }
            }
        }
        if (confirmRestart && onRestart != null) {
            AlertDialog(
                onDismissRequest = { confirmRestart = false },
                title = { Text("Start over?") },
                text = { Text("This ends the game you're playing and starts a new one. ${restartNote()}") },
                confirmButton = { TextButton(onClick = { confirmRestart = false; onRestart() }) { Text("Restart") } },
                dismissButton = { TextButton(onClick = { confirmRestart = false }) { Text("Cancel") } },
            )
        }
    }
}

private class TouchClock {
    @Volatile var lastTouch = System.currentTimeMillis()
    @Volatile var held = false
}

@Composable
private fun KeepScreenAwake(touch: TouchClock) {
    val view = LocalView.current
    LaunchedEffect(view) {
        try {
            while (true) {
                val now = System.currentTimeMillis()
                if (touch.held) touch.lastTouch = now
                view.keepScreenOn = now - touch.lastTouch < AWAKE_WITHOUT_TOUCH_MS
                delay(1_000)
            }
        } finally {
            // Leaving the game (or the app) hands sleep back to the phone's own setting.
            view.keepScreenOn = false
        }
    }
}

/**
 * Dims the game and waits for a tap to continue. Place it last so it sits on top. A game you
 * could keep solving in your head while its clock is stopped should pass a solid [cover].
 */
@Composable
fun BoxScope.PausedOverlay(cover: Color = Color(0x99000000), onResume: () -> Unit) {
    Box(
        Modifier
            .matchParentSize()
            .background(cover)
            .pointerInput(Unit) { detectTapGestures { onResume() } },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            "Paused\nTap to resume",
            color = Color.White,
            fontSize = 30.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
    }
}
