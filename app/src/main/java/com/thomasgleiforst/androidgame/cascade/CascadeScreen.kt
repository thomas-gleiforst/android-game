package com.thomasgleiforst.androidgame.cascade

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.changedToUp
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
import kotlin.math.abs
import kotlin.math.min

private val Palette = listOf(Color(0xFFEF5350), Color(0xFF42A5F5), Color(0xFFFFCA28), Color(0xFF66BB6A))
internal val Well = Color(0xFF161C22)

@Composable
fun CascadeScreen(state: CascadeState, onExit: () -> Unit) {
    val scores = rememberHighScores()
    var best by remember { mutableIntStateOf(scores.best(Game.CASCADE.name)) }
    var newBest by remember { mutableStateOf(false) }
    // Fades the flash on cleared cells and the chain message.
    var flash by remember { mutableFloatStateOf(0f) }
    val frame by rememberGameLoop { dt ->
        val wasOver = state.isGameOver
        val clearedBefore = state.blocksCleared
        state.update(dt)
        if (state.blocksCleared != clearedBefore) flash = 1f
        flash = (flash - dt * 1.5f).coerceAtLeast(0f)
        if (!wasOver && state.isGameOver) {
            val previous = best
            best = scores.submit(Game.CASCADE.name, state.score)
            newBest = best > previous
        }
    }

    // Wraps an input action so a lock caused by it also triggers the flash and game-over check.
    fun act(action: () -> Unit) {
        val wasOver = state.isGameOver
        val clearedBefore = state.blocksCleared
        action()
        if (state.blocksCleared != clearedBefore) flash = 1f
        if (!wasOver && state.isGameOver) {
            val previous = best
            best = scores.submit(Game.CASCADE.name, state.score)
            newBest = best > previous
        }
    }

    // Restarting mid-run still counts the score so far.
    val restart = {
        if (!state.isGameOver) best = scores.submit(Game.CASCADE.name, state.score)
        state.reset()
        newBest = false
        flash = 0f
    }

    GameFrame(onExit, game = state, onRestart = restart) {
        Column(
            Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            frame
            Row(Modifier.fillMaxWidth().padding(end = 80.dp), verticalAlignment = Alignment.CenterVertically) {
                // Takes the spare width, so a longer score doesn't push the Next preview around.
                Column(Modifier.weight(1f)) {
                    Text("${state.score}", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                    Text("Best $best  ·  ${BotScores.bar(Game.CASCADE.name, state.score)}  ·  Level ${state.level}", color = Color(0xFFB0BEC5), fontSize = 13.sp)
                }
                Spacer(Modifier.width(20.dp))
                Text("Next", color = Color(0xFFB0BEC5), fontSize = 13.sp)
                Spacer(Modifier.width(6.dp))
                Canvas(Modifier.size(56.dp)) {
                    frame
                    val cell = size.width / 4f
                    val w = (state.next.maxOf { it.dx } + 1) * cell
                    val h = (state.next.maxOf { it.dy } + 1) * cell
                    val origin = Offset((size.width - w) / 2f, (size.height - h) / 2f)
                    for (b in state.next) drawBlock(b.color, origin + Offset(b.dx * cell, b.dy * cell), cell, 1f)
                    val cells = state.next.map { it.dx to it.dy }.toSet()
                    for ((dx, dy) in cells) {
                        val o = origin + Offset(dx * cell, dy * cell)
                        if ((dx + 1 to dy) in cells) drawLink(o, cell, horizontal = true)
                        if ((dx to dy + 1) in cells) drawLink(o, cell, horizontal = false)
                    }
                }
            }
            // Fixed height, so swapping the hint for a chain message never resizes the board below.
            Box(Modifier.fillMaxWidth().height(48.dp), contentAlignment = Alignment.Center) {
                Text(
                    if (state.lastChain > 1 && flash > 0f) "Chain ×${state.lastChain}!" else
                        "Tap: rotate  ·  Drag: move  ·  Swipe down: drop\nPieces stay stuck together; only unsupported ones fall",
                    color = if (state.lastChain > 1 && flash > 0f) Color(0xFFFFD54F) else Color(0xFF78909C),
                    fontSize = if (state.lastChain > 1 && flash > 0f) 18.sp else 12.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                )
            }
            Spacer(Modifier.height(4.dp))

            Canvas(
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .pointerInput(Unit) {
                        // Every finger is tracked on its own, so one can tap to rotate while another
                        // swipes to move or drop. A short touch that barely moves is a tap.
                        class Touch(val start: Offset, val time: Long) {
                            var dx = 0f
                            var dy = 0f
                            var moved = false
                            var dropped = false
                        }
                        val touches = mutableMapOf<PointerId, Touch>()
                        val slop = viewConfiguration.touchSlop
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent()
                                val cell = min(size.width / state.columns.toFloat(), size.height / state.rows.toFloat())
                                for (change in event.changes) {
                                    if (change.changedToDown()) {
                                        touches[change.id] = Touch(change.position, change.uptimeMillis)
                                        change.consume()
                                        continue
                                    }
                                    val t = touches[change.id] ?: continue
                                    if (change.changedToUp()) {
                                        touches.remove(change.id)
                                        if (!t.moved && change.uptimeMillis - t.time < 400) {
                                            if (state.isGameOver) state.reset() else act { state.rotate() }
                                        }
                                        change.consume()
                                        continue
                                    }
                                    if (!change.pressed) { touches.remove(change.id); continue }
                                    val delta = change.position - change.previousPosition
                                    t.dx += delta.x
                                    t.dy += delta.y
                                    if (!t.moved && (change.position - t.start).getDistance() > slop) t.moved = true
                                    change.consume()
                                    if (!t.moved || t.dropped || state.isGameOver) continue
                                    // A firm downward swipe drops; sideways movement steps one cell at a time.
                                    if (t.dy > cell * 2.5f && t.dy > abs(t.dx) * 1.5f) {
                                        t.dropped = true
                                        act { state.hardDrop() }
                                        continue
                                    }
                                    while (t.dx > cell * 0.8f) { state.moveRight(); t.dx -= cell * 0.8f }
                                    while (t.dx < -cell * 0.8f) { state.moveLeft(); t.dx += cell * 0.8f }
                                }
                            }
                        }
                    }
            ) {
                frame
                val cell = min(size.width / state.columns, size.height / state.rows)
                val left = (size.width - cell * state.columns) / 2f
                val top = (size.height - cell * state.rows) / 2f
                fun at(c: Int, r: Int) = Offset(left + c * cell, top + r * cell)

                drawRoundRect(Well, at(0, 0), Size(cell * state.columns, cell * state.rows), CornerRadius(cell * 0.2f))
                for (r in 0 until state.rows) for (c in 0 until state.columns) {
                    val v = state[c, r]
                    if (v != 0) drawBlock(v, at(c, r), cell, 1f)
                }
                // Bridges between blocks that are stuck together, so you can see what falls as one.
                for (r in 0 until state.rows) for (c in 0 until state.columns) {
                    if (state.linked(c, r, 1, 0)) drawLink(at(c, r), cell, horizontal = true)
                    if (state.linked(c, r, 0, 1)) drawLink(at(c, r), cell, horizontal = false)
                }
                if (flash > 0f) {
                    for ((c, r) in state.lastCleared) {
                        drawRoundRect(
                            Color.White.copy(alpha = flash * 0.6f), at(c, r) + Offset(cell * 0.05f, cell * 0.05f),
                            Size(cell * 0.9f, cell * 0.9f), CornerRadius(cell * 0.2f),
                        )
                    }
                }

                if (!state.isGameOver) {
                    val ghost = state.ghostY()
                    for (b in state.piece) {
                        val r = ghost + b.dy
                        if (r < 0) continue
                        drawGhost(b.color, at(state.pieceX + b.dx, r), cell)
                    }
                    for (b in state.piece) {
                        val r = state.pieceY + b.dy
                        if (r >= 0) drawBlock(b.color, at(state.pieceX + b.dx, r), cell, 1f)
                    }
                    val cells = state.piece.map { it.dx to it.dy }.toSet()
                    for ((dx, dy) in cells) {
                        val r = state.pieceY + dy
                        if (r < 0) continue
                        val o = at(state.pieceX + dx, r)
                        if ((dx + 1 to dy) in cells) drawLink(o, cell, horizontal = true)
                        if ((dx to dy + 1) in cells) drawLink(o, cell, horizontal = false)
                    }
                }
            }
        }

        if (state.isGameOver.also { frame }) {
            Text(
                "Topped out!\n${state.score} points" + (if (newBest) "  New best!" else "") +
                    BotScores.verdictLine(Game.CASCADE.name, state.score) + "\nTap to play again",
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

/**
 * A light bar across the gap between a block at [topLeft] and its neighbour to the right
 * ([horizontal]) or below, showing they are stuck together.
 */
internal fun DrawScope.drawLink(topLeft: Offset, cell: Float, horizontal: Boolean) {
    val long = cell * 0.3f
    val short = cell * 0.18f
    val (pos, size) = if (horizontal) {
        Offset(topLeft.x + cell - long / 2f, topLeft.y + (cell - short) / 2f) to Size(long, short)
    } else {
        Offset(topLeft.x + (cell - short) / 2f, topLeft.y + cell - long / 2f) to Size(short, long)
    }
    drawRoundRect(Color(0xCCECEFF1), pos, size, CornerRadius(short / 2f))
}

/** The outline of a block where the falling piece will land. */
internal fun DrawScope.drawGhost(color: Int, topLeft: Offset, cell: Float) = drawRoundRect(
    Palette[color - 1].copy(alpha = 0.5f), topLeft + Offset(cell * 0.08f, cell * 0.08f),
    Size(cell * 0.84f, cell * 0.84f), CornerRadius(cell * 0.2f), style = Stroke(width = cell * 0.07f),
)

/** A rounded block with a small mark per colour, so colours can be told apart without hue. */
internal fun DrawScope.drawBlock(color: Int, topLeft: Offset, cell: Float, alpha: Float) {
    val base = Palette[color - 1].copy(alpha = alpha)
    val inset = cell * 0.05f
    drawRoundRect(base, topLeft + Offset(inset, inset), Size(cell - 2 * inset, cell - 2 * inset), CornerRadius(cell * 0.2f))
    val c = topLeft + Offset(cell / 2f, cell / 2f)
    val mark = Color(0x55000000)
    val m = cell * 0.16f
    when (color) {
        1 -> drawCircle(mark, radius = m, center = c)
        2 -> drawRect(mark, c - Offset(m, m), Size(2 * m, 2 * m))
        3 -> drawPath(Path().apply {
            moveTo(c.x, c.y - m * 1.2f); lineTo(c.x + m * 1.2f, c.y + m); lineTo(c.x - m * 1.2f, c.y + m); close()
        }, mark)
        else -> drawCircle(mark, radius = m, center = c, style = Stroke(width = cell * 0.08f))
    }
}
