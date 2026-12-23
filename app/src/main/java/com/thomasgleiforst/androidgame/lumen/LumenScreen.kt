package com.thomasgleiforst.androidgame.lumen

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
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
import com.thomasgleiforst.androidgame.lumen.LumenState.Companion.CRYSTAL
import com.thomasgleiforst.androidgame.lumen.LumenState.Companion.DX
import com.thomasgleiforst.androidgame.lumen.LumenState.Companion.DY
import com.thomasgleiforst.androidgame.lumen.LumenState.Companion.MINE
import com.thomasgleiforst.androidgame.lumen.LumenState.Companion.MIRROR
import com.thomasgleiforst.androidgame.lumen.LumenState.Companion.SPLITTER
import com.thomasgleiforst.androidgame.lumen.LumenState.Companion.WALL
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.sin

private val background = Color(0xFF0E1220)
private val tile = Color(0xFF1A2033)
private val beamGlow = Color(0x66FF5252)
private val beamCore = Color(0xFFFFCDD2)
private val accent = Color(0xFFFFCA28)

/** The grid, with a cell of room around it for the laser. */
private class Layout(width: Float, height: Float, val n: Int) {
    val cell = min(width, height) / (n + 1.3f)
    val left = (width - cell * n) / 2f
    val top = (height - cell * n) / 2f
    fun center(x: Int, y: Int) = Offset(left + cell * (x + 0.5f), top + cell * (y + 0.5f))
    fun cellAt(p: Offset): Pair<Int, Int> = floor((p.x - left) / cell).toInt() to floor((p.y - top) / cell).toInt()
}

/** Mirror angles on screen, so a tap swings the mirror round instead of snapping. */
private class Angles {
    var board = -1
    var values = FloatArray(0)

    fun update(state: LumenState, dt: Float) {
        val n = state.size * state.size
        if (board != state.board || values.size != n) {
            board = state.board
            values = FloatArray(n) { target(state.orient[it]) }
            return
        }
        for (i in 0 until n) {
            // Always swing forwards, a quarter turn per tap.
            var diff = (target(state.orient[i]) - values[i]).mod(180f)
            if (diff > 179.5f) diff = 0f
            values[i] += diff * min(1f, dt * 16f)
            if (diff < 0.5f) values[i] = target(state.orient[i])
        }
    }

    // '/' runs up to the right, so it sits at -45° on screen; '\' at +45°.
    private fun target(orient: Int) = if (orient == 0) -45f else 45f
}

@Composable
fun LumenScreen(state: LumenState, onExit: () -> Unit) {
    val scores = rememberHighScores()
    var best by remember { mutableIntStateOf(scores.best(Game.LUMEN.name)) }
    var newBest by remember { mutableStateOf(false) }
    // Every board ever solved in Zen mode.
    var zenTotal by remember { mutableIntStateOf(scores.best(LumenState.ZEN_SOLVED_KEY)) }
    val angles = remember { Angles() }
    val frame by rememberGameLoop { dt ->
        val wasOver = state.isGameOver
        state.update(dt)
        angles.update(state, dt)
        if (!wasOver && state.isGameOver && !state.zen) {
            val previous = best
            best = scores.submit(Game.LUMEN.name, state.score)
            newBest = best > previous
        }
    }
    // Bumped on skip, so the header redraws even before the clock has started.
    var taps by remember { mutableIntStateOf(0) }

    // Restarting mid-run still counts the score so far. Zen boards are counted as they're solved.
    val restart = {
        if (!state.isGameOver && !state.zen) best = scores.submit(Game.LUMEN.name, state.score)
        state.reset()
        taps++
        newBest = false
    }

    GameFrame(
        onExit, background = background, game = state, onRestart = restart,
        restartNote = {
            if (state.zen) "Boards you've solved stay in your total."
            else "Your score so far still counts towards your best."
        },
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            frame
            taps
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (state.zen) {
                    Column {
                        Text("${state.solvedCount}", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                        Text("Solved this run", color = Color(0xFFB0BEC5), fontSize = 14.sp)
                    }
                    Spacer(Modifier.width(20.dp))
                    Column {
                        Text("$zenTotal", color = accent, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                        Text("Solved ever · Level ${state.level}", color = Color(0xFFB0BEC5), fontSize = 14.sp)
                    }
                } else Row(verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text("${state.score}", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                    // The best counts the run in progress, so it climbs as soon as you pass it.
                    val shownBest = maxOf(best, state.score)
                    Text(
                        (if (state.score > best && best > 0) "New best!" else "Best $shownBest") +
                            "  ·  " + BotScores.bar(Game.LUMEN.name, state.score),
                        color = if (state.score > best && best > 0) Color(0xFFFFF59D) else Color(0xFFB0BEC5), fontSize = 14.sp,
                    )
                }
                Spacer(Modifier.width(20.dp))
                Column {
                    val t = state.timeLeft
                    Text(
                        if (t < 10f) "%.1fs".format(t) else "${t.toInt()}s",
                        color = if (t < 10f && state.started) Color(0xFFFF5252) else accent,
                        fontSize = 26.sp, fontWeight = FontWeight.Bold,
                    )
                    Text("Level ${state.level}", color = Color(0xFFB0BEC5), fontSize = 14.sp)
                }
                }
            }
            if (!state.started) {
                // Pick a mode before the first tap.
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ModeChip("Timed", !state.zen) { state.zen = false; taps++ }
                    Spacer(Modifier.width(8.dp))
                    ModeChip("Zen", state.zen) { state.zen = true; taps++ }
                }
            }
            Spacer(Modifier.height(6.dp))
            // The clock as a bar, full at a minute.
            if (!state.zen) Box(
                Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .background(Color(0xFF263238), RoundedCornerShape(50))
            ) {
                val t = state.timeLeft
                Box(
                    Modifier
                        .fillMaxWidth((t / 60f).coerceIn(0f, 1f))
                        .fillMaxHeight()
                        .background(if (t < 10f) Color(0xFFFF5252) else accent, RoundedCornerShape(50))
                )
            }
            Spacer(Modifier.height(6.dp))
            val solving = state.solving
            val hint = when {
                solving && state.zen -> if (state.lastPerfect) "Perfect! In par." else "Solved!"
                solving && state.lastPerfect -> "Perfect! +${state.lastPoints}  +${state.lastBonus.toInt()}s"
                solving -> "Solved! +${state.lastPoints}  +${state.lastBonus.toInt()}s"
                !state.started && state.zen -> "Zen: no clock, no end, free skips.\nEvery board you solve adds to your total."
                !state.started -> "Tap a mirror to turn it. Light every crystal ◆\nThe clock starts on your first tap."
                else -> "Crystals ${state.crystalsLit}/${state.crystalsTotal}   Moves ${state.moves}   Par ${state.par}" + when {
                    state.mineLit -> "\nA mine is lit! Steer the beam away."
                    state.zen -> ""
                    else -> "\nSolve in par for double points."
                }
            }
            Text(
                hint,
                color = when {
                    solving -> Color(0xFFFFF59D)
                    state.mineLit -> Color(0xFFFF8A80)
                    else -> Color(0xFFCFD8DC)
                },
                fontSize = if (solving) 20.sp else 13.sp,
                fontWeight = if (solving) FontWeight.Bold else FontWeight.Normal,
                textAlign = TextAlign.Center,
                modifier = Modifier.height(42.dp),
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
                            val l = Layout(size.width.toFloat(), size.height.toFloat(), state.size)
                            val (x, y) = l.cellAt(pos)
                            if (state.tap(x, y)) {
                                taps++
                                if (state.zen && state.solving) {
                                    zenTotal = scores.submit(LumenState.ZEN_SOLVED_KEY, scores.best(LumenState.ZEN_SOLVED_KEY) + 1)
                                }
                            }
                        }
                    }
            ) {
                frame
                drawBoard(state, Layout(size.width, size.height, state.size), angles, frame / 1_000_000_000.0)
            }

            Spacer(Modifier.height(8.dp))
            val canSkip = !state.solving && !state.isGameOver
            Text(
                if (state.zen) "Skip board" else "Skip board  −${LumenState.SKIP_COST.toInt()}s",
                color = if (canSkip) Color(0xFFCFD8DC) else Color(0xFF546E7A),
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .background(Color(0xFF263238), RoundedCornerShape(50))
                    .clickable(enabled = canSkip) { state.skip(); taps++ }
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }

        if (state.isGameOver.also { frame }) {
            Text(
                "Time's up!\n${state.score} points" + (if (newBest) "  New best!" else "") + "\nReached level ${state.level}" +
                    BotScores.verdictLine(Game.LUMEN.name, state.score) + "\nTap to play again",
                color = Color.White,
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .align(Alignment.Center)
                    .background(Color(0xCC0E1220), RoundedCornerShape(16.dp))
                    .padding(20.dp),
            )
        }

        if (state.paused.also { frame }) PausedOverlay { state.paused = false }
    }
}

private fun DrawScope.drawBoard(state: LumenState, l: Layout, angles: Angles, time: Double) {
    val n = state.size
    val c = l.cell
    val glow = beamPulse(time)

    // Tiles.
    for (y in 0 until n) for (x in 0 until n) drawCell(l.center(x, y), c, state.fixed[state.index(x, y)])

    // The beam: half a cell in to each centre it enters, half a cell out each way it leaves.
    val beam = Path()
    val emitter = l.center(state.emitterX, state.emitterY)
    val entry = emitter + Offset(DX[state.emitterDir] * c * 0.5f, DY[state.emitterDir] * c * 0.5f)
    beam.moveTo(emitter.x, emitter.y); beam.lineTo(entry.x, entry.y)
    for (y in 0 until n) for (x in 0 until n) {
        val i = state.index(x, y)
        val mid = l.center(x, y)
        for (d in 0 until 4) {
            if (state.beamIn[i] and (1 shl d) != 0) {
                val from = mid - Offset(DX[d] * c * 0.5f, DY[d] * c * 0.5f)
                beam.moveTo(from.x, from.y); beam.lineTo(mid.x, mid.y)
            }
            if (state.beamOut[i] and (1 shl d) != 0) {
                val to = mid + Offset(DX[d] * c * 0.5f, DY[d] * c * 0.5f)
                beam.moveTo(mid.x, mid.y); beam.lineTo(to.x, to.y)
            }
        }
    }
    drawBeam(beam, c, glow)
    drawLaser(emitter, c)

    // Pieces.
    for (y in 0 until n) for (x in 0 until n) {
        val i = state.index(x, y)
        val mid = l.center(x, y)
        val lit = state.beamIn[i] != 0
        val angle = angles.values.getOrElse(i) { 0f }
        when (state.kind[i]) {
            WALL -> drawWall(mid, c)
            MIRROR -> drawMirror(mid, c, angle, splitter = false, fixed = state.fixed[i])
            SPLITTER -> drawMirror(mid, c, angle, splitter = true, fixed = state.fixed[i])
            CRYSTAL -> drawCrystal(mid, c, lit, glow)
            MINE -> drawMine(mid, c, lit, time)
        }
    }

    // Solved: every crystal flares.
    if (state.solving) {
        val u = (state.solveTimer / LumenState.SOLVE_PAUSE).coerceIn(0f, 1f)
        for (i in 0 until n * n) {
            if (state.kind[i] != CRYSTAL) continue
            val mid = l.center(i % n, i / n)
            drawFlare(mid, c, u)
        }
    }
}

// The pieces below are drawn centred on mid in a cell of size c. The tutorial draws with them too.

/** How brightly the beam and lit crystals glow at [time]. */
internal fun beamPulse(time: Double) = 0.75f + 0.25f * sin(time * 6.0).toFloat()

/** An empty cell. Bolted pieces get a frame, so they read as locked rather than as something to pick. */
internal fun DrawScope.drawCell(mid: Offset, c: Float, fixed: Boolean) {
    drawRoundRect(if (fixed) Color(0xFF151A29) else tile, mid - Offset(c * 0.46f, c * 0.46f), Size(c * 0.92f, c * 0.92f), CornerRadius(c * 0.12f))
    if (fixed) drawRoundRect(Color(0xFF607D8B), mid - Offset(c * 0.43f, c * 0.43f), Size(c * 0.86f, c * 0.86f), CornerRadius(c * 0.1f), style = Stroke(width = c * 0.035f))
}

internal fun DrawScope.drawBeam(beam: Path, c: Float, glow: Float) {
    drawPath(beam, beamGlow.copy(alpha = beamGlow.alpha * glow), style = Stroke(width = c * 0.22f, cap = StrokeCap.Round))
    drawPath(beam, Color(0xFFFF5252), style = Stroke(width = c * 0.09f, cap = StrokeCap.Round))
    drawPath(beam, beamCore, style = Stroke(width = c * 0.035f, cap = StrokeCap.Round))
}

internal fun DrawScope.drawLaser(mid: Offset, c: Float) {
    val half = c * 0.3f
    drawRoundRect(Color(0xFF37474F), mid - Offset(half, half), Size(half * 2, half * 2), CornerRadius(c * 0.1f))
    drawCircle(Color(0xFFFF5252), c * 0.14f, mid)
    drawCircle(Color.White, c * 0.06f, mid)
}

internal fun DrawScope.drawWall(mid: Offset, c: Float) {
    drawRoundRect(Color(0xFF455A64), mid - Offset(c * 0.42f, c * 0.42f), Size(c * 0.84f, c * 0.84f), CornerRadius(c * 0.1f))
    drawRoundRect(Color(0xFF37474F), mid - Offset(c * 0.3f, c * 0.3f), Size(c * 0.6f, c * 0.6f), CornerRadius(c * 0.06f))
}

/** A mirror or splitter at [angle] degrees. */
internal fun DrawScope.drawMirror(mid: Offset, c: Float, angle: Float, splitter: Boolean, fixed: Boolean) {
    val a = angle * (PI / 180.0)
    val r = c * 0.4f
    val dx = (cos(a) * r).toFloat()
    val dy = (sin(a) * r).toFloat()
    val p1 = mid - Offset(dx, dy)
    val p2 = mid + Offset(dx, dy)
    if (!splitter) {
        drawLine(if (fixed) Color(0xFF78909C) else Color(0xFFE0F7FA), p1, p2, strokeWidth = c * 0.1f, cap = StrokeCap.Round)
    } else {
        drawLine(Color(0x5580DEEA), p1, p2, strokeWidth = c * 0.12f, cap = StrokeCap.Round)
        drawLine(
            Color(0xFF80DEEA), p1, p2, strokeWidth = c * 0.06f, cap = StrokeCap.Round,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(c * 0.08f, c * 0.07f)),
        )
    }
    if (fixed) {
        // Bolted down: two rivets in the tile's corners.
        drawCircle(Color(0xFF90A4AE), c * 0.05f, mid + Offset(-c * 0.32f, -c * 0.32f))
        drawCircle(Color(0xFF90A4AE), c * 0.05f, mid + Offset(c * 0.32f, c * 0.32f))
    } else {
        drawCircle(Color(0xFF546E7A), c * 0.06f, mid)
    }
}

internal fun DrawScope.drawCrystal(mid: Offset, c: Float, lit: Boolean, glow: Float) {
    val r = c * 0.26f
    val gem = Path().apply {
        moveTo(mid.x, mid.y - r); lineTo(mid.x + r * 0.75f, mid.y); lineTo(mid.x, mid.y + r); lineTo(mid.x - r * 0.75f, mid.y); close()
    }
    if (lit) {
        drawCircle(Color(0xFFFFF59D).copy(alpha = 0.35f * glow), c * 0.42f, mid)
        drawPath(gem, Color(0xFFFFF176))
        drawPath(gem, Color.White, style = Stroke(width = c * 0.03f))
    } else {
        drawPath(gem, Color(0x334DD0E1))
        drawPath(gem, Color(0xFF4DD0E1), style = Stroke(width = c * 0.04f))
    }
}

internal fun DrawScope.drawMine(mid: Offset, c: Float, lit: Boolean, time: Double) {
    val r = c * 0.2f
    val body = if (lit) Color(0xFFFF1744).copy(alpha = 0.6f + 0.4f * sin(time * 16.0).toFloat().coerceAtLeast(0f)) else Color(0xFF7B2B2B)
    for (k in 0 until 8) {
        val a = k * PI / 4
        val o = Offset(cos(a).toFloat(), sin(a).toFloat())
        drawLine(body, mid + o * r, mid + o * (r * 1.55f), strokeWidth = c * 0.05f, cap = StrokeCap.Round)
    }
    drawCircle(body, r, mid)
    drawCircle(Color(0xFF1A2033), r * 0.35f, mid)
}

/** The ring that spreads from each crystal when a board is solved, [u] from 0 to 1. */
internal fun DrawScope.drawFlare(mid: Offset, c: Float, u: Float) =
    drawCircle(Color(0xFFFFF59D).copy(alpha = 0.6f * (1f - u)), c * (0.3f + 0.6f * u), mid, style = Stroke(width = c * 0.06f))

@Composable
private fun ModeChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        label,
        color = if (selected) background else Color(0xFFCFD8DC),
        fontSize = 14.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .background(if (selected) accent else Color(0xFF263238), RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    )
}
