package com.thomasgleiforst.androidgame.ricochet

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerId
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
import com.thomasgleiforst.androidgame.common.PausedOverlay
import com.thomasgleiforst.androidgame.common.rememberGameLoop
import com.thomasgleiforst.androidgame.common.rememberHighScores
import com.thomasgleiforst.androidgame.ricochet.RicochetState.Companion.COLS
import com.thomasgleiforst.androidgame.ricochet.RicochetState.Companion.ROWS
import com.thomasgleiforst.androidgame.ricochet.RicochetState.Effect
import com.thomasgleiforst.androidgame.ricochet.RicochetState.Kind
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

internal val RicochetBack = Color(0xFF12141F)
internal val RicochetField = Color(0xFF1A1E2E)
internal val BallColor = Color(0xFFFFF3E0)
private val Ink = Color(0xFF161925)
private val ExtraBall = Color(0xFF69F0AE)
private val Laser = Color(0xFF40C4FF)
private val Split = Color(0xFFE1BEE7)
private val Danger = Color(0xFFFF5252)

private val heatColors = listOf(Color(0xFF4DB6AC), Color(0xFFAED581), Color(0xFFFFD54F), Color(0xFFFF8A65), Color(0xFFF06292))

/** A brick's colour: teal when nearly gone, through yellow, to pink for the toughest. */
internal fun heatColor(heat: Float): Color {
    val at = heat.coerceIn(0f, 1f) * (heatColors.size - 1)
    val i = at.toInt().coerceAtMost(heatColors.size - 2)
    return lerp(heatColors[i], heatColors[i + 1], at - i)
}

private fun DrawScope.centred(measurer: TextMeasurer, text: String, at: Offset, px: Float, color: Color) {
    val layout = measurer.measure(text, TextStyle(color = color, fontSize = (px / density / fontScale).sp, fontWeight = FontWeight.Bold))
    drawText(layout, topLeft = at - Offset(layout.size.width / 2f, layout.size.height / 2f))
}

/** The brick in a cell [cell] pixels wide with its top left corner at [at], showing the [hp] hits it has left. */
internal fun DrawScope.drawBrick(measurer: TextMeasurer, kind: Kind, hp: Int, heat: Float, at: Offset, cell: Float) {
    val color = heatColor(heat)
    val shape = RicochetState.shapeOf(kind)
    val n = shape.size / 2
    val mid = Offset((0 until n).map { shape[it * 2] }.average().toFloat(), (0 until n).map { shape[it * 2 + 1] }.average().toFloat())
    // Drawn a little smaller than the cell, with a thick rounded outline to soften the corners.
    val edge = cell * 0.12f
    val inset = if (n == 3) 0.74f else 0.84f
    val path = Path().apply {
        for (i in 0 until n) {
            val x = at.x + (mid.x + (shape[i * 2] - mid.x) * inset) * cell
            val y = at.y + (mid.y + (shape[i * 2 + 1] - mid.y) * inset) * cell
            if (i == 0) moveTo(x, y) else lineTo(x, y)
        }
        close()
    }
    val bomb = kind == Kind.BOMB
    drawPath(path, if (bomb) Ink else color)
    drawPath(path, color, style = Stroke(edge, join = StrokeJoin.Round))
    val center = at + mid * cell
    if (bomb) {
        // A burst behind the number marks the bricks that blow up.
        for (k in 0 until 8) {
            val a = PI.toFloat() * k / 4f
            val dir = Offset(cos(a), sin(a))
            drawLine(color.copy(alpha = 0.75f), center + dir * (cell * 0.25f), center + dir * (cell * 0.34f), cell * 0.06f, StrokeCap.Round)
        }
    }
    val digits = "$hp".length
    val size = cell * (if (n == 3) 0.3f else 0.38f) * (if (digits > 2) 0.8f else 1f)
    centred(measurer, "$hp", center, size, if (bomb) Color.White else Ink)
}

/** A pickup centred on [at], in cells [cell] pixels wide. It breathes gently with [time]. */
internal fun DrawScope.drawPickup(kind: Kind, at: Offset, cell: Float, time: Double, used: Boolean = false) {
    val r = cell * RicochetState.PICKUP_RADIUS * (1f + 0.06f * sin(time * 4.0).toFloat())
    val color = when (kind) { Kind.EXTRA_BALL -> ExtraBall; Kind.SPLIT -> Split; else -> Laser }.copy(alpha = if (used) 0.55f else 1f)
    val line = cell * 0.05f
    drawCircle(color.copy(alpha = 0.15f), r, at)
    drawCircle(color, r, at, style = Stroke(line))
    val a = r * 0.55f
    fun arrow(to: Offset) {
        val d = to / to.getDistance()
        val side = Offset(-d.y, d.x)
        drawLine(color, at, at + to, line, StrokeCap.Round)
        drawLine(color, at + to, at + to - d * (a * 0.45f) + side * (a * 0.45f), line, StrokeCap.Round)
        drawLine(color, at + to, at + to - d * (a * 0.45f) - side * (a * 0.45f), line, StrokeCap.Round)
    }
    when (kind) {
        Kind.EXTRA_BALL -> {
            drawLine(color, at - Offset(a, 0f), at + Offset(a, 0f), line * 1.4f, StrokeCap.Round)
            drawLine(color, at - Offset(0f, a), at + Offset(0f, a), line * 1.4f, StrokeCap.Round)
        }
        Kind.LASER_ROW -> { arrow(Offset(a, 0f)); arrow(Offset(-a, 0f)) }
        Kind.LASER_COLUMN -> { arrow(Offset(0f, a)); arrow(Offset(0f, -a)) }
        else -> {
            drawLine(color, at, at + Offset(0f, a), line, StrokeCap.Round)
            arrow(Offset(a * 0.75f, -a * 0.75f)); arrow(Offset(-a * 0.75f, -a * 0.75f))
        }
    }
}

internal fun DrawScope.drawBall(at: Offset, cell: Float) = drawCircle(BallColor, cell * RicochetState.RADIUS, at)

/** The dotted line a shot will follow, fading out after its first bounce. [path] is in pixels. */
internal fun DrawScope.drawAim(path: List<Offset>, cell: Float) {
    val gap = cell * 0.32f
    var along = gap
    path.zipWithNext().forEachIndexed { leg, (a, b) ->
        val length = (b - a).getDistance()
        while (along < length) {
            val fade = if (leg == 0) 0.85f else 0.7f * (1f - along / length)
            drawCircle(BallColor.copy(alpha = fade.coerceIn(0f, 1f)), cell * 0.05f, a + (b - a) * (along / length))
            along += gap
        }
        along -= length
    }
    // Where the ball will be when it first touches something.
    if (path.size > 2) drawCircle(BallColor.copy(alpha = 0.7f), cell * RicochetState.RADIUS, path[1], style = Stroke(cell * 0.03f))
}

/** A brick bursting into bits, [u] from 0 to 1. */
internal fun DrawScope.drawBreak(at: Offset, cell: Float, color: Color, u: Float) {
    val out = 1f - (1f - u) * (1f - u)
    for (k in 0 until 8) {
        val a = PI.toFloat() * (k + 0.5f) / 4f
        val s = cell * 0.17f * (1f - u)
        val c = at + Offset(cos(a), sin(a) + u * 0.5f) * (cell * (0.25f + 0.55f * out))
        drawRect(color.copy(alpha = 1f - u), c - Offset(s / 2f, s / 2f), Size(s, s))
    }
}

/** A bomb's blast over the cells around it, [u] from 0 to 1. */
internal fun DrawScope.drawBlast(at: Offset, cell: Float, u: Float) {
    val r = cell * 1.6f * (1f - (1f - u) * (1f - u))
    drawCircle(Color(0xFFFFAB40).copy(alpha = 0.35f * (1f - u)), r, at)
    drawCircle(Color(0xFFFFE0B2).copy(alpha = 1f - u), r, at, style = Stroke(cell * 0.1f * (1f - u)))
}

/** A laser firing from [from] to [to], fading as [u] goes from 0 to 1. */
internal fun DrawScope.drawLaser(from: Offset, to: Offset, cell: Float, u: Float) {
    val fade = (1f - u * 2.5f).coerceAtLeast(0f)
    if (fade <= 0f) return
    drawLine(Laser.copy(alpha = 0.35f * fade), from, to, cell * 0.3f)
    drawLine(Color.White.copy(alpha = fade), from, to, cell * 0.07f)
}

/** Where the field sits in the play area, shared by drawing and touch. */
private class Layout(width: Float, height: Float) {
    val cell = min(width / COLS, height / ROWS)
    val left = (width - cell * COLS) / 2f
    val top = (height - cell * ROWS) / 2f
    fun at(x: Float, y: Float) = Offset(left + x * cell, top + y * cell)
    fun x(px: Float) = (px - left) / cell
    fun y(px: Float) = (px - top) / cell
}

/** How wide the column beside the field is on a wide screen. */
private val SIDE = 190.dp

/** Drag to aim and let go to launch. Dragging down to the balls cancels. */
@Composable
fun RicochetScreen(state: RicochetState, onExit: () -> Unit) {
    val scores = rememberHighScores()
    val key = Game.RICOCHET.name
    var best by remember { mutableIntStateOf(scores.best(key)) }
    var newBest by remember { mutableStateOf(false) }
    // Where the finger is while aiming, in cells.
    var aim by remember { mutableStateOf<Offset?>(null) }
    val frame by rememberGameLoop { dt ->
        val wasOver = state.isGameOver
        state.update(dt)
        if (!wasOver && state.isGameOver) {
            val previous = best
            best = scores.submit(key, state.score)
            newBest = best > previous
        }
    }
    val measurer = rememberTextMeasurer(cacheSize = 64)

    // Restarting mid-run still counts the score so far.
    val restart = {
        if (!state.isGameOver) best = scores.submit(key, state.score)
        state.reset()
        newBest = false
        aim = null
    }

    GameFrame(onExit, background = RicochetBack, game = state, onRestart = restart) {
        // Each part reads the frame counter itself, so it redraws every frame.
        val stats: @Composable () -> Unit = {
            frame
            Column {
                Text("Round ${state.turn}", color = Game.RICOCHET.accent, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text(
                    "${state.ballCount} balls" + if (state.gained > 0) " +${state.gained}" else "",
                    color = Color(0xFFB0BEC5), fontSize = 14.sp,
                )
            }
        }
        val score: @Composable () -> Unit = {
            frame
            Column {
                Text("${state.score}", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                Text("Best $best  ·  ${BotScores.bar(key, state.score)}", color = Color(0xFFB0BEC5), fontSize = 14.sp)
            }
        }
        val hint: @Composable () -> Unit = {
            frame
            if (state.canRecall) {
                Button(
                    onClick = { state.recall() },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2B3147), contentColor = Color.White),
                ) { Text("Call balls back" + if (state.speedUp > 1) "  ·  ${state.speedUp}x speed" else "") }
            } else {
                Text(
                    when {
                        state.flying && state.streak > 1 -> "${state.streak} bricks in one volley!"
                        state.flying || state.isGameOver -> ""
                        state.inDanger -> "Watch out! A brick is about to reach the balls."
                        state.turn == 1 -> "Drag to aim, let go to launch."
                        else -> "Drag back down to cancel a shot."
                    },
                    color = if (state.inDanger && !state.flying && !state.isGameOver) Color(0xFFFF8A80) else Color(0xFFB0BEC5),
                    fontSize = 14.sp,
                    textAlign = TextAlign.Center,
                )
            }
        }
        val field: @Composable (Modifier) -> Unit = { modifier ->
            Canvas(
                modifier
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            val l = Layout(size.width.toFloat(), size.height.toFloat())
                            if (state.isGameOver) {
                                // Only a fresh tap starts over, not the end of an old touch.
                                if (waitForLift(down.id) != null) restart()
                                return@awaitEachGesture
                            }
                            fun cells(p: Offset) = Offset(l.x(p.x), l.y(p.y))
                            aim = cells(down.position)
                            val end = waitForLift(down.id) { aim = cells(it) }
                            aim = null
                            if (end != null) cells(end).let { state.launch(it.x, it.y) }
                        }
                    }
            ) {
                frame
                val l = Layout(size.width, size.height)
                val cell = l.cell
                val time = frame / 1_000_000_000.0
                drawRoundRect(RicochetField, l.at(0f, 0f), Size(cell * COLS, cell * ROWS), CornerRadius(cell * 0.12f))
                // Bricks that cross this line end the run. It lights up when one is next to it.
                val danger = state.inDanger && !state.isGameOver
                val lineColor = if (danger) Danger.copy(alpha = 0.6f + 0.4f * sin(time * 6.0).toFloat()) else Color(0xFF39405A)
                drawLine(lineColor, l.at(0f, ROWS - 1f), l.at(COLS.toFloat(), ROWS - 1f), cell * (if (danger) 0.06f else 0.03f))

                for (r in 0 until ROWS) for (c in 0 until COLS) {
                    val item = state[c, r] ?: continue
                    val y = r - state.slide
                    if (item.kind.isBrick) drawBrick(measurer, item.kind, item.hp, state.heat(item.hp), l.at(c.toFloat(), y), cell)
                    else drawPickup(item.kind, l.at(c + 0.5f, y + 0.5f), cell, time + c, item.used)
                }

                val finger = aim
                if (finger != null && !state.flying && !state.isGameOver && !state.paused) {
                    state.aimAt(finger.x, finger.y)?.let { dir -> drawAim(state.preview(dir).map { l.at(it.first, it.second) }, cell) }
                }

                // The balls waiting to leave, and the ones already back at the next launch spot.
                val waiting = if (state.flying) state.toLaunch else state.ballCount
                if (waiting > 0) {
                    drawBall(l.at(state.launchX, RicochetState.LAUNCH_Y), cell)
                    val side = if (state.launchX > COLS / 2f) -0.55f else 0.55f
                    centred(measurer, "x$waiting", l.at(state.launchX + side, RicochetState.LAUNCH_Y - 0.12f), cell * 0.3f, BallColor)
                }
                if (state.flying && state.nextLaunchX >= 0f) drawBall(l.at(state.nextLaunchX, RicochetState.LAUNCH_Y), cell)
                state.balls.forEach { drawBall(l.at(it.x, it.y), cell) }

                for (e in state.effects) {
                    val u = (e.age / RicochetState.EFFECT_TIME).coerceIn(0f, 1f)
                    val at = l.at(e.x, e.y)
                    when (e.kind) {
                        Effect.Type.BREAK -> {
                            drawBreak(at, cell, heatColor(e.color), u)
                            centred(measurer, "+${e.points}", at - Offset(0f, cell * 0.5f * u), cell * 0.3f, Color(0xFFFFF59D).copy(alpha = 1f - u))
                        }
                        Effect.Type.BLAST -> drawBlast(at, cell, u)
                        Effect.Type.LASER_ROW -> drawLaser(l.at(0f, e.y), l.at(COLS.toFloat(), e.y), cell, u)
                        Effect.Type.LASER_COLUMN -> drawLaser(l.at(e.x, 0f), l.at(e.x, ROWS.toFloat()), cell, u)
                        Effect.Type.BALL -> centred(measurer, "+1 ball", at - Offset(0f, cell * 0.6f * u), cell * 0.28f, ExtraBall.copy(alpha = 1f - u))
                        Effect.Type.CLEAR -> centred(measurer, "All clear! +${e.points}", at, cell * 0.6f, Color(0xFFFFF59D).copy(alpha = 1f - u * u))
                    }
                }
            }
        }

        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 12.dp, vertical = 16.dp),
        ) {
            // Room for the Menu button on the right. With space to spare, the field stays in the middle.
            val right = if (maxWidth > 700.dp) SIDE else 80.dp
            if (maxWidth > maxHeight) {
                // The field is tall, so on a wide screen everything else goes beside it.
                Row(Modifier.fillMaxSize()) {
                    Column(Modifier.width(SIDE).fillMaxHeight()) {
                        score()
                        Spacer(Modifier.height(10.dp))
                        stats()
                        Spacer(Modifier.weight(1f))
                        hint()
                    }
                    field(Modifier.weight(1f).fillMaxHeight())
                    Spacer(Modifier.width(right))
                }
            } else {
                Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(Modifier.fillMaxWidth().padding(end = 76.dp), verticalAlignment = Alignment.CenterVertically) {
                        score()
                        Spacer(Modifier.width(14.dp))
                        stats()
                    }
                    Spacer(Modifier.height(10.dp))
                    field(Modifier.fillMaxWidth().weight(1f))
                    // Always the same height, so the field doesn't jump when the button comes and goes.
                    Box(Modifier.fillMaxWidth().height(56.dp), contentAlignment = Alignment.Center) { hint() }
                }
            }
        }

        if (state.isGameOver.also { frame }) {
            // The field is busy, so the result gets a panel of its own to stay readable.
            Text(
                "They got through!\n${state.score} points" + (if (newBest) "  New best!" else "") +
                    BotScores.verdictLine(key, state.score) + "\nTap to play again",
                color = Color.White,
                fontSize = 26.sp,
                lineHeight = 34.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(20.dp)
                    .background(Color(0xE612141F), RoundedCornerShape(20.dp))
                    .padding(horizontal = 22.dp, vertical = 18.dp),
            )
        }

        if (state.paused.also { frame }) PausedOverlay { state.paused = false }
    }
}

/** Follows the finger [id] until it lifts, and returns where. Null if the touch was cancelled. */
private suspend fun AwaitPointerEventScope.waitForLift(id: PointerId, onMove: (Offset) -> Unit = {}): Offset? {
    while (true) {
        val change = awaitPointerEvent().changes.firstOrNull { it.id == id } ?: return null
        if (!change.pressed) return if (change.isConsumed) null else change.position
        onMove(change.position)
        change.consume()
    }
}
