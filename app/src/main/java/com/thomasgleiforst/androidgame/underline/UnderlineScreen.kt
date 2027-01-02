package com.thomasgleiforst.androidgame.underline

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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import com.thomasgleiforst.androidgame.underline.UnderlineState.Companion.COLS
import com.thomasgleiforst.androidgame.underline.UnderlineState.Companion.MAX_ANGRY
import com.thomasgleiforst.androidgame.underline.UnderlineState.Companion.ROWS
import com.thomasgleiforst.androidgame.underline.UnderlineState.Phase
import kotlin.math.min
import kotlin.math.sin

private val Muted = Color(0xFFB0BEC5)
private val Panel = Color(0xFF2A313B)
private val Angry = Color(0xFFFF8A80)
private val Boost = Color(0xFFFFF176)

/** Where the city sits in the play area. On a wide screen it lies on its side, so it fills more of it. */
private class CityLayout(width: Float, height: Float) {
    val onSide = width > height
    private val across = (if (onSide) ROWS else COLS) - 1 + 1.3f
    private val down = (if (onSide) COLS else ROWS) - 1 + 1.6f
    val cell = min(width / across, height / down)
    private val left = (width - cell * across) / 2f + cell * 0.65f
    private val top = (height - cell * down) / 2f + cell * 0.55f
    fun at(x: Float, y: Float) = if (onSide) Offset(left + y * cell, top + x * cell) else Offset(left + x * cell, top + y * cell)
    fun at(p: Pair<Float, Float>) = at(p.first, p.second)
}

/** The track of every leg of every line, in pixels, side by side where lines share it. */
private fun tracks(state: UnderlineState, l: CityLayout): List<List<List<Offset>>> {
    val sharing = HashMap<Int, MutableList<Int>>()
    fun key(a: Int, b: Int) = min(a, b) * 100 + maxOf(a, b)
    state.lines.forEachIndexed { i, line -> for (leg in 0 until line.legs) sharing.getOrPut(key(line.from(leg), line.to(leg))) { mutableListOf() }.add(i) }
    return state.lines.mapIndexed { i, line ->
        (0 until line.legs).map { leg ->
            val a = line.from(leg)
            val b = line.to(leg)
            val all = sharing.getValue(key(a, b))
            val side = (all.indexOf(i) - (all.size - 1) / 2f) * 0.18f * l.cell
            shift(state.legPath(a, b).map(l::at), if (a < b) side else -side)
        }
    }
}

private fun stationAt(state: UnderlineState, l: CityLayout, p: Offset, reach: Float): Int? =
    state.stations.indices.minByOrNull { (l.at(state.stations[it].x + 0f, state.stations[it].y + 0f) - p).getDistance() }
        ?.takeIf { (l.at(state.stations[it].x + 0f, state.stations[it].y + 0f) - p).getDistance() < l.cell * reach }

/** The line and leg whose track is closest to [p], if it's within [reach] grid steps. */
private fun trackAt(state: UnderlineState, l: CityLayout, p: Offset, reach: Float): Pair<Int, Int>? {
    var best: Pair<Int, Int>? = null
    var nearest = l.cell * reach
    tracks(state, l).forEachIndexed { i, legs ->
        legs.forEachIndexed { leg, path ->
            path.zipWithNext().forEach { (a, b) ->
                val gap = UnderlineState.gap(p.x, p.y, a.x to a.y, b.x to b.y)
                // The line being edited wins a close call.
                val score = if (i == state.selected) gap * 0.7f else gap
                if (score < nearest) { nearest = score; best = i to leg }
            }
        }
    }
    return best
}

@Composable
fun UnderlineScreen(state: UnderlineState, onExit: () -> Unit) {
    val scores = rememberHighScores()
    val key = Game.UNDERLINE.name
    var best by remember { mutableIntStateOf(scores.best(key)) }
    var newBest by remember { mutableStateOf(false) }
    // The track being pulled out: where it's fixed and where the finger is.
    var pull by remember { mutableStateOf<Pair<List<Int>, Offset>?>(null) }
    val frame by rememberGameLoop { dt ->
        val wasOver = state.isGameOver
        state.update(dt)
        if (!wasOver && state.isGameOver) {
            val previous = best
            best = scores.submit(key, state.score)
            newBest = best > previous
        }
    }
    val measurer = rememberTextMeasurer(cacheSize = 32)
    // Restarting mid-run still counts the score so far.
    val restart = {
        if (!state.isGameOver) best = scores.submit(key, state.score)
        state.reset()
        newBest = false
        pull = null
    }

    GameFrame(onExit, background = UnderlineBack, game = state, onRestart = restart) {
        val score: @Composable () -> Unit = {
            frame
            Column {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text("${state.score}", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                    Text("  Day ${state.day}", color = Game.UNDERLINE.accent, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 3.dp))
                }
                Text("Best $best  ·  ${BotScores.bar(key, state.score)}", color = Muted, fontSize = 13.sp)
            }
        }
        val today: @Composable () -> Unit = {
            frame
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(state.theme.title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Text(
                        if (state.phase == Phase.RUSH) "${state.delivered} of ${state.people.size} there  ·  ${closing(state)}"
                        else "${state.people.size} people to move",
                        color = Muted, fontSize = 13.sp,
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.width(96.dp)) {
                    Text("Angry ${state.angry}/$MAX_ANGRY", color = if (state.angry > MAX_ANGRY * 0.6f) Angry else Muted, fontSize = 13.sp)
                    Spacer(Modifier.height(4.dp))
                    Bar(state.angry / MAX_ANGRY.toFloat(), Angry, Modifier.fillMaxWidth())
                }
            }
        }
        val controls: @Composable () -> Unit = {
            frame
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    state.lines.forEachIndexed { i, line -> LineChip(state, i, line.trains, frame, Modifier.weight(1f)) }
                }
                if (state.phase == Phase.RUSH) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(if (state.power > 0f) "Hold a line to boost it" else "Battery empty", color = Muted, fontSize = 14.sp)
                            Spacer(Modifier.height(6.dp))
                            Bar(state.power / state.battery, Boost, Modifier.fillMaxWidth())
                        }
                        Spacer(Modifier.width(12.dp))
                        Small(if (state.fast) "2x speed" else "1x speed") { state.fast = !state.fast }
                    }
                } else {
                    val left = state.trackLeft
                    val stranded = state.withoutRoute
                    Text(
                        when {
                            state.note.isNotEmpty() -> state.note
                            !state.hasProgress -> "Drag from station to station to lay a line."
                            stranded > 0 -> "$left km of track left  ·  $stranded with no way there"
                            state.spareTrains > 0 -> "$left km of track left  ·  ${state.spareTrains} spare train" + if (state.spareTrains > 1) "s" else ""
                            else -> "$left km of track left  ·  everyone has a way there"
                        },
                        color = if (state.note.isNotEmpty()) Angry else Color.White, fontSize = 14.sp, maxLines = 2, minLines = 1,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        val line = state.lines[state.selected]
                        Small("Undo", state.canUndo) { state.undo() }
                        Small("Clear", line.stops.isNotEmpty()) { state.clearLine() }
                        Small("– train", line.trains > 0) { state.removeTrain() }
                        Small("+ train", state.spareTrains > 0 && line.legs > 0) { state.addTrain() }
                    }
                    Button(
                        onClick = { state.open() },
                        enabled = state.canOpen,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = Game.UNDERLINE.accent, contentColor = Color(0xFF101418), disabledContainerColor = Panel, disabledContentColor = Muted),
                    ) { Text("Start day ${state.day}", fontSize = 17.sp, fontWeight = FontWeight.Bold) }
                }
            }
        }
        val city: @Composable (Modifier) -> Unit = { modifier ->
            Canvas(
                modifier.pointerInput(state) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        val l = CityLayout(size.width.toFloat(), size.height.toFloat())
                        if (state.isGameOver || state.phase == Phase.REWARD) return@awaitEachGesture
                        if (state.phase == Phase.RUSH) {
                            state.boosting = trackAt(state, l, down.position, 0.8f)?.first ?: -1
                            while (awaitPointerEvent().changes.any { it.pressed }) Unit
                            state.boosting = -1
                            return@awaitEachGesture
                        }
                        val first = stationAt(state, l, down.position, 0.6f)
                        val track = if (first == null) trackAt(state, l, down.position, 0.5f) else null
                        if (track != null) state.select(track.first)
                        state.mark()
                        var from = first
                        var leg = track?.second
                        var dragged = false
                        fun show(p: Offset) {
                            val line = state.lines[state.selected]
                            val ends = from?.let(::listOf) ?: leg?.let { if (it < line.legs) listOf(line.from(it), line.to(it)) else null }
                            pull = ends?.let { it to p }
                        }
                        try {
                            while (true) {
                                val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) {
                                    if (!dragged && first != null && !change.isConsumed) state.tapStation(first)
                                    break
                                }
                                if ((change.position - down.position).getDistance() > l.cell * 0.35f) dragged = true
                                val over = stationAt(state, l, change.position, 0.42f)
                                val start = from
                                if (over != null && over != start) {
                                    val pulled = leg
                                    if (start != null) {
                                        // A refused stretch keeps its start, so the player can try another way.
                                        if (state.connect(start, over)) from = over
                                    } else if (pulled != null && state.insert(pulled, over)) { leg = null; from = null }
                                }
                                if (dragged) show(change.position)
                                change.consume()
                            }
                        } finally {
                            pull = null
                            state.settle()
                        }
                    }
                },
            ) {
                frame
                val l = CityLayout(size.width, size.height)
                val cell = l.cell
                val time = frame / 1_000_000_000.0
                val planning = state.phase == Phase.PLAN
                drawRoundRect(UnderlineGround, Offset.Zero, size, CornerRadius(cell * 0.3f))
                drawContext.canvas.save()
                drawContext.canvas.clipRect(0f, 0f, size.width, size.height)
                drawRiver(state.river.map(l::at), cell)
                drawContext.canvas.restore()

                val tracks = tracks(state, l)
                tracks.forEachIndexed { i, legs ->
                    val chosen = planning && i == state.selected
                    val lit = state.phase == Phase.RUSH && i == state.boosting && state.power > 0f
                    legs.forEach { path ->
                        if (lit) drawTrack(path, Boost.copy(alpha = 0.5f), cell, 0.34f)
                        drawTrack(path, if (planning && !chosen) lineColors[i].copy(alpha = 0.6f) else lineColors[i], cell, if (chosen) 0.2f else 0.15f)
                    }
                }
                pull?.let { (ends, finger) ->
                    val color = lineColors[state.selected]
                    ends.forEach { s -> drawTrack(listOf(l.at(state.stations[s].x + 0f, state.stations[s].y + 0f), finger), color.copy(alpha = 0.55f), cell, 0.14f) }
                }

                val line = state.lines[state.selected]
                val people = if (planning) List(state.stations.size) { s -> state.expected(s).flatMapIndexed { k, n -> List(n) { k } } } else state.waiting
                state.stations.forEachIndexed { s, station ->
                    val at = l.at(station.x + 0f, station.y + 0f)
                    val end = planning && !line.loop && line.stops.isNotEmpty() && (s == line.stops.first() || s == line.stops.last())
                    drawStation(station.kind, at, cell, if (end) lineColors[state.selected].copy(alpha = 0.65f + 0.35f * sin(time * 4).toFloat()) else null)
                }
                state.trains.forEach { t ->
                    val stops = state.lines[t.line].stops
                    val next = Math.floorMod(t.at + t.dir, stops.size)
                    val leg = if (t.dir > 0) t.at else next
                    val path = tracks[t.line][leg].let { if (t.dir > 0) it else it.asReversed() }
                    val (at, dir) = along(path, t.along * cell)
                    drawTrain(lineColors[t.line], at, dir, t.riders, state.seats, cell, t.line == state.boosting && state.power > 0f)
                }
                // Crowds go on top, as they're what the player has to read.
                state.stations.forEachIndexed { s, station ->
                    val at = l.at(station.x + 0f, station.y + 0f)
                    val kinds = people.getOrNull(s) ?: return@forEachIndexed
                    drawCrowd(kinds, at, cell) { k -> state.lines.any { it.running } && !state.canTravel(s, k) }
                    if (kinds.size > CROWD_ROW * 3) {
                        val text = measurer.measure("+${kinds.size - CROWD_ROW * 3}", TextStyle(color = Color.White, fontSize = (cell * 0.24f / density / fontScale).sp, fontWeight = FontWeight.Bold))
                        drawText(text, topLeft = at + Offset(cell * 0.42f, -text.size.height / 2f))
                    }
                }
                state.arrivals.forEach { a ->
                    val station = state.stations[a.station]
                    val u = a.age / UnderlineState.ARRIVAL_SHOWN
                    val text = measurer.measure("+${a.count}", TextStyle(color = Color.White.copy(alpha = 1f - u), fontSize = (cell * 0.34f / density / fontScale).sp, fontWeight = FontWeight.Bold))
                    drawText(text, topLeft = l.at(station.x + 0f, station.y + 0f) - Offset(text.size.width / 2f, cell * (0.75f + 0.4f * u)))
                }
            }
        }

        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 12.dp, vertical = 12.dp)) {
            if (maxWidth > maxHeight) {
                Row(Modifier.fillMaxSize()) {
                    Column(Modifier.width(290.dp).fillMaxHeight().verticalScroll(rememberScrollState())) {
                        score()
                        Spacer(Modifier.height(12.dp))
                        today()
                        Spacer(Modifier.height(18.dp))
                        controls()
                    }
                    Spacer(Modifier.width(12.dp))
                    city(Modifier.weight(1f).fillMaxHeight())
                    Spacer(Modifier.width(76.dp))
                }
            } else {
                Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.fillMaxWidth().padding(end = 76.dp)) { score() }
                    Spacer(Modifier.height(6.dp))
                    today()
                    Spacer(Modifier.height(8.dp))
                    city(Modifier.fillMaxWidth().weight(1f))
                    Spacer(Modifier.height(10.dp))
                    // Always the same height, so the city doesn't jump when the day starts.
                    Box(Modifier.widthIn(max = 560.dp).fillMaxWidth().height(178.dp)) { controls() }
                }
            }
        }

        if (state.phase == Phase.REWARD && !state.isGameOver.also { frame }) RewardPanel(state, frame)

        if (state.isGameOver.also { frame }) {
            Box(Modifier.fillMaxSize().background(Color(0x99000000)).clickable { restart() }, contentAlignment = Alignment.Center) {
                Text(
                    "The city has had enough!\n${state.missed} stranded on day ${state.day}\n${state.score} points" + (if (newBest) "  New best!" else "") +
                        BotScores.verdictLine(key, state.score) + "\nTap to play again",
                    color = Color.White, fontSize = 24.sp, lineHeight = 33.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                    modifier = Modifier.padding(20.dp).background(Color(0xF014171C), RoundedCornerShape(20.dp)).padding(horizontal = 22.dp, vertical = 18.dp),
                )
            }
        }

        if (state.paused.also { frame }) PausedOverlay { state.paused = false }
    }
}

private fun closing(state: UnderlineState): String {
    val left = (UnderlineState.DAY_LENGTH - state.time).coerceAtLeast(0f).toInt()
    return "$left s left"
}

/** A line's button: tap to edit it at night, hold to boost it by day. */
@Composable
private fun LineChip(state: UnderlineState, index: Int, trains: Int, frame: Long, modifier: Modifier) {
    frame
    val chosen = if (state.phase == Phase.RUSH) state.boosting == index && state.power > 0f else state.selected == index
    val empty = state.lines[index].stops.isEmpty()
    Box(
        modifier
            .height(46.dp)
            .background(lineColors[index].copy(alpha = if (empty) 0.35f else 1f), RoundedCornerShape(12.dp))
            .border(3.dp, if (!chosen) Color.Transparent else if (state.phase == Phase.RUSH) Boost else Color.White, RoundedCornerShape(12.dp))
            .pointerInput(state, index) {
                awaitEachGesture {
                    awaitFirstDown()
                    if (state.phase == Phase.RUSH) state.boosting = index else state.select(index)
                    while (awaitPointerEvent().changes.any { it.pressed }) Unit
                    state.boosting = -1
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            if (empty) "New" else if (state.lines.size > 4) "$trains" else if (trains == 1) "1 train" else "$trains trains",
            color = Color.White, fontSize = if (empty && state.lines.size > 4) 11.sp else 14.sp, fontWeight = FontWeight.Bold, maxLines = 1,
        )
    }
}

@Composable
private fun Small(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        enabled = enabled,
        contentPadding = PaddingValues(horizontal = 12.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = Panel, contentColor = Color.White,
            disabledContainerColor = Panel.copy(alpha = 0.5f), disabledContentColor = Muted.copy(alpha = 0.5f),
        ),
    ) { Text(text, fontSize = 14.sp, maxLines = 1) }
}

@Composable
private fun Bar(part: Float, color: Color, modifier: Modifier) = Canvas(modifier.height(7.dp)) {
    drawRoundRect(Panel, size = size, cornerRadius = CornerRadius(size.height / 2f))
    val w = size.width * part.coerceIn(0f, 1f)
    if (w > 0f) drawRoundRect(color, size = Size(w, size.height), cornerRadius = CornerRadius(size.height / 2f))
}

/** How the day went, and the three upgrades to choose from. */
@Composable
private fun RewardPanel(state: UnderlineState, frame: Long) {
    frame
    Box(Modifier.fillMaxSize().background(Color(0xB3000000)).pointerInput(Unit) { awaitEachGesture { awaitFirstDown().consume() } }, contentAlignment = Alignment.Center) {
        Column(
            Modifier
                .padding(20.dp)
                .widthIn(max = 420.dp)
                .background(UnderlineGround, RoundedCornerShape(20.dp))
                .verticalScroll(rememberScrollState())
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                if (state.missed == 0) "Day ${state.day}: everyone got there!" else "Day ${state.day}: ${state.delivered} of ${state.people.size} got there",
                color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold,
            )
            Text(
                if (state.missed == 0) "Perfect day bonus +${state.bonus}"
                else "${state.missed} left angry. ${MAX_ANGRY - state.angry} more and it's over.",
                color = if (state.missed == 0) Boost else Angry, fontSize = 15.sp,
            )
            Text("Pick an upgrade", color = Muted, fontSize = 15.sp)
            state.offers.forEach { offer ->
                Column(
                    Modifier
                        .fillMaxWidth()
                        .background(Panel, RoundedCornerShape(14.dp))
                        .clickable { state.choose(offer) }
                        .padding(14.dp),
                ) {
                    Text(offer.title, color = Game.UNDERLINE.accent, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Text(offer.text, color = Color.White, fontSize = 15.sp)
                }
            }
        }
    }
}
