package com.thomasgleiforst.androidgame.tollbridge

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.thomasgleiforst.androidgame.Game
import com.thomasgleiforst.androidgame.common.BotScores
import com.thomasgleiforst.androidgame.common.GameFrame
import com.thomasgleiforst.androidgame.common.PausedOverlay
import com.thomasgleiforst.androidgame.common.rememberGameLoop
import com.thomasgleiforst.androidgame.common.rememberHighScores
import com.thomasgleiforst.androidgame.tollbridge.TollBridgeState.News
import com.thomasgleiforst.androidgame.tollbridge.TollBridgeState.Phase
import com.thomasgleiforst.androidgame.tollbridge.TollBridgeState.Problem
import java.util.Locale
import kotlin.math.hypot
import kotlin.math.roundToInt

private val Panel = Color(0xFF22323D)
private val Soft = Color(0xFFB0BEC5)
private val Warn = Color(0xFFFF8A80)

private fun money(n: Int) = "$" + String.format(Locale.US, "%,d", n)
private fun tonnes(t: Float) = if (t < 10f) String.format(Locale.US, "%.1f t", t) else "${t.roundToInt()} t"

private fun Material.about() = when (this) {
    Material.ROAD -> "Road carries light traffic. It snaps easily when stretched, so hold it up."
    Material.HIGHWAY -> "Highway is four times as strong as road, but it still hates being stretched."
    Material.WOOD -> "Wood is cheap and holds 12 t. Triangles make it strong."
    Material.STEEL -> "Steel holds 40 t and reaches two cells."
    Material.CABLE -> "Cable holds 30 t and reaches far, but it only pulls."
}

private fun Problem.say(m: Material?) = when (this) {
    Problem.TOO_LONG -> "Too long for one piece of ${m?.title?.lowercase() ?: "this"}."
    Problem.LANE -> "Ships need to pass here."
    Problem.LOOSE -> "Start from a yellow plate or a joint."
    Problem.MONEY -> "Not enough money."
    Problem.NOTHING -> ""
}

/** Drag between grid points to build, tap a piece to change it, then send the traffic over. */
@Composable
fun TollBridgeScreen(state: TollBridgeState, onExit: () -> Unit) {
    val scores = rememberHighScores()
    val key = Game.TOLL_BRIDGE.name
    val accent = Game.TOLL_BRIDGE.accent
    var best by remember { mutableIntStateOf(scores.best(key)) }
    var newBest by remember { mutableStateOf(false) }
    // The material to build with, or null for the eraser.
    var tool by remember { mutableStateOf<Material?>(Material.ROAD) }
    var drag by remember { mutableStateOf<Pair<Spot, Spot>?>(null) }
    var problem by remember { mutableStateOf<Problem?>(null) }
    val frame by rememberGameLoop { dt ->
        val wasOver = state.isGameOver
        state.update(dt)
        if (!wasOver && state.isGameOver) {
            val previous = best
            best = scores.submit(key, state.score)
            newBest = best > previous
        }
    }
    val measurer = rememberTextMeasurer(cacheSize = 16)

    // Restarting mid-run still counts the score so far.
    val restart = {
        if (!state.isGameOver) best = scores.submit(key, state.score)
        state.reset()
        newBest = false
        drag = null
        problem = null
        tool = Material.ROAD
    }

    GameFrame(onExit, background = SkyColor, game = state, onRestart = restart) {
        // Each part reads the frame counter itself, so it redraws every frame.
        val header: @Composable () -> Unit = {
            frame
            Column {
                Text("$" + String.format(Locale.US, "%,d", state.score), color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                Text("Best ${money(best)}  ·  ${BotScores.bar(key, state.score, ::money)}", color = Soft, fontSize = 13.sp)
                Text(
                    "Gorge ${state.level}  ·  " + "♥".repeat(state.lives) + "♡".repeat(TollBridgeState.LIVES - state.lives),
                    color = accent, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                )
            }
        }
        val message: @Composable (Modifier) -> Unit = { modifier ->
            frame
            val news = state.news
            val dragging = drag
            val plan = dragging?.let { (a, b) -> tool?.let { state.plan(a, b, it) } }
            val text: String
            var color = Soft
            when {
                plan != null && plan.problem == null -> {
                    text = if (plan.cost >= 0) "Costs ${money(plan.cost)}" else "Gives back ${money(-plan.cost)}"
                    color = Color.White
                }
                plan != null && dragging.first != dragging.second -> { text = plan.problem?.say(tool).orEmpty(); color = Warn }
                problem != null -> { text = problem?.say(tool).orEmpty(); color = Warn }
                state.phase == Phase.CROSSING -> text = "Green pieces are at ease. Red ones are about to snap."
                news is News.Failed -> {
                    text = (if (news.stuck) "It got stuck!" else "Into the water!") + " You lost a heart. Snapped pieces are paid back, so rebuild and try again."
                    color = Warn
                }
                news is News.Crossed -> {
                    val strain = (state.lastPeak * 100).roundToInt()
                    text = "+${money(news.toll)}! " + when {
                        news.snapped > 0 -> "Only just: ${news.snapped} " + (if (news.snapped == 1) "piece" else "pieces") + " snapped and were paid back."
                        else -> "Your most strained piece got to $strain% of its limit."
                    }
                    color = Color.White
                }
                news is News.Arrived -> { text = "New gorge! ${money(news.grant)} to build with." + if (news.life) " And a heart back." else ""; color = Color.White }
                tool == null -> text = "Tap or drag over pieces to take them away for a full refund."
                state.pieces.isEmpty() && state.level == 1 -> text = "Drag from the left yellow plate to the right one to lay the road."
                state.level == 1 && state.pieces.all { it.material == Material.ROAD } && tool == Material.ROAD ->
                    text = "Now pick wood and prop the road up from the lower yellow plates."
                else -> text = tool?.about().orEmpty()
            }
            Text(text, color = color, fontSize = 14.sp, lineHeight = 18.sp, maxLines = 4, overflow = TextOverflow.Ellipsis, modifier = modifier)
        }
        val traffic: @Composable () -> Unit = {
            frame
            val going = state.phase == Phase.CROSSING
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Canvas(Modifier.width(66.dp).height(38.dp)) {
                        frame
                        val kind = Vehicle.of(state.nextWeight)
                        val u = minOf(size.width / (kind.length + 0.1f), size.height / (kind.height + kind.wheel + 0.55f))
                        drawVehicle(View(u, Offset(size.width / 2f, size.height - kind.wheel * u)), kind, 0f, kind.height / 2f, 0f)
                    }
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text("${Vehicle.of(state.nextWeight).title}, ${tonnes(state.nextWeight)}", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        val left = state.need - state.crossed
                        Text(
                            "Toll ${money(state.nextToll)}\n" + if (left > 0) "$left more to go" else "${state.crossed} have crossed",
                            color = Soft, fontSize = 13.sp, lineHeight = 17.sp, maxLines = 2,
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val pad = PaddingValues(horizontal = 10.dp)
                    if (going) {
                        Button(
                            onClick = { state.speed = state.speed % 3 + 1 }, modifier = Modifier.weight(1f), contentPadding = pad,
                            colors = ButtonDefaults.buttonColors(containerColor = Panel, contentColor = Color.White),
                        ) { Text("Speed ${state.speed}x") }
                    } else {
                        val ready = state.roadDone
                        Button(
                            onClick = { problem = null; drag = null; state.send() }, enabled = ready && !state.isGameOver, modifier = Modifier.weight(1f), contentPadding = pad,
                            colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color(0xFF1B1406), disabledContainerColor = Panel, disabledContentColor = Soft),
                        ) { Text(if (ready) "Send it" else "Finish the road", maxLines = 1) }
                        if (state.canMoveOn) Button(
                            onClick = { problem = null; drag = null; state.moveOn() }, modifier = Modifier.weight(1f), contentPadding = pad,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF3E8E6A), contentColor = Color.White),
                        ) { Text("Next gorge", maxLines = 1) }
                    }
                }
            }
        }
        val tools: @Composable (Int) -> Unit = { perRow ->
            frame
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                for (row in (Material.entries + null).chunked(perRow)) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (m in row) ToolButton(m, selected = tool == m, modifier = Modifier.weight(1f)) { tool = m; problem = null }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    val pad = PaddingValues(horizontal = 6.dp)
                    TextButton(onClick = { state.mirror = !state.mirror }, contentPadding = pad) {
                        Text(if (state.mirror) "Mirror: on" else "Mirror: off", color = if (state.mirror) accent else Soft, fontSize = 13.sp, maxLines = 1)
                    }
                    TextButton(onClick = { state.undo(); problem = null }, enabled = state.canUndo, contentPadding = pad) { Text("Undo", fontSize = 13.sp, maxLines = 1) }
                    TextButton(onClick = { state.clear(); problem = null }, enabled = state.phase == Phase.BUILD && state.pieces.isNotEmpty(), contentPadding = pad) {
                        Text("Clear", fontSize = 13.sp, maxLines = 1)
                    }
                }
            }
        }
        val cash: @Composable () -> Unit = {
            frame
            Text("${money(state.cash)} to spend", color = Color(0xFFFFE08A), fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
        val field: @Composable (Modifier) -> Unit = { modifier ->
            Canvas(
                modifier.clipToBounds().pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        if (state.phase != Phase.BUILD || state.paused) return@awaitEachGesture
                        val v = View.fit(Size(size.width.toFloat(), size.height.toFloat()), state.gorge.gap)
                        fun near(p: Offset): Spot {
                            val x = v.x(p.x)
                            val y = v.y(p.y)
                            return Spot(x.roundToInt().coerceIn(0, state.gorge.gap), y.roundToInt().coerceIn(TollBridgeState.LOW, TollBridgeState.HIGH))
                        }
                        fun erase(p: Offset) { state.pieceNear(v.x(p.x), v.y(p.y))?.let(state::remove) }
                        problem = null
                        val material = tool
                        // A joint close by wins over the nearest grid point, as that's where pieces can start.
                        val joints = state.gorge.anchors + state.pieces.flatMap { listOf(it.a, it.b) }
                        fun far(s: Spot) = hypot(v.x(down.position.x) - s.x, v.y(down.position.y) - s.y)
                        val from = joints.minByOrNull(::far)?.takeIf { far(it) < 0.8f } ?: near(down.position)
                        if (material == null) erase(down.position)
                        var to = from
                        var last = down.position
                        var lifted = false
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            if (change.isConsumed) break
                            last = change.position
                            if (!change.pressed) { lifted = true; break }
                            val moved = (last - down.position).getDistance() > 0.45f * v.u
                            if (material == null) erase(last) else {
                                to = if (moved) near(last) else from
                                drag = from to to
                            }
                            change.consume()
                        }
                        drag = null
                        if (!lifted || material == null) return@awaitEachGesture
                        if (from != to) problem = state.lay(from, to, material)
                        else state.pieceNear(v.x(last.x), v.y(last.y))?.let { piece ->
                            // A tap on a piece turns it into the chosen material.
                            if (piece.material != material) problem = state.lay(piece.a, piece.b, material)
                        }
                    }
                }
            ) {
                frame
                val v = View.fit(size, state.gorge.gap)
                val run = state.crossing
                // Small enough for a Float to stay smooth.
                val time = (frame / 1_000_000L % 1_000_000L) / 1000f
                drawGorge(v, state.gorge, time, building = run == null && !state.isGameOver)
                if (run != null) drawCrossing(v, run) else {
                    drawBridge(v, state.pieces, state.gorge.anchors)
                    val worst = state.pieces.maxByOrNull { it.peak }?.takeIf { it.peak > 0f }
                    if (worst != null && drag == null) {
                        val label = measurer.measure(
                            "${(worst.peak * 100).roundToInt()}%",
                            TextStyle(color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, background = Color(0xCC15191C)),
                        )
                        val at = worst.middle()
                        drawText(label, topLeft = v.at(at.x, at.y) - Offset(label.size.width / 2f, label.size.height + 0.15f * v.u))
                    }
                    drag?.let { (a, b) -> tool?.let { drawPlan(v, state.plan(a, b, it), it, a, b) } }
                }
            }
        }

        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 10.dp, vertical = 10.dp)) {
            if (maxWidth > maxHeight) {
                val side = if (maxWidth > 1000.dp) 250.dp else 190.dp
                Row(Modifier.fillMaxSize()) {
                    Column(Modifier.width(side).fillMaxHeight()) {
                        header()
                        Spacer(Modifier.height(10.dp))
                        message(Modifier.fillMaxWidth())
                        Spacer(Modifier.weight(1f))
                        traffic()
                    }
                    field(Modifier.weight(1f).fillMaxHeight().padding(horizontal = 10.dp))
                    Column(Modifier.width(side).fillMaxHeight()) {
                        // Room for the Menu button.
                        Spacer(Modifier.height(50.dp))
                        Spacer(Modifier.weight(1f))
                        cash()
                        Spacer(Modifier.height(6.dp))
                        tools(2)
                    }
                }
            } else {
                Column(Modifier.fillMaxSize()) {
                    Box(Modifier.padding(end = 76.dp)) { header() }
                    Spacer(Modifier.height(6.dp))
                    field(Modifier.fillMaxWidth().weight(1f))
                    // Always the same height, so the field doesn't jump when the text changes.
                    Box(Modifier.fillMaxWidth().height(58.dp).padding(top = 4.dp), contentAlignment = Alignment.CenterStart) { message(Modifier.fillMaxWidth()) }
                    cash()
                    Spacer(Modifier.height(6.dp))
                    tools(6)
                    traffic()
                }
            }
        }

        if (state.isGameOver.also { frame }) {
            Text(
                "Out of hearts!\n${money(state.score)} in tolls" + (if (newBest) "  New best!" else "") +
                    BotScores.verdictLine(key, state.score, ::money) + "\nTap to play again",
                color = Color.White,
                fontSize = 24.sp,
                lineHeight = 32.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(20.dp)
                    .background(Color(0xF0121C23), RoundedCornerShape(20.dp))
                    .clickable { restart() }
                    .padding(horizontal = 22.dp, vertical = 18.dp),
            )
        }

        if (state.paused.also { frame }) PausedOverlay { state.paused = false }
    }
}

/** One choice of material with its price per cell. Null is the eraser. */
@Composable
private fun ToolButton(material: Material?, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    Column(
        modifier
            .background(if (selected) Color(0xFF38505F) else Panel, shape)
            .border(2.dp, if (selected) Color.White else Color.Transparent, shape)
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Canvas(Modifier.width(30.dp).height(10.dp)) {
            val a = Offset(size.height / 2f, size.height / 2f)
            val b = Offset(size.width - size.height / 2f, size.height / 2f)
            if (material != null) drawPiece(View(size.height * 3.6f, Offset.Zero), material, a, b, null)
            else {
                val c = Offset(size.width / 2f, size.height / 2f)
                val d = size.height / 2f
                drawLine(Warn, c - Offset(d, d), c + Offset(d, d), d * 0.5f, StrokeCap.Round)
                drawLine(Warn, c + Offset(-d, d), c + Offset(d, -d), d * 0.5f, StrokeCap.Round)
            }
        }
        Spacer(Modifier.height(3.dp))
        Text(material?.title ?: "Erase", color = Color.White, fontSize = 11.sp, maxLines = 1)
        Text(material?.let { money(it.cost) } ?: "Refund", color = Soft, fontSize = 11.sp, maxLines = 1)
    }
}
