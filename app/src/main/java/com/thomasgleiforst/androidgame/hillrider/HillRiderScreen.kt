package com.thomasgleiforst.androidgame.hillrider

import androidx.compose.foundation.Canvas
import androidx.compose.material3.Button
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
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
import kotlin.math.floor
import kotlin.math.min

private val Sky = Brush.verticalGradient(listOf(Color(0xFF4FC3F7), Color(0xFFB3E5FC)))
private val Grass = Color(0xFF7CB342)
private val Dirt = Color(0xFF8D6E63)

@Composable
fun HillRiderScreen(state: HillRiderState, garage: Garage, onGarage: () -> Unit, onExit: () -> Unit) {
    val scores = rememberHighScores()
    var best by remember { mutableIntStateOf(scores.best(Game.HILL_RIDER.name)) }
    var newBest by remember { mutableStateOf(false) }
    var newCarBest by remember { mutableStateOf(false) }
    var wallet by remember { mutableIntStateOf(garage.coins) }
    // Camera, smoothed so bumps don't shake the view.
    val camera = remember { floatArrayOf(state.carX, state.carY) }

    val frame by rememberGameLoop { dt ->
        val wasOver = state.isGameOver
        state.update(dt)
        if (!wasOver && state.isGameOver) {
            val previous = best
            best = scores.submit(Game.HILL_RIDER.name, state.distance)
            newBest = best > previous
            newCarBest = garage.submitBest(state.slot, state.distance)
            garage.addCoins(state.runEarnings)
            wallet = garage.coins
        }
        val k = min(1f, dt * 4f)
        camera[0] += (state.carX + 3f - camera[0]) * k
        camera[1] += (state.carY - camera[1]) * k
    }

    GameFrame(onExit, background = Color(0xFF4FC3F7)) {
        Canvas(
            Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            if (state.isGameOver) {
                                state.gas = false
                                state.brake = false
                            } else {
                                val down = event.changes.filter { it.pressed }
                                state.gas = down.any { it.position.x > size.width / 2 }
                                state.brake = down.any { it.position.x <= size.width / 2 }
                            }
                            event.changes.forEach { it.consume() }
                        }
                    }
                }
        ) {
            frame
            drawRect(Sky)
            // Zoom out for long cars.
            val ppm = min(size.width, size.height) / maxOf(10f, state.car.span * 2.2f)
            fun sx(x: Float) = (x - camera[0]) * ppm + size.width * 0.45f
            fun sy(y: Float) = size.height * 0.55f - (y - camera[1]) * ppm

            drawTerrain(ppm, camera[0], ::sx, ::sy)

            // Distance posts every 50 m.
            val left = camera[0] - size.width * 0.45f / ppm
            val right = left + size.width / ppm
            var post = floor(left / 50f) * 50f
            while (post <= right) {
                if (post > 0f) {
                    val gy = HillRiderState.terrainHeight(post)
                    drawLine(Color.White, Offset(sx(post), sy(gy)), Offset(sx(post), sy(gy + 2f)), strokeWidth = ppm * 0.08f)
                    drawRect(Color.White, Offset(sx(post), sy(gy + 2f)), Size(ppm * 0.7f, ppm * 0.4f))
                }
                post += 50f
            }

            for (can in state.fuelCans) {
                if (can < left - 2f || can > right + 2f) continue
                val gy = HillRiderState.terrainHeight(can)
                drawRoundRect(
                    Color(0xFFFFB300),
                    topLeft = Offset(sx(can) - ppm * 0.35f, sy(gy + 1.0f)),
                    size = Size(ppm * 0.7f, ppm * 0.9f),
                    cornerRadius = CornerRadius(ppm * 0.12f),
                )
                drawRect(Color(0xFFE65100), Offset(sx(can) - ppm * 0.2f, sy(gy + 0.75f)), Size(ppm * 0.4f, ppm * 0.4f))
            }

            for (c in state.coins) {
                if (c.x < left - 1f || c.x > right + 1f) continue
                val center = Offset(sx(c.x), sy(c.y))
                drawCircle(Color(0xFFFFC107), radius = ppm * 0.3f, center = center)
                drawCircle(Color(0xFFFFE082), radius = ppm * 0.18f, center = center)
            }

            drawCar(state, ::sx, ::sy, ppm)

            // Pedal hints.
            val pedal = Size(size.width * 0.18f, size.height * 0.14f)
            val pad = 24.dp.toPx()
            drawRoundRect(
                Color(if (state.brake) 0x88FFFFFF else 0x44FFFFFF),
                Offset(pad, size.height - pedal.height - pad), pedal, CornerRadius(pad / 2),
            )
            drawRoundRect(
                Color(if (state.gas) 0x88FFFFFF else 0x44FFFFFF),
                Offset(size.width - pedal.width - pad, size.height - pedal.height - pad), pedal, CornerRadius(pad / 2),
            )
        }

        Column(
            Modifier
                .safeDrawingPadding()
                .padding(16.dp)
                .align(Alignment.TopStart)
        ) {
            frame
            Text("${state.distance} m", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
            Text("Car ${state.slot + 1} best ${garage.best(state.slot)} m", color = Color.White, fontSize = 14.sp)
            Text("Overall best $best m", color = Color.White, fontSize = 14.sp)
            Canvas(Modifier.padding(top = 8.dp).size(140.dp, 14.dp)) {
                frame
                drawRoundRect(Color(0x55000000), cornerRadius = CornerRadius(size.height / 2))
                drawRoundRect(
                    if (state.fuel > 0.25f) Color(0xFFFFB300) else Color(0xFFE53935),
                    size = Size(size.width * state.fuel, size.height),
                    cornerRadius = CornerRadius(size.height / 2),
                )
            }
            Text("Fuel", color = Color.White, fontSize = 12.sp)
            Text("● ${state.coinsThisRun}", color = Color(0xFFFFE082), fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }

        Box(Modifier.align(Alignment.BottomCenter).safeDrawingPadding().padding(bottom = 32.dp)) {
            frame
            if (!state.isGameOver && state.stalling) {
                Text("Stuck? Hold left to back up and try again", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            } else if (!state.isGameOver && state.distance < 5) {
                Text("Hold right: gas    Hold left: brake", color = Color.White, fontSize = 14.sp)
            }
        }

        if (state.isGameOver.also { frame }) {
            Column(
                Modifier
                    .align(Alignment.Center)
                    .background(Color(0x88000000), RoundedCornerShape(16.dp))
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    when (state.end) {
                        HillRiderState.End.CRASHED -> "Crashed!"
                        HillRiderState.End.STUCK -> "Stuck!"
                        else -> "Out of fuel"
                    },
                    color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold,
                )
                Text(
                    "${state.distance} m" + when {
                        newBest -> "  New best!"
                        newCarBest -> "  New best for car ${state.slot + 1}!"
                        else -> ""
                    },
                    color = Color.White, fontSize = 20.sp,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "+${state.runEarnings} coins  (${state.coinsThisRun} picked up, ${state.distance / 10} distance bonus)",
                    color = Color(0xFFFFE082), fontSize = 15.sp, textAlign = TextAlign.Center,
                )
                Text("Car ${state.slot + 1} best ${garage.best(state.slot)} m  ·  Overall best $best m", color = Color.White, fontSize = 15.sp)
                Text("Wallet: $wallet", color = Color.White, fontSize = 15.sp)
                Spacer(Modifier.height(16.dp))
                Row {
                    Button(onClick = onGarage) { Text("Build") }
                    Spacer(Modifier.width(12.dp))
                    Button(
                        onClick = {
                            garage.sendTo(state)
                            state.reset()
                            camera[0] = state.carX
                            camera[1] = state.carY
                        },
                        enabled = state.timeSinceEnd > 0.8f,
                    ) { Text("Drive again") }
                }
            }
        }
        if (!state.isGameOver && !state.hasProgress && !state.paused) {
            Button(
                onClick = onGarage,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .safeDrawingPadding()
                    .padding(top = 8.dp),
            ) { Text("Build your car  ● ${wallet}") }
        }

        if (state.paused.also { frame }) PausedOverlay { state.paused = false }
    }
}

private fun DrawScope.drawTerrain(
    ppm: Float,
    camX: Float,
    sx: (Float) -> Float,
    sy: (Float) -> Float,
) {
    val left = camX - size.width * 0.45f / ppm - 1f
    val right = left + size.width / ppm + 2f
    val path = Path()
    val top = Path()
    var x = left
    path.moveTo(sx(x), size.height)
    while (x <= right) {
        val y = sy(HillRiderState.terrainHeight(x))
        path.lineTo(sx(x), y)
        if (x == left) top.moveTo(sx(x), y) else top.lineTo(sx(x), y)
        x += 0.25f
    }
    path.lineTo(sx(right), size.height)
    path.close()
    drawPath(path, Dirt)
    drawPath(top, Grass, style = Stroke(width = ppm * 0.35f))
}
