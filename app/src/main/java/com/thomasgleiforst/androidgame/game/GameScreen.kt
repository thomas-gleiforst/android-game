package com.thomasgleiforst.androidgame.game

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Hosts the game loop: each display frame advances [GameState] and redraws the Canvas.
 * Drag anywhere to move; tap after a game over to restart.
 */
@Composable
fun GameScreen() {
    val state = remember { GameState() }
    // Bumped every frame so the Canvas re-draws.
    var frame by remember { mutableLongStateOf(0L) }

    LaunchedEffect(Unit) {
        var last = 0L
        while (true) {
            withFrameNanos { now ->
                if (last != 0L) {
                    // Clamp dt so a pause (e.g. app in background) doesn't teleport objects.
                    val dt = ((now - last) / 1_000_000_000f).coerceAtMost(1f / 20f)
                    state.update(dt)
                }
                last = now
                frame = now
            }
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0xFF101418))
    ) {
        Canvas(
            Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectDragGestures { change, _ -> state.movePlayerTo(change.position.x) }
                }
                .pointerInput(Unit) {
                    detectTapGestures {
                        if (state.isGameOver) state.reset() else state.movePlayerTo(it.x)
                    }
                }
        ) {
            frame // read so this draw block is invalidated each frame
            state.resize(size.width, size.height)

            for (o in state.obstacles) {
                drawRect(
                    color = Color(0xFFEF5350),
                    topLeft = Offset(o.x - o.size / 2f, o.y - o.size / 2f),
                    size = Size(o.size, o.size),
                )
            }
            drawCircle(
                color = Color(0xFFFFD54F),
                radius = state.playerSize / 2f,
                center = Offset(state.playerX, state.playerY),
            )
        }

        Text(
            text = "Score ${state.score.toInt()}".also { frame },
            color = Color.White,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .safeDrawingPadding()
                .padding(16.dp)
                .align(Alignment.TopStart),
        )

        if (state.isGameOver) {
            Text(
                text = "Game over\nTap to play again",
                color = Color.White,
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.Center),
            )
        }
    }
}
