package com.thomasgleiforst.androidgame.dodge

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.thomasgleiforst.androidgame.Game
import com.thomasgleiforst.androidgame.common.BotScores
import com.thomasgleiforst.androidgame.common.GameFrame
import com.thomasgleiforst.androidgame.common.PausedOverlay
import com.thomasgleiforst.androidgame.common.rememberGameLoop
import com.thomasgleiforst.androidgame.common.rememberHighScores

/** Drag anywhere to move; tap after a game over to restart. */
@Composable
fun DodgeScreen(state: DodgeState, onExit: () -> Unit) {
    val scores = rememberHighScores()
    var best by remember { mutableIntStateOf(scores.best(Game.DODGE.name)) }
    var newBest by remember { mutableStateOf(false) }
    val frame by rememberGameLoop { dt ->
        val wasOver = state.isGameOver
        state.update(dt)
        if (!wasOver && state.isGameOver) { val previous = best; best = scores.submit(Game.DODGE.name, state.score.toInt()); newBest = best > previous }
    }

    // Restarting mid-run still counts the score so far.
    val restart = {
        if (!state.isGameOver) best = scores.submit(Game.DODGE.name, state.score.toInt())
        state.reset()
        newBest = false
    }

    GameFrame(onExit, game = state, onRestart = restart) {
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
            text = "Score ${state.score.toInt()}   Best $best   ${BotScores.bar(Game.DODGE.name, state.score.toInt())}".also { frame },
            color = Color.White,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .safeDrawingPadding()
                .padding(16.dp)
                .align(Alignment.TopStart),
        )

        if (state.isGameOver.also { frame }) {
            Text(
                text = (if (newBest) "New best!\n" else "") + "Game over, ${state.score.toInt()} s" +
                    BotScores.verdictLine(Game.DODGE.name, state.score.toInt()) { "$it s" } + "\nTap to play again",
                color = Color.White,
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.align(Alignment.Center),
            )
        }

        if (state.paused.also { frame }) PausedOverlay { state.paused = false }
    }
}
