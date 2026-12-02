package com.thomasgleiforst.androidgame.overflow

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

/** Where everything sits on the play area, shared by drawing and tap handling. */
private class Layout(width: Float, height: Float, tubes: Int) {
    val slot = min(width / tubes, height / 4.2f)
    val tubeW = slot * 0.68f
    val unitH = tubeW * 1.05f
    val neck = tubeW * 0.45f
    val tubeH = unitH * OverflowState.CAPACITY + neck
    val pipeH = slot * 1.3f
    val left = (width - slot * tubes) / 2f
    private val total = pipeH + tubeH
    val pipeY = (height - total) / 2f + slot * 0.25f
    val tubeTop = (height - total) / 2f + pipeH
    val tubeBottom = tubeTop + tubeH

    fun centerX(i: Float) = left + slot * (i + 0.5f)

    /** Top of the liquid in a tube holding [count] blobs. */
    fun surfaceY(count: Int) = tubeBottom - unitH * count

    fun tubeAt(x: Float, y: Float, tubes: Int): Int {
        if (y < tubeTop - unitH || y > tubeBottom + unitH * 0.5f) return -1
        val i = ((x - left) / slot).toInt()
        return if (x >= left && i in 0 until tubes) i else -1
    }
}

private fun ease(u: Float) = 1f - (1f - u) * (1f - u)

/** How far a pouring tube has tipped, 0 to 1: over on the way in, back upright once done. */
private fun tilt(p: OverflowState.Pour): Float =
    if (p.back >= 0f) 1f - ease((p.back / OverflowState.RETURN_TIME).coerceIn(0f, 1f))
    else ease((p.age / OverflowState.POUR_START).coerceIn(0f, 1f))

/** Where a pouring tube's mouth is: raised and shifted towards the target, just short of it. */
private fun pourMouth(l: Layout, p: OverflowState.Pour): Offset {
    val t = tilt(p)
    val gap = l.centerX(p.to.toFloat()) - l.centerX(p.from.toFloat())
    val sign = if (gap > 0f) 1f else -1f
    val dx = gap - sign * l.tubeW * 0.45f
    return Offset(l.centerX(p.from.toFloat()) + dx * t, l.tubeTop - (l.unitH * 1.6f) * t)
}

/** A tube with its liquid, bottom to top. */
private fun DrawScope.drawTube(l: Layout, tube: List<Int>, x: Float, top: Float, lift: Float, outline: Color, stroke: Float) {
    val shape = RoundRect(x, top, x + l.tubeW, top + l.tubeH, CornerRadius(l.tubeW * 0.12f), CornerRadius(l.tubeW * 0.12f), CornerRadius(l.tubeW / 2f), CornerRadius(l.tubeW / 2f))
    val path = Path().apply { addRoundRect(shape) }
    drawPath(path, Color(0x22FFFFFF))
    clipPath(path) {
        tube.forEachIndexed { k, c ->
            val y = l.tubeBottom - lift - l.unitH * (k + 1)
            drawRect(liquid(c), Offset(x, y), Size(l.tubeW, l.unitH + 1f))
            drawRect(Color.White.copy(alpha = 0.18f), Offset(x + l.tubeW * 0.15f, y), Size(l.tubeW * 0.12f, l.unitH + 1f))
        }
    }
    drawPath(path, outline, style = Stroke(width = stroke))
}

@Composable
fun OverflowScreen(state: OverflowState, onExit: () -> Unit) {
    val scores = rememberHighScores()
    var best by remember { mutableIntStateOf(scores.best(Game.OVERFLOW.name)) }
    var newBest by remember { mutableStateOf(false) }
    // The spout glides between tubes rather than jumping.
    var spout by remember { mutableFloatStateOf(state.dripTube.toFloat()) }
    val frame by rememberGameLoop { dt ->
        val wasOver = state.isGameOver
        state.update(dt)
        spout += (state.dripTube - spout) * min(1f, dt * 9f)
        if (!wasOver && state.isGameOver) {
            val previous = best
            best = scores.submit(Game.OVERFLOW.name, state.score)
            newBest = best > previous
        }
    }
    val measurer = rememberTextMeasurer()

    GameFrame(onExit, background = Color(0xFF12161F)) {
        Column(
            Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            frame
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text("${state.score}", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                    Text("Best $best", color = Color(0xFFB0BEC5), fontSize = 14.sp)
                }
                Spacer(Modifier.width(20.dp))
                Column {
                    Text(
                        "♥".repeat(state.lives) + "♡".repeat((OverflowState.START_LIVES - state.lives).coerceAtLeast(0)),
                        color = Color(0xFFEF5350), fontSize = 22.sp,
                    )
                    Text("Level ${state.level}", color = Color(0xFFB0BEC5), fontSize = 14.sp)
                }
            }
            Spacer(Modifier.height(4.dp))
            val hint = when {
                !state.started -> "Tap a tube, then another to pour.\nFill a tube with one colour to clear it."
                state.combo > 1 -> "Combo x${state.combo}!"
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
                                state.reset()
                                newBest = false
                                spout = state.dripTube.toFloat()
                                return@detectTapGestures
                            }
                            val l = Layout(size.width.toFloat(), size.height.toFloat(), state.tubes.size)
                            val tube = l.tubeAt(pos.x, pos.y, state.tubes.size)
                            when {
                                tube >= 0 -> state.tap(tube)
                                pos.y < l.tubeTop - l.unitH && pos.y > l.pipeY - l.slot -> state.dripNow()
                            }
                        }
                    }
            ) {
                frame
                val n = state.tubes.size
                val l = Layout(size.width, size.height, n)
                val time = frame / 1_000_000_000.0

                // The pipe runs along the top; the spout sits over the tube it will drip into.
                val sx = l.centerX(spout)
                drawLine(Color(0xFF546E7A), Offset(l.left, l.pipeY), Offset(l.left + l.slot * n, l.pipeY), strokeWidth = l.slot * 0.18f, cap = StrokeCap.Round)
                val spoutW = l.tubeW * 0.5f
                val spoutBottom = l.pipeY + l.slot * 0.35f
                drawRoundRect(Color(0xFF78909C), Offset(sx - spoutW / 2f, l.pipeY - l.slot * 0.12f), Size(spoutW, spoutBottom - l.pipeY + l.slot * 0.12f), CornerRadius(spoutW * 0.2f))
                val blobR = l.tubeW * 0.26f
                val dripColor = liquid(state.dripColor)
                if (state.dripFall < 0f) {
                    // Waiting: the blob swells at the spout, ringed by the time left.
                    val left = if (state.started) (state.dripTimer / state.interval).coerceIn(0f, 1f) else 1f
                    val r = blobR * (0.6f + 0.4f * (1f - left))
                    val c = Offset(sx, spoutBottom + blobR)
                    drawCircle(dripColor, r, c)
                    drawArc(
                        Color.White.copy(alpha = 0.7f), -90f, 360f * left, useCenter = false,
                        topLeft = c - Offset(blobR * 1.5f, blobR * 1.5f), size = Size(blobR * 3f, blobR * 3f),
                        style = Stroke(width = blobR * 0.25f),
                    )
                } else {
                    val target = state.tubes[state.dripTube]
                    val endY = l.surfaceY(target.size) - blobR
                    val startY = spoutBottom + blobR
                    val u = state.dripFall.coerceIn(0f, 1f)
                    drawCircle(dripColor, blobR, Offset(l.centerX(state.dripTube.toFloat()), startY + (endY - startY) * u * u))
                }

                // Tubes that are pouring go last, so they tip over their neighbours.
                for (i in (0 until n).sortedBy { t -> state.pours.any { it.from == t } }) {
                    val tube = state.tubes[i]
                    val lift = if (i == state.selected) l.unitH * 0.6f else 0f
                    val x = l.centerX(i.toFloat()) - l.tubeW / 2f
                    val top = l.tubeTop - lift
                    val pour = state.pours.firstOrNull { it.from == i }
                    if (pour != null) {
                        // Lift the tube and tip it about its mouth towards the target.
                        val m = pourMouth(l, pour)
                        val t = tilt(pour)
                        val sign = if (pour.to > pour.from) 1f else -1f
                        withTransform({
                            translate(m.x - l.centerX(i.toFloat()), m.y - l.tubeTop)
                            rotate(sign * 70f * t, Offset(l.centerX(i.toFloat()), l.tubeTop))
                        }) { drawTube(l, tube, x, top, lift, Color.White, l.tubeW * 0.05f) }
                        continue
                    }
                    // A full tube under the spout is about to spill: make it shout.
                    val danger = i == state.dripTube && tube.size >= OverflowState.CAPACITY && state.started
                    val outline = when {
                        danger -> Color(0xFFFF5252).copy(alpha = 0.55f + 0.45f * sin(time * 12.0).toFloat())
                        i == state.selected -> Color.White
                        state.isBusy(i) -> Color(0xCCFFFFFF)
                        else -> Color(0x88B0BEC5)
                    }
                    drawTube(l, tube, x, top, lift, outline, if (danger || i == state.selected) l.tubeW * 0.09f else l.tubeW * 0.05f)
                }

                // The stream from a tipped tube into its target.
                for (p in state.pours) {
                    if (p.back >= 0f || tilt(p) < 0.85f) continue
                    val from = pourMouth(l, p)
                    val to = Offset(l.centerX(p.to.toFloat()), l.surfaceY(state.tubes[p.to].size))
                    val mid = Offset(to.x, from.y)
                    val path = Path().apply { moveTo(from.x, from.y); quadraticTo(mid.x, mid.y, to.x, to.y) }
                    val wobble = 1f + 0.12f * sin(time * 30.0).toFloat()
                    drawPath(path, liquid(p.color), style = Stroke(width = l.tubeW * 0.18f * wobble, cap = StrokeCap.Round))
                }

                for (e in state.effects) {
                    val u = (e.age / OverflowState.EFFECT_TIME).coerceIn(0f, 1f)
                    val cx = l.centerX(e.tube.toFloat())
                    when (e.kind) {
                        OverflowState.Effect.Kind.CLEAR -> {
                            val x = cx - l.tubeW / 2f
                            val h = l.unitH * OverflowState.CAPACITY * (1f - ease(u))
                            drawRect(liquid(e.color).copy(alpha = 1f - u), Offset(x, l.tubeBottom - h), Size(l.tubeW, h))
                            val layout = measurer.measure(
                                "+${e.points}",
                                TextStyle(color = Color(0xFFFFF59D).copy(alpha = 1f - u * 0.7f), fontSize = (l.tubeW * 0.5f / density / fontScale).sp, fontWeight = FontWeight.Bold),
                            )
                            drawText(layout, topLeft = Offset(cx - layout.size.width / 2f, l.tubeTop - layout.size.height - l.unitH * u))
                        }
                        OverflowState.Effect.Kind.SPILL -> {
                            for (k in 0 until 8) {
                                val a = PI * (k / 7.0)
                                val d = l.tubeW * (0.3f + 1.4f * ease(u))
                                val c = Offset(cx - (cos(a) * d).toFloat(), l.tubeTop - (sin(a) * d).toFloat() * 0.6f + l.unitH * u * u * 2f)
                                drawCircle(liquid(e.color).copy(alpha = 1f - u), l.tubeW * 0.12f, c)
                            }
                        }
                    }
                }
            }
        }

        if (state.isGameOver.also { frame }) {
            Text(
                "Overflow!\n${state.score} points" + (if (newBest) "  New best!" else "") + "\nTap to play again",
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
