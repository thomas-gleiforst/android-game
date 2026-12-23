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
import androidx.compose.ui.graphics.drawscope.Stroke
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
import com.thomasgleiforst.androidgame.common.BotScores
import com.thomasgleiforst.androidgame.common.GameFrame
import com.thomasgleiforst.androidgame.common.rememberGameLoop
import com.thomasgleiforst.androidgame.common.rememberHighScores
import kotlin.math.log2
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin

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

// Replay timings, in seconds.
private const val DROP_TIME = 0.16f
private const val GLOW_TIME = 0.16f
private const val JOIN_TIME = 0.3f
private const val POP_TIME = 0.34f
private const val FALL_TIME = 0.2f

private fun fallTime(step: MergeBoard.MergeStep) = if (step.falls.isEmpty()) 0f else FALL_TIME
/** Matching tiles light up, then join the target one at a time. */
private fun slideTime(step: MergeBoard.MergeStep) = GLOW_TIME + JOIN_TIME * step.absorbed.size
private fun stepTime(step: MergeBoard.MergeStep) = slideTime(step) + POP_TIME + fallTime(step)
private fun replayLength(move: MergeBoard.Move) = DROP_TIME + move.steps.sumOf { stepTime(it).toDouble() }.toFloat()

/** Where a replay is: during the drop ([step] = -1), or inside merge [step] at [phase] 0..2. */
private data class ReplayPoint(val step: Int, val phase: Int, val u: Float)

private fun replayPoint(move: MergeBoard.Move, time: Float): ReplayPoint {
    if (time < DROP_TIME) return ReplayPoint(-1, 0, time / DROP_TIME)
    var t = time - DROP_TIME
    move.steps.forEachIndexed { i, step ->
        val slide = slideTime(step)
        if (t < slide) return ReplayPoint(i, 0, t / slide)
        t -= slide
        if (t < POP_TIME) return ReplayPoint(i, 1, t / POP_TIME)
        t -= POP_TIME
        val fall = fallTime(step)
        if (t < fall) return ReplayPoint(i, 2, t / fall)
        t -= fall
    }
    return ReplayPoint(move.steps.size, 0, 1f)
}

private fun ease(u: Float) = 1f - (1f - u) * (1f - u)

/** "a 4", "two 4s", ... */
private fun others(n: Int, v: Int): String = when (n) {
    1 -> "a ${label(v)}"
    2 -> "two ${label(v)}s"
    3 -> "three ${label(v)}s"
    else -> "four ${label(v)}s"
}

/**
 * Two tiles read as a sum ("4 + 4 = 8"). With more, each tile that joins doubles the target,
 * so show the doubling ("4 → 8 → 16") rather than a sum that doesn't add up.
 */
private fun equation(step: MergeBoard.MergeStep) =
    if (step.count == 2) "${label(step.value)} + ${label(step.value)} = ${label(step.result)}"
    else (0..step.absorbed.size).joinToString(" → ") { label(step.value shl it) }

/** Why merge [i] of [move] happened, in words. */
private fun reason(move: MergeBoard.Move, i: Int): String {
    val step = move.steps[i]
    val n = step.absorbed.size
    if (i == 0) return "Your ${label(step.value)} touched ${others(n, step.value)}"
    val prev = move.steps[i - 1]
    val prevLanded = prev.falls[prev.target] ?: prev.target
    return if (prevLanded == step.target && prev.result == step.value) {
        if (prev.falls.containsKey(prev.target)) "Chain ${i + 1}! The new ${label(step.value)} fell onto ${others(n, step.value)}"
        else "Chain ${i + 1}! The new ${label(step.value)} touched ${others(n, step.value)}"
    } else {
        "Chain ${i + 1}! Tiles fell, so a ${label(step.value)} touched ${others(n, step.value)}"
    }
}

/** Tile value after merge [step]'s tiles joined, before gravity. */
private fun afterMerge(step: MergeBoard.MergeStep, col: Int, row: Int): Int {
    val c = MergeBoard.Cell(col, row)
    return when {
        c == step.target -> step.result
        c in step.absorbed -> 0
        else -> step.before[col, row]
    }
}

@Composable
fun MergeScreen(state: MergeBoard, onExit: () -> Unit) {
    val board = state
    val scores = rememberHighScores()
    var best by remember { mutableIntStateOf(scores.best(Game.DROP_MERGE.name)) }
    var newBest by remember { mutableStateOf(false) }
    // The move being replayed on screen, and how far into it we are.
    var replay by remember { mutableStateOf<MergeBoard.Move?>(null) }
    var replayTime by remember { mutableFloatStateOf(0f) }
    // Bumped on every move so the UI recomposes; the board itself isn't observable.
    var moves by remember { mutableIntStateOf(0) }
    val frame by rememberGameLoop { dt ->
        val r = replay ?: return@rememberGameLoop
        replayTime += dt
        if (replayTime >= replayLength(r)) replay = null
    }
    val measurer = rememberTextMeasurer()

    // Restarting mid-run still counts the score so far.
    val restart = {
        if (!board.isGameOver) best = scores.submit(Game.DROP_MERGE.name, board.score)
        board.reset()
        moves++
        newBest = false
        replay = null
    }

    GameFrame(onExit, game = state, onRestart = restart) {
        Column(
            Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            moves
            val playing = replay
            val point = playing?.let { replayPoint(it, replayTime) }
            // While replaying, the score counts up as each merge pops.
            val pending = if (playing != null && point != null) {
                playing.steps.withIndex().filter { (i, _) -> i > point.step || (i == point.step && point.phase == 0) }
                    .sumOf { it.value.result }
            } else 0
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text("${board.score - pending}", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                    Text("Best $best  ·  ${BotScores.bar(Game.DROP_MERGE.name, board.score - pending)}", color = Color(0xFFB0BEC5), fontSize = 14.sp)
                }
                Spacer(Modifier.width(24.dp))
                Text("Next", color = Color(0xFFB0BEC5), fontSize = 14.sp)
                Spacer(Modifier.width(8.dp))
                Canvas(Modifier.size(44.dp)) {
                    moves
                    drawTile(measurer, board.next, Offset.Zero, size.width, 1f)
                }
            }
            Spacer(Modifier.height(6.dp))
            // What just happened, in words: the current merge while replaying, else a recap.
            Column(Modifier.fillMaxWidth().height(52.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                val last = board.lastMove
                val (headline, detail) = when {
                    playing != null && point != null && point.step in playing.steps.indices ->
                        reason(playing, point.step) to equation(playing.steps[point.step]) +
                            (if (playing.steps[point.step].count > 2) "  (each tile that joins doubles it)" else "")
                    playing == null && last != null && last.steps.size > 1 ->
                        "Chain x${last.steps.size}  +${last.points}" to last.steps.joinToString("  then  ") { equation(it) }
                    playing == null && last != null && last.steps.size == 1 ->
                        "Merge  +${last.points}" to equation(last.steps[0])
                    playing == null && last == null ->
                        "Tap a column to drop" to "Matching neighbours merge and double"
                    else -> "" to ""
                }
                Text(headline, color = Color(0xFFFFD54F), fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                Text(detail, color = Color(0xFFCFD8DC), fontSize = 13.sp, maxLines = 2, textAlign = TextAlign.Center)
            }
            Spacer(Modifier.height(4.dp))

            Canvas(
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .pointerInput(Unit) {
                        detectTapGestures { pos ->
                            // A tap during a replay skips it; the board already holds the result.
                            replay = null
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
                                replay = board.lastMove
                                replayTime = 0f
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
                fun at(col: Float, row: Float) = Offset(left + col * cell, top + (board.rows - 1 - row) * cell)
                fun at(c: MergeBoard.Cell) = at(c.col.toFloat(), c.row.toFloat())
                fun lerp(a: MergeBoard.Cell, b: MergeBoard.Cell, u: Float) =
                    at(a.col + (b.col - a.col) * u, a.row + (b.row - a.row) * u)

                for (col in 0 until board.columns) {
                    drawRoundRect(
                        if (board.canDrop(col)) Color(0xFF1C2329) else Color(0xFF3A1F24),
                        topLeft = Offset(left + col * cell + cell * 0.04f, top),
                        size = Size(cell * 0.92f, cell * board.rows),
                        cornerRadius = CornerRadius(cell * 0.12f),
                    )
                }

                if (playing == null || point == null || point.step >= playing.steps.size) {
                    // Settled board.
                    for (row in 0 until board.rows) for (col in 0 until board.columns) {
                        val v = board[col, row]
                        if (v != 0) drawTile(measurer, v, at(col.toFloat(), row.toFloat()), cell, 1f)
                    }
                    return@Canvas
                }

                if (point.step < 0) {
                    // The dropped tile falls from above the board into its cell.
                    for (row in 0 until board.rows) for (col in 0 until board.columns) {
                        val v = playing.before[col, row]
                        if (v != 0) drawTile(measurer, v, at(col.toFloat(), row.toFloat()), cell, 1f)
                    }
                    val from = board.rows.toFloat()
                    val y = from + (playing.landing.row - from) * (point.u * point.u)
                    drawTile(measurer, playing.value, at(playing.landing.col.toFloat(), y), cell, 1f)
                    return@Canvas
                }

                val step = playing.steps[point.step]
                val group = step.absorbed + step.target
                when (point.phase) {
                    0 -> {
                        // Matching tiles light up, then join the target one at a time.
                        // Each one that joins doubles the target, so 4 -> 8 -> 16 is visible.
                        for (row in 0 until board.rows) for (col in 0 until board.columns) {
                            val c = MergeBoard.Cell(col, row)
                            val v = step.before[col, row]
                            if (v == 0 || c in group) continue
                            drawTile(measurer, v, at(c), cell, 1f)
                        }
                        val t = point.u * slideTime(step) - GLOW_TIME
                        val joined = if (t < 0f) 0 else minOf((t / JOIN_TIME).toInt(), step.absorbed.size)
                        val f = if (t < 0f) 0f else ((t - joined * JOIN_TIME) / JOIN_TIME).coerceIn(0f, 1f)
                        drawGlow(at(step.target), cell, 1f)
                        step.absorbed.forEachIndexed { k, c ->
                            when {
                                k < joined -> Unit
                                k == joined -> {
                                    val u = ease(f)
                                    drawGlow(at(c), cell, 1f - u)
                                    drawTile(measurer, step.value, lerp(c, step.target, u), cell, 1f - 0.25f * u)
                                }
                                else -> {
                                    drawGlow(at(c), cell, 1f)
                                    drawTile(measurer, step.value, at(c), cell, 1f)
                                }
                            }
                        }
                        // The target on top, so joining tiles vanish into it, showing its value so far.
                        val bump = if (joined > 0 && f < 0.5f) 0.15f * (1f - f * 2f) else 0f
                        drawTile(measurer, step.value shl joined, at(step.target), cell, 1f + bump)
                        if (joined > 0 && f < 0.6f) {
                            val layout = measurer.measure(
                                "×2",
                                TextStyle(
                                    color = Color(0xFFFFF59D).copy(alpha = 1f - f / 0.6f),
                                    fontSize = (cell * 0.26f / density / fontScale).sp,
                                    fontWeight = FontWeight.Bold,
                                ),
                            )
                            val o = at(step.target) + Offset((cell - layout.size.width) / 2f, -layout.size.height * 0.6f - cell * 0.3f * f)
                            drawText(layout, topLeft = o)
                        }
                    }
                    1 -> {
                        // The target pops with its new value and shows the points.
                        for (row in 0 until board.rows) for (col in 0 until board.columns) {
                            val c = MergeBoard.Cell(col, row)
                            val v = afterMerge(step, col, row)
                            if (v == 0) continue
                            val pop = if (c == step.target) 1f + 0.22f * sin(PI.toFloat() * point.u) else 1f
                            drawTile(measurer, v, at(c), cell, pop)
                        }
                        val o = at(step.target) + Offset(0f, -cell * 0.5f * point.u)
                        val layout = measurer.measure(
                            "+${step.result}",
                            TextStyle(
                                color = Color(0xFFFFF59D).copy(alpha = 1f - point.u * 0.6f),
                                fontSize = (cell * 0.3f / density / fontScale).sp,
                                fontWeight = FontWeight.Bold,
                            ),
                        )
                        drawText(layout, topLeft = o + Offset((cell - layout.size.width) / 2f, -layout.size.height * 0.3f))
                    }
                    else -> {
                        // Gravity: tiles above the gaps fall, which can set up the next merge.
                        val u = ease(point.u)
                        for (row in 0 until board.rows) for (col in 0 until board.columns) {
                            val c = MergeBoard.Cell(col, row)
                            val v = afterMerge(step, col, row)
                            if (v == 0) continue
                            val to = step.falls[c]
                            drawTile(measurer, v, if (to != null) lerp(c, to, u * u) else at(c), cell, 1f)
                        }
                    }
                }
            }
        }

        if (board.isGameOver.also { moves } && replay == null) {
            Text(
                "Board full!\n${board.score} points" + (if (newBest) "  New best!" else "") +
                    BotScores.verdictLine(Game.DROP_MERGE.name, board.score) + "\nTap to play again",
                color = Color.White,
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.align(Alignment.Center),
            )
        }
    }
}

/** A soft outline around a tile taking part in a merge. */
internal fun DrawScope.drawGlow(topLeft: Offset, cell: Float, alpha: Float) {
    val s = cell * 0.96f
    drawRoundRect(
        Color.White.copy(alpha = 0.85f * alpha),
        topLeft + Offset((cell - s) / 2f, (cell - s) / 2f),
        Size(s, s),
        CornerRadius(s * 0.2f),
        style = Stroke(width = cell * 0.06f),
    )
}

internal fun DrawScope.drawTile(measurer: TextMeasurer, value: Int, topLeft: Offset, cell: Float, scale: Float) {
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
