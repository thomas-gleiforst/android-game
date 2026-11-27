package com.thomasgleiforst.androidgame.merge

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.thomasgleiforst.androidgame.Game
import com.thomasgleiforst.androidgame.common.GameFrame
import com.thomasgleiforst.androidgame.common.rememberGameLoop
import com.thomasgleiforst.androidgame.common.rememberHighScores
import kotlin.math.log2
import kotlin.math.min

/** A distinct colour per power of two. */
private fun tileColor(value: Int): Color {
    val step = log2(value.toFloat()).toInt()
    val palette = listOf(
        0xFF4DD0E1, 0xFF81C784, 0xFFFFD54F, 0xFFFF8A65, 0xFFE57373, 0xFFBA68C8,
        0xFF7986CB, 0xFF4DB6AC, 0xFFAED581, 0xFFFFB74D, 0xFFF06292, 0xFF9575CD,
    )
    return Color(palette[(step - 1).mod(palette.size)])
}

private fun label(value: Int) = if (value >= 10_000) "${value / 1000}K" else value.toString()

@Composable
fun MergeScreen(onExit: () -> Unit) {
    val board = remember { MergeBoard() }
    val scores = rememberHighScores()
    var best by remember { mutableIntStateOf(scores.best(Game.DROP_MERGE.name)) }
    var newBest by remember { mutableStateOf(false) }
    var flash by remember { mutableFloatStateOf(0f) }
    // Bumped on every move so the UI recomposes; the board itself isn't observable.
    var moves by remember { mutableIntStateOf(0) }
    val frame by rememberGameLoop { dt -> if (flash > 0f) flash = (flash - dt * 3f).coerceAtLeast(0f) }
    val measurer = rememberTextMeasurer()

    GameFrame(onExit) {
        Column(
            Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            moves
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text("${board.score}", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                    Text("Best $best", color = Color(0xFFB0BEC5), fontSize = 14.sp)
                }
                Spacer(Modifier.width(24.dp))
                Text("Next", color = Color(0xFFB0BEC5), fontSize = 14.sp)
                Spacer(Modifier.width(8.dp))
                Canvas(Modifier.size(44.dp)) {
                    moves
                    drawTile(measurer, board.next, Offset.Zero, size.width, 1f)
                }
            }
            if (board.lastChain > 1) {
                Text("Chain x${board.lastChain}!", color = Color(0xFFFFD54F), fontSize = 16.sp, fontWeight = FontWeight.Bold)
            } else {
                Spacer(Modifier.height(22.dp))
            }
            Spacer(Modifier.height(8.dp))

            Canvas(
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .pointerInput(Unit) {
                        detectTapGestures { pos ->
                            if (board.isGameOver) {
                                board.reset()
                                moves++
                                return@detectTapGestures
                            }
                            val cell = min(size.width / board.columns.toFloat(), size.height / board.rows.toFloat())
                            val left = (size.width - cell * board.columns) / 2f
                            val col = ((pos.x - left) / cell).toInt()
                            if (pos.x >= left && board.drop(col)) {
                                moves++
                                flash = 1f
                                if (board.isGameOver) { val previous = best; best = scores.submit(Game.DROP_MERGE.name, board.score); newBest = best > previous }
                            }
                        }
                    }
            ) {
                moves
                frame
                val cell = min(size.width / board.columns, size.height / board.rows)
                val left = (size.width - cell * board.columns) / 2f
                val top = size.height - cell * board.rows
                for (col in 0 until board.columns) {
                    drawRoundRect(
                        if (board.canDrop(col)) Color(0xFF1C2329) else Color(0xFF3A1F24),
                        topLeft = Offset(left + col * cell + cell * 0.04f, top),
                        size = Size(cell * 0.92f, cell * board.rows),
                        cornerRadius = CornerRadius(cell * 0.12f),
                    )
                }
                for (row in 0 until board.rows) for (col in 0 until board.columns) {
                    val v = board[col, row]
                    if (v == 0) continue
                    val pop = if (MergeBoard.Cell(col, row) in board.lastChanged) 1f + 0.12f * flash else 1f
                    drawTile(
                        measurer, v,
                        Offset(left + col * cell, top + (board.rows - 1 - row) * cell),
                        cell, pop,
                    )
                }
            }
        }

        if (board.isGameOver.also { moves }) {
            Text(
                "Board full!\n${board.score} points" + (if (newBest) "  New best!" else "") + "\nTap to play again",
                color = Color.White,
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.align(Alignment.Center),
            )
        }
    }
}

private fun DrawScope.drawTile(measurer: TextMeasurer, value: Int, topLeft: Offset, cell: Float, scale: Float) {
    val s = cell * 0.86f * scale
    val o = topLeft + Offset((cell - s) / 2f, (cell - s) / 2f)
    drawRoundRect(tileColor(value), o, Size(s, s), CornerRadius(s * 0.18f))
    val text = label(value)
    val fontPx = s * (if (text.length <= 2) 0.45f else if (text.length == 3) 0.36f else 0.28f)
    val layout = measurer.measure(
        text,
        TextStyle(color = Color(0xFF101418), fontSize = (fontPx / density / fontScale).sp, fontWeight = FontWeight.Bold),
    )
    drawText(layout, topLeft = o + Offset((s - layout.size.width) / 2f, (s - layout.size.height) / 2f))
}
