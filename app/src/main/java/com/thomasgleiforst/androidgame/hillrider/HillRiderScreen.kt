package com.thomasgleiforst.androidgame.hillrider

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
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
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.sin


@Composable
fun HillRiderScreen(state: HillRiderState, garage: Garage, onGarage: () -> Unit, onExit: () -> Unit) {
    val scores = rememberHighScores()
    remember { garage.importOldBest(scores.best(Game.HILL_RIDER.name)) }
    var result by remember { mutableStateOf<Garage.RunResult?>(null) }
    var pickingMap by remember { mutableStateOf(false) }
    var pickingStart by remember { mutableStateOf(false) }
    var wallet by remember { mutableIntStateOf(garage.coins) }
    // Camera, smoothed so bumps don't shake the view.
    val camera = remember { floatArrayOf(state.carX, state.carY) }
    val splashes = remember { Splashes() }
    val measurer = rememberTextMeasurer()

    /** Records the run's distance and pays out its coins. Call once, as the run ends. */
    fun finishRun() {
        // Practice runs from a checkpoint don't count for bests or unlocking maps.
        if (!state.practice) scores.submit(Game.HILL_RIDER.name, state.distance)
        result = if (state.practice) null else garage.recordRun(state.map, state.slot, state.distance)
        garage.payOut(state)
        wallet = garage.coins
    }

    fun driveAgain() {
        garage.sendTo(state)
        state.reset()
        camera[0] = state.carX
        camera[1] = state.carY
    }

    val frame by rememberGameLoop { dt ->
        val wasOver = state.isGameOver
        state.update(dt)
        if (!wasOver && state.isGameOver) finishRun()
        val k = min(1f, dt * 4f)
        camera[0] += (state.carX + 3f - camera[0]) * k
        camera[1] += (state.carY - camera[1]) * k
        splashes.update(state, dt)
    }

    GameFrame(
        onExit, background = Color(0xFF4FC3F7), game = state,
        onRestart = {
            // A run cut short still pays out like any other.
            if (!state.isGameOver) finishRun()
            driveAgain()
        },
        restartNote = {
            if (state.practice) "You keep the coins from this run."
            else "Your distance still counts, and you keep the coins from this run."
        },
    ) {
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
            val (sky, horizon) = skyAt(state.map, camera[0])
            drawRect(Brush.verticalGradient(listOf(sky, horizon)))
            // Zoom out for long cars.
            val ppm = min(size.width, size.height) / maxOf(10f, state.car.span * 2.2f)
            fun sx(x: Float) = (x - camera[0]) * ppm + size.width * 0.45f
            fun sy(y: Float) = size.height * 0.55f - (y - camera[1]) * ppm
            val left = camera[0] - size.width * 0.45f / ppm
            val right = left + size.width / ppm

            // On a combination map, the look of the section the camera is in.
            val scene = state.map.sceneryAt(camera[0])
            if (scene == HillMap.ICE) drawSnowfall(camera[0], ppm)
            if (scene == HillMap.POTHOLES) drawSkyline(camera[0], ppm)
            if (scene == HillMap.RAMPS) drawMesas(camera[0], ppm)
            if (scene == HillMap.MOON) drawMoonSky(camera[0], ppm)
            if (scene == HillMap.COASTER) drawFairground(camera[0], ppm)
            drawTerrain(state.map, ppm, camera[0], ::sx, ::sy)
            if (scene == HillMap.MUD || state.map.mixed) drawBogBubbles(state.map, ppm, camera[0], ::sx, ::sy)
            drawSectionSigns(state.map, measurer, left, right, ppm, ::sx, ::sy)

            // Distance posts every 50 m.
            var post = floor(left / 50f) * 50f
            while (post <= right) {
                if (post > 0f && !state.map.gap(post)) {
                    val gy = state.map.height(post)
                    drawLine(Color.White, Offset(sx(post), sy(gy)), Offset(sx(post), sy(gy + 2f)), strokeWidth = ppm * 0.08f)
                    drawRect(Color.White, Offset(sx(post), sy(gy + 2f)), Size(ppm * 0.7f, ppm * 0.4f))
                }
                post += 50f
            }

            for (can in state.fuelCans) {
                if (can < left - 2f || can > right + 2f) continue
                drawFuelCan(Offset(sx(can), sy(state.map.height(can))), ppm)
            }

            for (c in state.coins) {
                if (c.x < left - 1f || c.x > right + 1f) continue
                drawCoin(Offset(sx(c.x), sy(c.y)), ppm)
            }

            drawCar(state, ::sx, ::sy, ppm)
            splashes.draw(this, ::sx, ::sy, ppm)
            if (scene == HillMap.MUD) drawRain(camera[0], ppm)
            drawCaveDark(state, ppm, ::sx, ::sy)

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
            Text(
                if (state.slot == Garage.NO_SLOT) "Starter car" else "Car ${state.slot + 1} best ${garage.best(state.slot, state.map)} m",
                color = Color.White, fontSize = 14.sp,
            )
            Text("${state.map.title} best ${garage.mapBest(state.map)} m", color = Color.White, fontSize = 14.sp)
            // The bot drove the starter car on the first map, so that's where it's a fair target.
            if (state.map == HillMap.MEADOW && !state.practice) {
                Text(BotScores.bar(Game.HILL_RIDER.name, state.distance) { "$it m" }, color = Color.White, fontSize = 14.sp)
            }
            if (state.practice) Text("Practice from ${state.checkpoint} m", color = Color(0xFFFFE082), fontSize = 14.sp)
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
            if (state.idle) {
                Button(onClick = { state.giveUp() }) { Text("Stuck? End run", fontSize = 16.sp) }
            } else if (!state.isGameOver && state.stalling) {
                Text("Stuck? Hold left to back up and try again", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
        }

        // Start hint: each label sits inside its own pedal (brake left, gas right),
        // so it can't be misread and stays clear of the throttle slider above the brake.
        if (!state.idle && !state.isGameOver && !state.stalling && (state.distance < 5).also { frame }) {
            BoxWithConstraints(Modifier.matchParentSize()) {
                val pedal = Modifier.padding(24.dp).size(maxWidth * 0.18f, maxHeight * 0.14f)
                Box(Modifier.align(Alignment.BottomStart).then(pedal), contentAlignment = Alignment.Center) {
                    Text("Hold:\nbrake", color = Color.White, fontSize = 14.sp, textAlign = TextAlign.Center, fontWeight = FontWeight.Bold)
                }
                Box(Modifier.align(Alignment.BottomEnd).then(pedal), contentAlignment = Alignment.Center) {
                    Text("Hold:\ngas", color = Color.White, fontSize = 14.sp, textAlign = TextAlign.Center, fontWeight = FontWeight.Bold)
                }
            }
        }

        // The throttle part's power slider, standing above the brake pedal.
        if (state.car.hasThrottle && !state.isGameOver.also { frame }) {
            BoxWithConstraints(Modifier.matchParentSize()) {
                val pedalWidth = maxWidth * 0.18f
                val sliderWidth = 28.dp
                val sliderHeight = minOf(110.dp, maxHeight * 0.14f)
                val above = maxHeight * 0.14f + 24.dp + 10.dp
                Column(
                    Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 24.dp + (pedalWidth - sliderWidth) / 2, bottom = above),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("${(state.throttle * 100).toInt()}%".also { frame }, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(2.dp))
                    PowerSlider(state, frame, Modifier.size(sliderWidth, sliderHeight))
                }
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
                        HillRiderState.End.FELL -> "Fell into the canyon!"
                        else -> "Out of fuel"
                    },
                    color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold,
                )
                Text(
                    "${state.distance} m" + when {
                        result?.mapBest == true -> "  New ${state.map.title} best!"
                        result?.carBest == true -> "  New best for car ${state.slot + 1}!"
                        else -> ""
                    },
                    color = Color.White, fontSize = 20.sp,
                )
                if (state.map == HillMap.MEADOW && !state.practice) {
                    Text(
                        BotScores.verdict(Game.HILL_RIDER.name, state.distance) { "$it m" },
                        color = Color.White, fontSize = 15.sp, textAlign = TextAlign.Center,
                    )
                }
                if (state.practice) {
                    Text(
                        "Practice from ${state.checkpoint} m: doesn't count for bests or unlocks",
                        color = Color(0xFFB0BEC5), fontSize = 13.sp, textAlign = TextAlign.Center,
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "+${state.runEarnings} coins  (${state.coinsThisRun} picked up, ${state.runBonus} for ${state.metresDriven} m driven)",
                    color = Color(0xFFFFE082), fontSize = 15.sp, textAlign = TextAlign.Center,
                )
                Text(
                    (if (state.slot == Garage.NO_SLOT) "" else "Car ${state.slot + 1} best ${garage.best(state.slot, state.map)} m  ·  ") +
                        "${state.map.title} best ${garage.mapBest(state.map)} m",
                    color = Color.White, fontSize = 15.sp,
                )
                result?.unlockedMap?.let { m ->
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "New map unlocked: ${m.title}!\n${m.blurb}. Coins, cars, parts and build limit start over there, but you can clone a car across.",
                        color = Color(0xFFFFE082), fontSize = 16.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                    )
                }
                Text("Wallet: $wallet", color = Color.White, fontSize = 15.sp)
                Spacer(Modifier.height(16.dp))
                Row {
                    Button(onClick = onGarage) { Text("Build") }
                    Spacer(Modifier.width(12.dp))
                    Button(
                        onClick = { driveAgain() },
                        enabled = state.timeSinceEnd > 0.8f,
                    ) { Text("Drive again") }
                }
            }
        }
        if (!state.isGameOver && !state.hasProgress && !state.paused) {
            Row(
                Modifier
                    .align(Alignment.TopCenter)
                    .safeDrawingPadding()
                    .padding(top = 8.dp),
            ) {
                Button(onClick = onGarage) { Text("Build your car  ● ${wallet}") }
                Spacer(Modifier.width(8.dp))
                Button(onClick = { pickingMap = true }) { Text("Map: ${state.map.title}") }
            }
            Button(
                onClick = { pickingStart = true },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .safeDrawingPadding()
                    .padding(top = 64.dp),
            ) { Text(if (state.practice) "Start: ${state.checkpoint} m (practice)" else "Start: 0 m") }
        }

        if (pickingStart) {
            val reached = garage.mapBest(state.map) / HillRiderState.CHECKPOINT * HillRiderState.CHECKPOINT
            AlertDialog(
                onDismissRequest = { pickingStart = false },
                title = { Text("Start from") },
                text = {
                    Column(
                        Modifier.verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            "Practice from any checkpoint you've reached on ${state.map.title} to try out a build. " +
                                "Practice runs don't count for bests, and unlocking the next map takes one run from the start.",
                            color = Color(0xFFB0BEC5), fontSize = 13.sp,
                        )
                        (0..reached step HillRiderState.CHECKPOINT).chunked(4).forEach { row ->
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                row.forEach { m ->
                                    val chosen = m == state.checkpoint
                                    val shape = RoundedCornerShape(10.dp)
                                    Text(
                                        if (m == 0) "Start" else "$m m",
                                        color = Color.White, fontSize = 14.sp, textAlign = TextAlign.Center,
                                        modifier = Modifier
                                            .width(64.dp)
                                            .background(Color(if (chosen) 0xFF37474F else 0xFF263238), shape)
                                            .border(2.dp, if (chosen) Color(0xFFFFE082) else Color.Transparent, shape)
                                            .clickable {
                                                pickingStart = false
                                                state.nextCheckpoint = m
                                                garage.sendTo(state)
                                                state.reset()
                                                camera[0] = state.carX
                                                camera[1] = state.carY
                                            }
                                            .padding(vertical = 10.dp),
                                    )
                                }
                            }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { pickingStart = false }) { Text("Close") } },
            )
        }

        if (pickingMap) {
            AlertDialog(
                onDismissRequest = { pickingMap = false },
                title = { Text("Maps") },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (m in HillMap.ORDER) {
                            val open = garage.unlocked(m)
                            val shape = RoundedCornerShape(10.dp)
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .background(Color(if (m == state.map) 0xFF37474F else 0xFF263238), shape)
                                    .border(2.dp, if (m == state.map) Color(0xFFFFE082) else Color.Transparent, shape)
                                    .clickable(enabled = open) {
                                        pickingMap = false
                                        garage.selectMap(m)
                                        state.nextCheckpoint = 0
                                        val ownCar = garage.sendTo(state)
                                        wallet = garage.coins
                                        state.reset()
                                        camera[0] = state.carX
                                        camera[1] = state.carY
                                        // Parts need unlocking again on a new map.
                                        if (!ownCar) onGarage()
                                    }
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(m.title, color = if (open) Color.White else Color.Gray, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                    Spacer(Modifier.weight(1f))
                                    Text(
                                        if (open) "Best ${garage.mapBest(m)} m" else "Locked",
                                        color = if (open) Color(0xFFFFE082) else Color.Gray, fontSize = 14.sp,
                                    )
                                }
                                Text(
                                    if (open) m.blurb + if (m.reward > 1) ". Coins ×${m.reward}" else ""
                                    else "Reach ${HillMap.UNLOCK_DISTANCE} m on ${m.previous?.title} to unlock",
                                    color = Color(0xFFB0BEC5), fontSize = 12.sp,
                                )
                            }
                        }
                        Text("Each map has its own part unlocks and build limit.", color = Color(0xFFB0BEC5), fontSize = 12.sp)
                    }
                },
                confirmButton = { TextButton(onClick = { pickingMap = false }) { Text("Close") } },
            )
        }

        if (state.paused.also { frame }) PausedOverlay { state.paused = false }
    }
}

/** A vertical slider: drag up for more engine power, down to save fuel. */
@Composable
private fun PowerSlider(state: HillRiderState, frame: Any?, modifier: Modifier) {
    val low = HillRiderState.MIN_THROTTLE
    Canvas(
        modifier.pointerInput(Unit) {
            fun set(y: Float) {
                val t = 1f - (y / size.height).coerceIn(0f, 1f)
                state.throttle = low + (1f - low) * t
            }
            awaitEachGesture {
                val down = awaitFirstDown()
                set(down.position.y)
                down.consume()
                while (true) {
                    val e = awaitPointerEvent()
                    val c = e.changes.firstOrNull { it.id == down.id } ?: break
                    if (!c.pressed) break
                    set(c.position.y)
                    c.consume()
                }
            }
        }
    ) {
        frame // Redraw every frame, as the throttle isn't Compose state.
        // A thin track with a small knob, so it stays out of the way of the car.
        val r = size.width / 2f
        val t = (state.throttle - low) / (1f - low)
        val track = size.width * 0.3f
        val trackX = (size.width - track) / 2f
        drawRoundRect(
            Color(0x55FFFFFF),
            topLeft = Offset(trackX, r),
            size = Size(track, size.height - 2 * r),
            cornerRadius = CornerRadius(track / 2f),
        )
        val knobY = size.height - r - (size.height - 2 * r) * t
        drawRoundRect(
            Color(0xCCFFB300),
            topLeft = Offset(trackX, knobY),
            size = Size(track, size.height - r - knobY),
            cornerRadius = CornerRadius(track / 2f),
        )
        drawCircle(Color.White, r * 0.75f, Offset(r, knobY))
    }
}

/** A fuel can standing just above [ground], [ppm] pixels to the metre. */
internal fun DrawScope.drawFuelCan(ground: Offset, ppm: Float) {
    drawRoundRect(
        Color(0xFFFFB300),
        topLeft = ground - Offset(ppm * 0.35f, ppm),
        size = Size(ppm * 0.7f, ppm * 0.9f),
        cornerRadius = CornerRadius(ppm * 0.12f),
    )
    drawRect(Color(0xFFE65100), ground - Offset(ppm * 0.2f, ppm * 0.75f), Size(ppm * 0.4f, ppm * 0.4f))
}

internal fun DrawScope.drawCoin(center: Offset, ppm: Float) {
    drawCircle(Color(0xFFFFC107), radius = ppm * 0.3f, center = center)
    drawCircle(Color(0xFFFFE082), radius = ppm * 0.18f, center = center)
}

private fun DrawScope.drawTerrain(
    map: HillMap,
    ppm: Float,
    camX: Float,
    sx: (Float) -> Float,
    sy: (Float) -> Float,
) {
    // Sample the ground at fixed world positions so its outline doesn't shimmer as the
    // camera moves.
    val step = 0.25f
    val left = floor((camX - size.width * 0.45f / ppm - 1f) / step) * step
    val right = left + size.width / ppm + 2f
    fun outline(from: Float, to: Float): Path {
        val p = Path()
        p.moveTo(sx(from), sy(map.height(from)))
        var x = (floor(from / step) + 1f) * step
        while (x < to) {
            p.lineTo(sx(x), sy(map.height(x)))
            x += step
        }
        p.lineTo(sx(to), sy(map.height(to)))
        return p
    }
    val zones = map.zones(left, right)
    zones.forEachIndexed { i, zone ->
        // Each stretch in its own map's colours; a little overlap hides the seams.
        val from = if (i == 0) left else zone.from - step
        val to = if (i == zones.lastIndex) right else zone.to
        drawZone(zone, map, from, to, ppm, ::outline, sx, sy)
    }
}

/** One stretch of ground from [from] to [to], drawn the way [zone]'s own map looks. */
private fun DrawScope.drawZone(
    zone: HillMap.Zone,
    map: HillMap,
    left: Float,
    right: Float,
    ppm: Float,
    outline: (Float, Float) -> Path,
    sx: (Float) -> Float,
    sy: (Float) -> Float,
) {
    val step = 0.25f
    val look = zone.map
    if (look == HillMap.CAVE) drawCaveRoof(map, maxOf(left, zone.from), minOf(right, zone.to), ppm, sx, sy)
    val ground = outline(left, right)
    ground.lineTo(sx(right), size.height)
    ground.lineTo(sx(left), size.height)
    ground.close()
    drawPath(ground, Color(look.ground))
    if (look == HillMap.COASTER) drawCoasterTrack(map, left, right, ppm, sx, sy)
    val thick = if (look == HillMap.ICE) 0.55f else 0.35f
    drawPath(outline(left, right), Color(look.top), style = Stroke(width = ppm * thick))
    if (look == HillMap.COASTER) drawCoasterRide(map, left, right, ppm, sx, sy)
    if (look == HillMap.RAMPS) {
        // Bands of darker rock in the canyon walls, and the shadowed depths of each canyon.
        for ((depth, shade) in listOf(1.2f to 0x33000000L, 2.6f to 0x22000000L, 4.5f to 0x33000000L)) {
            val band = Path()
            var x = left
            band.moveTo(sx(x), sy(map.height(x) - depth))
            while (x < right) {
                x += step
                band.lineTo(sx(x), sy(maxOf(map.height(x), map.surface(x) - 2f) - depth))
            }
            drawPath(band, Color(shade), style = Stroke(width = ppm * 0.35f))
        }
        for (c in map.canyons(left, right)) {
            val top = sy(minOf(map.height(c.first - 0.01f), map.height(c.second + 0.01f)))
            drawRect(
                Brush.verticalGradient(listOf(Color(0xFF5A2410), Color(0xFF1A0A05)), startY = top, endY = size.height),
                Offset(sx(c.first), top), Size(sx(c.second) - sx(c.first), size.height - top),
            )
        }
    }
    val len = look.patchLength
    if (len == 0f) return
    // Sheets of ice over the snow, or bogs of deep mud on the track, cut exactly at each
    // patch's edges.
    val first = floor(left / len).toInt()
    val last = floor(right / len).toInt()
    for (k in first..last) {
        if (!look.specialPatch(k, zone.from, zone.to)) continue
        val from = maxOf(left, k * len)
        val to = minOf(right, (k + 1) * len)
        val sheet = outline(from, to)
        if (look == HillMap.ICE) {
            drawPath(sheet, Color(HillMap.ICE_COLOUR), style = Stroke(width = ppm * thick))
            drawPath(sheet, Color(0x99FFFFFF), style = Stroke(width = ppm * 0.06f))
        } else {
            // Deep, wet mud: thick and dark, with a sheen of rainwater on top.
            drawPath(sheet, Color(HillMap.BOG_COLOUR), style = Stroke(width = ppm * 0.8f))
            drawPath(sheet, Color(0x558FA3AD), style = Stroke(width = ppm * 0.07f))
        }
    }
}

/** Bubbles that swell and pop on the bogs. */
private fun DrawScope.drawBogBubbles(map: HillMap, ppm: Float, camX: Float, sx: (Float) -> Float, sy: (Float) -> Float) {
    val t = (System.nanoTime() / 1_000_000L % 100_000L) / 1000f
    val left = camX - size.width * 0.45f / ppm - 1f
    val right = left + size.width / ppm + 2f
    var x = floor(left)
    while (x < right) {
        val seed = (x.toInt() * 7349) and 0xFFFF
        if (map.bogginess(x) > 0.9f && seed % 3 == 0) {
            val phase = ((t * (0.3f + (seed % 7) / 20f) + seed / 97f) % 1f)
            val r = ppm * 0.18f * phase
            val bx = x + (seed % 10) / 10f
            drawCircle(Color(0xAA5D4037), r, Offset(sx(bx), sy(map.height(bx) + 0.15f) - r))
            drawCircle(Color(0x66BCAAA4), r, Offset(sx(bx), sy(map.height(bx) + 0.15f) - r), style = Stroke(ppm * 0.03f))
        }
        x += 1f
    }
}

/** Flat-topped mesas and buttes on the horizon, in two layers that drift slower than the road. */
private fun DrawScope.drawMesas(camX: Float, ppm: Float) {
    val base = size.height * 0.66f
    for ((layer, drift) in listOf(0 to 0.08f, 1 to 0.2f)) {
        val unit = ppm * (if (layer == 0) 5f else 7f)
        val body = Color(if (layer == 0) 0xFFD9895A else 0xFFB3593A)
        val shift = camX * ppm * drift
        val first = floor(shift / unit).toInt() - 1
        for (i in first until first + (size.width / unit).toInt() + 3) {
            val seed = ((i * 2654435761L) ushr 9).toInt() and 0x7FFF
            if (seed % 3 == 0) continue
            val left = i * unit - shift
            val width = unit * (0.5f + (seed % 7) / 7f)
            val height = unit * (0.35f + (seed % 5) / 8f) * (if (layer == 0) 1.1f else 0.8f)
            val path = Path()
            path.moveTo(left - unit * 0.25f, base)
            path.lineTo(left, base - height)
            path.lineTo(left + width, base - height)
            path.lineTo(left + width + unit * 0.25f, base)
            path.close()
            drawPath(path, body)
            drawRect(Color(0x22000000), Offset(left, base - height * 0.55f), Size(width + unit * 0.12f, height * 0.08f))
        }
        drawRect(body, Offset(0f, base), Size(size.width, size.height - base))
    }
}

/** City blocks on the horizon, in two layers that drift slower than the road. */
private fun DrawScope.drawSkyline(camX: Float, ppm: Float) {
    val base = size.height * 0.62f
    for ((layer, drift) in listOf(0 to 0.1f, 1 to 0.25f)) {
        val unit = ppm * (if (layer == 0) 1.6f else 2.2f)
        val body = Color(if (layer == 0) 0xFF34415E else 0xFF263048)
        val shift = camX * ppm * drift
        val first = floor(shift / unit).toInt() - 1
        val count = (size.width / unit).toInt() + 3
        for (i in first until first + count) {
            val seed = ((i * 2654435761L) ushr 7).toInt() and 0x7FFF
            val blocks = 1 + seed % 2
            val height = unit * (2f + (seed % 23) / 4f) * (if (layer == 0) 1.2f else 0.8f)
            val left = i * unit - shift
            val width = unit * blocks * 0.92f
            val top = base - height
            drawRect(body, Offset(left, top), Size(width, size.height - top))
            if (seed % 5 == 0) drawRect(body, Offset(left + width * 0.45f, top - unit * 0.6f), Size(unit * 0.08f, unit * 0.6f))
            // A few lit windows; dim so they never look like coins.
            val win = unit * 0.14f
            var wy = top + win
            var row = 0
            while (wy < base - win) {
                var wx = left + win
                var col = 0
                while (wx < left + width - win) {
                    if ((seed + row * 7 + col * 13) % 5 == 0) drawRect(Color(0x55FFE9A8), Offset(wx, wy), Size(win, win))
                    wx += win * 2.2f
                    col++
                }
                wy += win * 2.4f
                row++
            }
        }
    }
}

/** Rain slanting down across the screen. */
private fun DrawScope.drawRain(camX: Float, ppm: Float) {
    val t = (System.nanoTime() / 1_000_000L % 100_000L) / 1000f
    for (i in 0 until 110) {
        val seed = i * 7919
        val speed = 0.9f + (seed % 11) / 20f
        val fx = ((seed % 997) / 997f * size.width - camX * ppm * 0.6f - t * speed * size.height * 0.25f).mod(size.width)
        val fy = ((seed % 787) / 787f + t * speed).mod(1f) * size.height
        val len = size.height * 0.035f
        drawLine(Color(0x66D0DCE4), Offset(fx, fy), Offset(fx - len * 0.25f, fy + len), strokeWidth = 2f + (seed % 3))
    }
}

/** Mud flung up by wheels spinning in a bog. World positions and velocities in metres. */
private class Splashes {
    private val max = 120
    private val x = FloatArray(max)
    private val y = FloatArray(max)
    private val vx = FloatArray(max)
    private val vy = FloatArray(max)
    private val life = FloatArray(max)
    private var next = 0
    private var seed = 1

    private fun rand(): Float {
        seed = seed * 1103515245 + 12345
        return ((seed ushr 8) and 0xFFFF) / 65535f
    }

    fun update(state: HillRiderState, dt: Float) {
        for (i in 0 until max) if (life[i] > 0f) {
            vy[i] -= 9.8f * dt
            x[i] += vx[i] * dt
            y[i] += vy[i] * dt
            life[i] -= dt
            if (y[i] < state.map.height(x[i])) life[i] = 0f
        }
        if (state.isGameOver || !(state.gas || state.brake)) return
        val dir = if (state.gas) -1f else 1f
        state.car.hubs.forEachIndexed { h, hub ->
            val hx = state.hubX(h)
            val bottom = state.hubY(h) - hub.radius
            if (state.map.bogginess(hx) < 0.5f || bottom - state.map.height(hx) > 0.15f) return@forEachIndexed
            if (rand() > dt * 25f) return@forEachIndexed
            val i = next
            next = (next + 1) % max
            x[i] = hx + dir * hub.radius * 0.6f
            y[i] = bottom + 0.1f
            vx[i] = dir * (1.5f + rand() * 3f)
            vy[i] = 2f + rand() * 3f
            life[i] = 1.2f
        }
    }

    fun draw(scope: DrawScope, sx: (Float) -> Float, sy: (Float) -> Float, ppm: Float) {
        for (i in 0 until max) if (life[i] > 0f) {
            scope.drawCircle(Color(0xFF4E342E), ppm * (0.06f + 0.04f * (i % 3)), Offset(sx(x[i]), sy(y[i])))
        }
    }
}

/** Snow drifting down across the sky. */
private fun DrawScope.drawSnowfall(camX: Float, ppm: Float) {
    val t = (System.nanoTime() / 1_000_000L % 100_000L) / 1000f
    for (i in 0 until 70) {
        val seed = i * 7919
        val speed = 0.06f + (seed % 13) / 200f
        val fx = ((seed % 997) / 997f * size.width - camX * ppm * 0.3f + sin(t * 0.7f + i) * 20f).mod(size.width)
        val fy = ((seed % 787) / 787f + t * speed).mod(1f) * size.height
        drawCircle(Color(0xCCFFFFFF), radius = 2.5f + (seed % 5), center = Offset(fx, fy))
    }
}
