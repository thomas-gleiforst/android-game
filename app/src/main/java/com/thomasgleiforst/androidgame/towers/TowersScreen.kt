package com.thomasgleiforst.androidgame.towers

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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.thomasgleiforst.androidgame.Game
import com.thomasgleiforst.androidgame.common.GameFrame
import com.thomasgleiforst.androidgame.common.PausedOverlay
import com.thomasgleiforst.androidgame.common.rememberGameLoop
import com.thomasgleiforst.androidgame.common.rememberHighScores
import kotlin.math.ceil
import kotlin.math.min

private val GrassA = Color(0xFF558B2F)
private val GrassB = Color(0xFF5D9732)
private val PathColor = Color(0xFFD7B37A)
private val TowerColors = listOf(Color(0xFF90A4AE), Color(0xFF4FC3F7), Color(0xFFBA68C8), Color(0xFFFFD54F))

@Composable
fun TowersScreen(state: TowersState, onExit: () -> Unit) {
    val scores = rememberHighScores()
    var best by remember { mutableIntStateOf(scores.best(Game.TINY_TOWERS.name)) }
    var newBest by remember { mutableStateOf(false) }
    // The last tapped tower, to show its range.
    val selected = remember { arrayOfNulls<TowersState.Cell>(1) }
    val frame by rememberGameLoop { dt ->
        val wasOver = state.isGameOver
        state.update(dt)
        if (!wasOver && state.isGameOver) { val previous = best; best = scores.submit(Game.TINY_TOWERS.name, state.wave); newBest = best > previous }
    }

    GameFrame(onExit, background = Color(0xFF1B2A12)) {
        Column(
            Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            frame
            Row(Modifier.fillMaxWidth().padding(end = 80.dp)) {
                Stat("Gold", "${state.gold}", Color(0xFFFFD54F))
                Stat("Lives", "${state.lives}", Color(0xFFEF9A9A))
                Stat("Wave", "${state.wave}", Color.White)
                Stat("Best", "$best", Color(0xFFB0BEC5))
            }
            Text(
                when {
                    state.message.isNotEmpty() -> state.message
                    state.countdown > 0f -> "Next wave in ${ceil(state.countdown).toInt()}"
                    else -> "Build ${state.buildCost()}  ·  Upgrade ${TowersState.UPGRADE_BASE} × level"
                },
                color = Color.White,
                fontSize = 14.sp,
                modifier = Modifier.padding(vertical = 6.dp),
            )
            Spacer(Modifier.height(4.dp))
            Canvas(
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .pointerInput(Unit) {
                        detectTapGestures { pos ->
                            if (state.isGameOver) {
                                state.reset()
                                selected[0] = null
                                return@detectTapGestures
                            }
                            val cell = min(size.width / state.columns.toFloat(), size.height / state.rows.toFloat())
                            val left = (size.width - cell * state.columns) / 2f
                            val top = (size.height - cell * state.rows) / 2f
                            if (pos.x < left || pos.y < top) return@detectTapGestures
                            val c = TowersState.Cell(((pos.x - left) / cell).toInt(), ((pos.y - top) / cell).toInt())
                            state.tap(c)
                            selected[0] = if (c in state.towers) c else null
                        }
                    }
            ) {
                frame
                val cell = min(size.width / state.columns, size.height / state.rows)
                val left = (size.width - cell * state.columns) / 2f
                val top = (size.height - cell * state.rows) / 2f
                fun at(x: Float, y: Float) = Offset(left + x * cell, top + y * cell)

                for (r in 0 until state.rows) for (c in 0 until state.columns) {
                    val color = if (TowersState.Cell(c, r) in state.pathCells) PathColor
                    else if ((r + c) % 2 == 0) GrassA else GrassB
                    drawRect(color, at(c.toFloat(), r.toFloat()), Size(cell + 0.5f, cell + 0.5f))
                }

                for (t in state.towers.values) {
                    val center = at(t.cell.col + 0.5f, t.cell.row + 0.5f)
                    drawCircle(Color(0x55000000), radius = cell * 0.42f, center = center + Offset(cell * 0.04f, cell * 0.06f))
                    drawCircle(TowerColors[t.level - 1], radius = cell * 0.38f, center = center)
                    drawCircle(Color(0xFF263238), radius = cell * 0.16f, center = center)
                    // Level pips.
                    for (i in 0 until t.level) {
                        drawCircle(
                            Color.White, radius = cell * 0.05f,
                            center = center + Offset((i - (t.level - 1) / 2f) * cell * 0.14f, cell * 0.28f),
                        )
                    }
                }
                selected[0]?.let { sel ->
                    state.towers[sel]?.let { t ->
                        drawCircle(
                            Color(0x88FFFFFF), radius = t.range * cell,
                            center = at(sel.col + 0.5f, sel.row + 0.5f), style = Stroke(width = cell * 0.04f),
                        )
                    }
                }

                for (e in state.enemies) {
                    val center = at(e.x, e.y)
                    val radius = cell * (if (e.big) 0.34f else 0.22f)
                    drawCircle(if (e.big) Color(0xFF6A1B9A) else Color(0xFFD32F2F), radius = radius, center = center)
                    val barW = radius * 2f
                    val barTop = center + Offset(-radius, -radius - cell * 0.12f)
                    drawRect(Color(0xAA000000), barTop, Size(barW, cell * 0.07f))
                    drawRect(Color(0xFF76FF03), barTop, Size(barW * (e.hp / e.maxHp).coerceIn(0f, 1f), cell * 0.07f))
                }

                for (b in state.bullets) {
                    drawCircle(Color.White, radius = cell * 0.07f, center = at(b.x, b.y))
                }

                drawRoundRect(
                    Color(0x33000000), at(0f, 0f), Size(cell * state.columns, cell * state.rows),
                    CornerRadius(cell * 0.1f), style = Stroke(width = cell * 0.05f),
                )
            }
        }

        if (state.isGameOver.also { frame }) {
            Text(
                "Overrun!\nYou reached wave ${state.wave}" + (if (newBest) "  New best!" else "") + "\nTap to play again",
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
private fun Stat(label: String, value: String, color: Color) {
    Column(Modifier.padding(end = 18.dp)) {
        Text(label, color = Color(0xFFB0BEC5), fontSize = 12.sp)
        Text(value, color = color, fontSize = 20.sp, fontWeight = FontWeight.Bold)
    }
}
