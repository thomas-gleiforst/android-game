package com.thomasgleiforst.androidgame.overflow

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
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
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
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
import com.thomasgleiforst.androidgame.common.PausedOverlay
import com.thomasgleiforst.androidgame.common.rememberGameLoop
import com.thomasgleiforst.androidgame.common.rememberHighScores
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

private val liquidColors = listOf(
    Color(0xFFEF5350), // red
    Color(0xFFFFEE58), // yellow
    Color(0xFF42A5F5), // blue
    Color(0xFF66BB6A), // green
    Color(0xFFAB47BC), // purple
    Color(0xFFFF9800), // orange
    Color(0xFFF48FB1), // pink
)

private fun liquid(color: Int) = liquidColors[color.mod(liquidColors.size)]

/**
 * Where everything sits on the play area, shared by drawing and tap handling.
 * Rows are stacked top to bottom, each with its pipe above its tubes.
 */
private class Layout(private val width: Float, height: Float, state: OverflowState) {
    private val rows = state.rows
    val members = (0 until rows).map { state.tubesInRow(it) }
    private val rowOf = state.rowOf.toList()
    private val maxPerRow = members.maxOf { it.size }.coerceAtLeast(1)
    val slot = min(width / maxPerRow, height / (rows * 4.7f))
    val tubeW = slot * 0.68f
    val unitH = tubeW * 1.05f
    val neck = tubeW * 0.45f
    val tubeH = unitH * OverflowState.CAPACITY + neck
    val pipeH = slot * 1.3f
    private val rowH = slot * 4.7f
    private val top0 = (height - rows * rowH) / 2f

    fun pipeY(row: Int) = top0 + row * rowH + slot * 0.25f
    fun rowTop(row: Int) = top0 + row * rowH + pipeH
    fun rowLeft(row: Int) = (width - slot * members[row].size) / 2f
    fun rowRight(row: Int) = rowLeft(row) + slot * members[row].size
    /** Centre of column [col] (may be fractional, for a gliding spout) in [row]. */
    fun colX(row: Int, col: Float) = rowLeft(row) + slot * (col + 0.5f)
    fun col(tube: Int) = members[rowOf[tube]].indexOf(tube)
    fun centerX(tube: Int) = colX(rowOf[tube], col(tube).toFloat())
    fun top(tube: Int) = rowTop(rowOf[tube])
    fun bottom(tube: Int) = top(tube) + tubeH

    /** Top of the liquid in [tube] when it holds [count] blobs. */
    fun surfaceY(tube: Int, count: Int) = bottom(tube) - unitH * count

    fun tubeAt(x: Float, y: Float): Int = rowOf.indices.firstOrNull { t ->
        val cx = centerX(t)
        x >= cx - slot / 2f && x < cx + slot / 2f && y >= top(t) - unitH && y <= bottom(t) + unitH * 0.5f
    } ?: -1

    fun pipeAt(y: Float): Int = (0 until rows).firstOrNull { r -> y >= pipeY(r) - slot * 0.5f && y < rowTop(r) - unitH } ?: -1
}

private fun ease(u: Float) = 1f - (1f - u) * (1f - u)

/** How far a pouring tube has tipped, 0 to 1: over on the way in, back upright once done. */
private fun tilt(p: OverflowState.Pour): Float =
    if (p.back >= 0f) 1f - ease((p.back / OverflowState.RETURN_TIME).coerceIn(0f, 1f))
    else ease((p.age / OverflowState.POUR_START).coerceIn(0f, 1f))

/** Where a pouring tube's mouth is: raised and moved towards the target, just short of it. */
private fun pourMouth(l: Layout, p: OverflowState.Pour): Offset {
    val t = tilt(p)
    val sx = l.centerX(p.from)
    val tx = l.centerX(p.to)
    val sign = if (tx >= sx) 1f else -1f
    val end = Offset(tx - sign * l.tubeW * 0.45f, l.top(p.to) - l.unitH * 1.6f)
    val start = Offset(sx, l.top(p.from))
    return start + (end - start) * t
}

/** A tube with its liquid, bottom to top. */
/** The outline of a tube: square-ish mouth, round bottom. */
private fun tubePath(l: Layout, x: Float, top: Float) = Path().apply {
    addRoundRect(RoundRect(x, top, x + l.tubeW, top + l.tubeH, CornerRadius(l.tubeW * 0.12f), CornerRadius(l.tubeW * 0.12f), CornerRadius(l.tubeW / 2f), CornerRadius(l.tubeW / 2f)))
}

private fun DrawScope.drawTube(l: Layout, tube: List<Int>, x: Float, top: Float, outline: Color, stroke: Float) {
    val path = tubePath(l, x, top)
    drawPath(path, Color(0x22FFFFFF))
    clipPath(path) {
        tube.forEachIndexed { k, c ->
            val y = top + l.tubeH - l.unitH * (k + 1)
            drawRect(liquid(c), Offset(x, y), Size(l.tubeW, l.unitH + 1f))
            drawRect(Color.White.copy(alpha = 0.18f), Offset(x + l.tubeW * 0.15f, y), Size(l.tubeW * 0.12f, l.unitH + 1f))
        }
    }
    drawPath(path, outline, style = Stroke(width = stroke))
}

@Composable
fun OverflowScreen(state: OverflowState, onExit: () -> Unit) {
    val scores = rememberHighScores()
    // Classic and Zen keep separate best scores.
    fun bestKey() = if (state.zen) OverflowState.ZEN_BEST_KEY else Game.OVERFLOW.name
    var best by remember { mutableIntStateOf(scores.best(bestKey())) }
    var newBest by remember { mutableStateOf(false) }
    // Each spout glides between tubes rather than jumping: its column in its row.
    val spouts = remember { mutableListOf<Float>() }
    val frame by rememberGameLoop { dt ->
        val wasOver = state.isGameOver
        state.update(dt)
        if (spouts.size > state.rows) spouts.clear()
        state.nozzles.forEachIndexed { r, n ->
            val col = state.tubesInRow(r).indexOf(n.tube).toFloat()
            if (r >= spouts.size) spouts.add(col) else spouts[r] += (col - spouts[r]) * min(1f, dt * 9f)
        }
        if (!wasOver && state.isGameOver) {
            val previous = best
            best = scores.submit(bestKey(), state.score)
            newBest = best > previous
        }
    }
    val measurer = rememberTextMeasurer()
    // Bumped when the mode changes, so the header redraws before the game loop starts.
    var modeTaps by remember { mutableIntStateOf(0) }

    // Restarting mid-run still counts the score so far.
    val restart = {
        if (!state.isGameOver) best = scores.submit(bestKey(), state.score)
        state.reset()
        newBest = false
        spouts.clear()
    }

    GameFrame(onExit, background = Color(0xFF12161F), game = state, onRestart = restart) {
        Column(
            Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            frame
            modeTaps
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text("${state.score}", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                    Text(if (state.zen) "Zen best $best" else "Best $best  ·  ${BotScores.bar(Game.OVERFLOW.name, state.score)}", color = Color(0xFFB0BEC5), fontSize = 14.sp)
                }
                Spacer(Modifier.width(20.dp))
                Column {
                    if (state.zen) {
                        Text("∞", color = Color(0xFF26C6DA), fontSize = 22.sp)
                    } else {
                        Text(
                            "♥".repeat(state.lives) + "♡".repeat((OverflowState.START_LIVES - state.lives).coerceAtLeast(0)),
                            color = Color(0xFFEF5350), fontSize = 22.sp,
                        )
                    }
                    Text("Level ${state.level}", color = Color(0xFFB0BEC5), fontSize = 14.sp)
                }
            }
            if (!state.started) {
                // Pick a mode before the first pour.
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ModeChip("Classic", !state.zen) { state.zen = false; best = scores.best(bestKey()); modeTaps++ }
                    Spacer(Modifier.width(8.dp))
                    ModeChip("Zen", state.zen) { state.zen = true; best = scores.best(bestKey()); modeTaps++ }
                }
            }
            Spacer(Modifier.height(4.dp))
            val hint = when {
                !state.started && state.zen -> "Zen: no lives and no speed-up.\nIt only ends when a drip finds every tube full."
                !state.started -> "Tap a tube, then another to pour onto any colour.\nFill a tube with one colour to clear it."
                state.combo > 1 -> "Combo x${state.combo}!"
                state.newRowThisLevel -> "A new row with its own pipe!\nThe pace starts over. Pour between rows freely."
                state.zen -> "Zen: spills don't hurt, but it ends\nwhen a drip finds every tube full."
                else -> "Don't let the pipe drip into a full tube.\nTap the pipe to drip early for bonus points."
            }
            Text(
                hint,
                color = if (state.combo > 1 && state.started) Color(0xFFFFD54F) else Color(0xFFCFD8DC),
                fontSize = if (state.combo > 1 && state.started) 18.sp else 13.sp,
                fontWeight = if (state.combo > 1) FontWeight.Bold else FontWeight.Normal,
                textAlign = TextAlign.Center,
                modifier = Modifier.height(40.dp),
            )

            Canvas(
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .pointerInput(Unit) {
                        detectTapGestures { pos ->
                            if (state.isGameOver) {
                                restart()
                                return@detectTapGestures
                            }
                            val l = Layout(size.width.toFloat(), size.height.toFloat(), state)
                            val tube = l.tubeAt(pos.x, pos.y)
                            val pipe = l.pipeAt(pos.y)
                            when {
                                tube >= 0 -> state.tap(tube)
                                pipe >= 0 -> state.dripNow(pipe)
                            }
                        }
                    }
            ) {
                frame
                val n = state.tubes.size
                val l = Layout(size.width, size.height, state)
                val time = frame / 1_000_000_000.0

                // Each row's pipe runs above it; the spout sits over the tube it will drip into.
                val blobR = l.tubeW * 0.26f
                state.nozzles.forEachIndexed { r, nozzle ->
                    val pipeY = l.pipeY(r)
                    val sx = l.colX(r, spouts.getOrElse(r) { l.col(nozzle.tube).toFloat() })
                    drawLine(Color(0xFF546E7A), Offset(l.rowLeft(r), pipeY), Offset(l.rowRight(r), pipeY), strokeWidth = l.slot * 0.18f, cap = StrokeCap.Round)
                    val spoutW = l.tubeW * 0.5f
                    val spoutBottom = pipeY + l.slot * 0.35f
                    drawRoundRect(Color(0xFF78909C), Offset(sx - spoutW / 2f, pipeY - l.slot * 0.12f), Size(spoutW, spoutBottom - pipeY + l.slot * 0.12f), CornerRadius(spoutW * 0.2f))
                    val dripColor = liquid(nozzle.color)
                    if (nozzle.fall < 0f) {
                        // Waiting: the blob swells at the spout, ringed by the time left.
                        val left = if (state.started) (nozzle.timer / state.interval).coerceIn(0f, 1f) else 1f
                        val rad = blobR * (0.6f + 0.4f * (1f - left))
                        val c = Offset(sx, spoutBottom + blobR)
                        drawCircle(dripColor, rad, c)
                        drawArc(
                            Color.White.copy(alpha = 0.7f), -90f, 360f * left, useCenter = false,
                            topLeft = c - Offset(blobR * 1.5f, blobR * 1.5f), size = Size(blobR * 3f, blobR * 3f),
                            style = Stroke(width = blobR * 0.25f),
                        )
                    } else {
                        val endY = l.surfaceY(nozzle.tube, state.tubes[nozzle.tube].size) - blobR
                        val startY = spoutBottom + blobR
                        val u = nozzle.fall.coerceIn(0f, 1f)
                        drawCircle(dripColor, blobR, Offset(l.centerX(nozzle.tube), startY + (endY - startY) * u * u))
                    }
                }

                // Tubes that are pouring go last, so they tip over their neighbours.
                for (i in (0 until n).sortedBy { t -> state.pours.any { it.from == t } }) {
                    val tube = state.tubes[i]
                    val lift = if (i == state.selected) l.unitH * 0.6f else 0f
                    val x = l.centerX(i) - l.tubeW / 2f
                    val top = l.top(i) - lift
                    val pour = state.pours.firstOrNull { it.from == i }
                    if (pour != null) {
                        // Lift the tube and tip it about its mouth towards the target.
                        val pivot = Offset(l.centerX(i), l.top(i))
                        val m = pourMouth(l, pour)
                        val sign = if (l.centerX(pour.to) >= pivot.x) 1f else -1f
                        withTransform({
                            translate(m.x - pivot.x, m.y - pivot.y)
                            rotate(sign * 70f * tilt(pour), pivot)
                        }) { drawTube(l, tube, x, top, Color.White, l.tubeW * 0.05f) }
                        continue
                    }
                    // A full tube under a spout is about to spill: make it shout.
                    val danger = state.started && tube.size >= OverflowState.CAPACITY && state.nozzles.any { it.tube == i }
                    val outline = when {
                        danger -> Color(0xFFFF5252).copy(alpha = 0.55f + 0.45f * sin(time * 12.0).toFloat())
                        i == state.selected -> Color.White
                        state.isBusy(i) -> Color(0xCCFFFFFF)
                        else -> Color(0x88B0BEC5)
                    }
                    drawTube(l, tube, x, top, outline, if (danger || i == state.selected) l.tubeW * 0.09f else l.tubeW * 0.05f)
                }

                // The stream from a tipped tube into its target.
                for (p in state.pours) {
                    if (p.back >= 0f || tilt(p) < 0.85f) continue
                    val from = pourMouth(l, p)
                    val to = Offset(l.centerX(p.to), l.surfaceY(p.to, state.tubes[p.to].size))
                    val mid = Offset(to.x, from.y)
                    val path = Path().apply { moveTo(from.x, from.y); quadraticTo(mid.x, mid.y, to.x, to.y) }
                    val wobble = 1f + 0.12f * sin(time * 30.0).toFloat()
                    drawPath(path, liquid(p.color), style = Stroke(width = l.tubeW * 0.18f * wobble, cap = StrokeCap.Round))
                }

                for (e in state.effects) {
                    val u = (e.age / OverflowState.EFFECT_TIME).coerceIn(0f, 1f)
                    val cx = l.centerX(e.tube)
                    when (e.kind) {
                        OverflowState.Effect.Kind.CLEAR -> {
                            // The liquid drains away inside the tube's own shape.
                            val x = cx - l.tubeW / 2f
                            val h = l.unitH * OverflowState.CAPACITY * (1f - ease(u))
                            clipPath(tubePath(l, x, l.top(e.tube))) {
                                drawRect(liquid(e.color), Offset(x, l.bottom(e.tube) - h), Size(l.tubeW, h + 1f))
                            }
                            val layout = measurer.measure(
                                "+${e.points}",
                                TextStyle(color = Color(0xFFFFF59D).copy(alpha = 1f - u * 0.7f), fontSize = (l.tubeW * 0.5f / density / fontScale).sp, fontWeight = FontWeight.Bold),
                            )
                            drawText(layout, topLeft = Offset(cx - layout.size.width / 2f, l.top(e.tube) - layout.size.height - l.unitH * u))
                        }
                        OverflowState.Effect.Kind.SPILL -> {
                            for (k in 0 until 8) {
                                val a = PI * (k / 7.0)
                                val d = l.tubeW * (0.3f + 1.4f * ease(u))
                                val c = Offset(cx - (cos(a) * d).toFloat(), l.top(e.tube) - (sin(a) * d).toFloat() * 0.6f + l.unitH * u * u * 2f)
                                drawCircle(liquid(e.color).copy(alpha = 1f - u), l.tubeW * 0.12f, c)
                            }
                        }
                    }
                }
            }
        }

        if (state.isGameOver.also { frame }) {
            Text(
                (if (state.zen) "All full!" else "Overflow!") + "\n${state.score} points" + (if (newBest) "  New best!" else "") +
                    (if (state.zen) "" else BotScores.verdictLine(Game.OVERFLOW.name, state.score)) + "\nTap to play again",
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

@Composable
private fun ModeChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        label,
        color = if (selected) Color(0xFF12161F) else Color(0xFFCFD8DC),
        fontSize = 14.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .background(if (selected) Color(0xFF26C6DA) else Color(0xFF263238), RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    )
}
