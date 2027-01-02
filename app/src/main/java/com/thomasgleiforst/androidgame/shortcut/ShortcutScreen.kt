package com.thomasgleiforst.androidgame.shortcut

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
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
import com.thomasgleiforst.androidgame.shortcut.ShortcutState.Companion.CELLS
import com.thomasgleiforst.androidgame.shortcut.ShortcutState.Paved
import kotlin.math.ceil
import kotlin.math.sin

internal enum class Tool(val label: String) { PAVE("Pave"), ROUNDABOUT("Roundabout"), ERASE("Erase") }

private val Muted = Color(0xFFB0BEC5)
private val Panel = Color(0xFF1C2329)
private val Accent get() = Game.SHORTCUT.accent

/** Taps can't start a new game until the last town has been on show this long. */
private const val OVER_TIME = 0.8f
private const val NOTE_TIME = 2.5f

@Composable
fun ShortcutScreen(state: ShortcutState, onExit: () -> Unit) {
    val key = Game.SHORTCUT.name
    val scores = rememberHighScores()
    var best by remember { mutableIntStateOf(scores.best(key)) }
    var newBest by remember { mutableStateOf(false) }
    var tool by remember { mutableStateOf(Tool.PAVE) }
    // The traffic can be stopped to plan, and roads can still be built.
    var stopped by remember { mutableStateOf(false) }
    var fast by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf("") }
    /** The square a road is being drawn from, and where the finger is. */
    var drawing by remember { mutableStateOf<Pair<Int, Offset>?>(null) }
    // Seconds since the note appeared, and since the game ended.
    val clock = remember { floatArrayOf(99f, 0f) }
    val frame by rememberGameLoop { dt ->
        clock[0] += dt
        val wasOver = state.isGameOver
        if (!stopped || state.isGameOver) state.update(if (fast) dt * 2 else dt)
        if (!wasOver && state.isGameOver) {
            val previous = best
            best = scores.submit(key, state.score)
            newBest = best > previous
        }
        clock[1] = if (state.isGameOver) clock[1] + dt else 0f
    }
    val measurer = rememberTextMeasurer(cacheSize = 64)

    fun say(text: String) { note = text; clock[0] = 0f }

    // Restarting mid-run still counts the score so far.
    val restart = {
        if (!state.isGameOver) best = scores.submit(key, state.score)
        state.reset()
        newBest = false
        tool = Tool.PAVE
        stopped = false
        drawing = null
    }

    /** Draws a road from [from] towards the finger, square by square, and returns where it got to. */
    fun extend(from: Int, view: TownView, finger: Offset): Int {
        var at = from
        repeat(ShortcutState.ROWS) {
            val to = view.square(finger)
            if (to < 0 || to == at) return at
            // Near enough to a square's middle to mean it, so a diagonal doesn't catch the corners.
            if ((view.middle(to) - finger).getDistance() > view.cell * 0.46f && ShortcutState.direction(at, to) >= 0) return at
            val step = towards(at, to)
            when (state.pave(at, step)) {
                Paved.DONE, Paved.ALREADY -> at = step
                Paved.TOO_DEAR -> { say("Not enough asphalt. You need ${state.price(at) + state.price(step)}"); return at }
                Paved.BLOCKED -> return at
            }
        }
        return at
    }

    fun tap(square: Int) {
        when (tool) {
            Tool.ERASE -> state.erase(square)
            Tool.ROUNDABOUT -> if (!state.toggleRoundabout(square)) say(
                if (state.isJunction(square)) "A roundabout costs ${ShortcutState.ROUNDABOUT_PRICE} asphalt"
                else "Roundabouts go where three or more roads meet"
            )
            Tool.PAVE -> Unit
        }
    }

    GameFrame(onExit, background = ShortcutBack, game = state, onRestart = restart) {
        val score: @Composable () -> Unit = {
            frame
            Column {
                Text("${state.score}", color = Color.White, fontSize = 28.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold)
                Text("Best $best  ·  ${BotScores.bar(key, state.score)}", color = Muted, fontSize = 13.sp)
            }
        }
        val dayBar: @Composable (Modifier) -> Unit = { modifier ->
            frame
            Column(modifier) {
                Text("Day ${state.day}", color = Accent, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Canvas(Modifier.fillMaxWidth().height(5.dp)) {
                    frame
                    drawRoundRect(Color(0xFF2B343B), size = size, cornerRadius = CornerRadius(size.height / 2))
                    drawRoundRect(Accent, size = Size(size.width * state.dayTime / ShortcutState.DAY, size.height), cornerRadius = CornerRadius(size.height / 2))
                }
            }
        }
        val hearts: @Composable () -> Unit = {
            Canvas(Modifier.size(width = 104.dp, height = 20.dp)) {
                frame
                for (i in 0 until ShortcutState.HEARTS) {
                    drawHeart(Offset(size.width * (i + 0.5f) / ShortcutState.HEARTS, size.height * 0.55f), size.height * 0.38f, if (i < state.hearts) Color(0xFFEF5350) else Color(0xFF37424A))
                }
            }
        }
        val asphalt: @Composable () -> Unit = {
            frame
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("${state.asphalt}", color = if (state.asphalt < 4) Uneasy else Color.White, fontSize = 20.sp, lineHeight = 22.sp, fontWeight = FontWeight.Bold)
                Text("asphalt", color = Muted, fontSize = 12.sp, lineHeight = 14.sp)
            }
        }
        val hint: @Composable () -> Unit = {
            frame
            val noted = clock[0] < NOTE_TIME
            Text(
                when {
                    noted -> note
                    state.isGameOver || state.paused -> ""
                    tool == Tool.ERASE -> "Tap or drag over roads to take them up. You get all the asphalt back"
                    tool == Tool.ROUNDABOUT -> "Tap a junction. Cars don't have to stop at a roundabout"
                    stopped -> "Traffic is stopped. You can still build"
                    state.day == 1 -> "Drag from square to square to pave a road"
                    else -> ""
                },
                color = if (noted) Color(0xFFFFAB91) else Color(0xFF90A4AE),
                fontSize = 13.sp, lineHeight = 16.sp, textAlign = TextAlign.Center, maxLines = 2,
            )
        }
        val toolButton: @Composable (Tool, Modifier) -> Unit = { t, modifier ->
            frame
            ToolButton(t.label, modifier, chosen = tool == t, onClick = { tool = t }) { ink ->
                when (t) {
                    Tool.PAVE -> {
                        val a = Offset(size.width * 0.12f, size.height * 0.88f)
                        val b = Offset(size.width * 0.88f, size.height * 0.12f)
                        drawRoadEdge(a, b, size.height * 0.85f)
                        drawRoad(a, b, size.height * 0.85f)
                    }
                    Tool.ROUNDABOUT -> {
                        frame
                        drawRoundabout(center, size.height * 1.05f)
                        drawWords(measurer, if (state.kits > 0) "×${state.kits}" else "${ShortcutState.ROUNDABOUT_PRICE}", Offset(size.width * 1.1f, size.height * 0.2f), size.height * 0.5f, ink)
                    }
                    Tool.ERASE -> drawCross(center, size.height * 0.3f, Color(0xFFFF8A80))
                }
            }
        }
        val stopButton: @Composable (Modifier) -> Unit = { modifier ->
            ToolButton(if (stopped) "Go" else "Stop", modifier, chosen = stopped, onClick = { stopped = !stopped }) { ink ->
                if (stopped) drawPath(Path().apply { moveTo(size.width * 0.28f, size.height * 0.15f); lineTo(size.width * 0.85f, size.height / 2); lineTo(size.width * 0.28f, size.height * 0.85f); close() }, ink)
                else for (x in listOf(0.34f, 0.66f)) drawLine(ink, Offset(size.width * x, size.height * 0.2f), Offset(size.width * x, size.height * 0.8f), size.width * 0.16f, StrokeCap.Round)
            }
        }
        val speedButton: @Composable (Modifier) -> Unit = { modifier ->
            ToolButton(if (fast) "2× speed" else "1× speed", modifier, chosen = fast, onClick = { fast = !fast }) { ink ->
                for (i in 0..1) {
                    val x = size.width * (0.16f + 0.34f * i)
                    drawPath(Path().apply { moveTo(x, size.height * 0.2f); lineTo(x + size.width * 0.34f, size.height / 2); lineTo(x, size.height * 0.8f); close() }, if (fast || i == 0) ink else ink.copy(alpha = 0.3f))
                }
            }
        }
        val town: @Composable (Modifier, Boolean) -> Unit = { modifier, wide ->
            Canvas(
                modifier.pointerInput(state, wide) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        val view = TownView(Size(size.width.toFloat(), size.height.toFloat()), wide)
                        var square = view.square(down.position)
                        if (square < 0 || state.isGameOver || state.paused || state.offers.isNotEmpty()) return@awaitEachGesture
                        down.consume()
                        if (tool != Tool.PAVE) tap(square)
                        var last = down.position
                        if (tool == Tool.PAVE) drawing = square to last
                        try {
                            while (true) {
                                val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) break
                                // A quick finger skips squares between events, so follow its path in small steps.
                                val move = change.position - last
                                val steps = ceil(move.getDistance() / (view.cell * 0.2f)).toInt()
                                for (i in 1..steps) {
                                    val p = last + move * (i / steps.toFloat())
                                    when (tool) {
                                        Tool.PAVE -> square = extend(square, view, p)
                                        Tool.ERASE -> view.square(p).let { if (it >= 0 && it != square) { square = it; state.erase(it) } }
                                        Tool.ROUNDABOUT -> Unit
                                    }
                                }
                                last = change.position
                                if (tool == Tool.PAVE) drawing = square to last
                                change.consume()
                            }
                        } finally {
                            drawing = null
                        }
                    }
                }
            ) {
                frame
                val view = TownView(size, wide)
                val time = (frame / 1_000_000 % 1_000_000) / 1000f
                drawTown(state, view, measurer)
                for (car in state.cars) drawCar(state, car, view, time)
                if (tool == Tool.ROUNDABOUT) for (s in 0 until CELLS) if (state.isJunction(s) && !state.hasRoundabout(s)) {
                    drawCircle(Accent.copy(alpha = 0.6f + 0.35f * sin(time * 5f)), view.cell * 0.5f, view.middle(s), style = Stroke(view.cell * 0.07f))
                }
                drawing?.let { (from, finger) ->
                    drawCircle(Color.White.copy(alpha = 0.5f), view.cell * 0.42f, view.middle(from), style = Stroke(view.cell * 0.06f))
                    val to = view.square(finger)
                    if (to >= 0 && to != from) drawLine(Color.White.copy(alpha = 0.5f), view.middle(from), finger, view.cell * 0.08f, StrokeCap.Round)
                }
                for (e in state.effects) drawEffect(e, view, measurer)
                if (state.isGameOver && state.lastGiveUp >= 0) {
                    drawCircle(Angry, view.cell * (0.7f + 0.08f * sin(time * 5f)), view.middle(state.lastGiveUp), style = Stroke(view.cell * 0.09f))
                }
            }
        }

        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 10.dp, vertical = 10.dp)) {
            if (maxWidth > maxHeight) {
                Row(Modifier.fillMaxSize()) {
                    Column(Modifier.width(150.dp).fillMaxHeight()) {
                        score()
                        Spacer(Modifier.height(6.dp))
                        dayBar(Modifier.fillMaxWidth())
                        Spacer(Modifier.height(8.dp))
                        hearts()
                        Spacer(Modifier.weight(1f))
                        hint()
                    }
                    Spacer(Modifier.width(10.dp))
                    town(Modifier.weight(1f).fillMaxHeight(), true)
                    Spacer(Modifier.width(10.dp))
                    // Starts below the Menu button.
                    Column(Modifier.width(84.dp).fillMaxHeight().padding(top = 46.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        asphalt()
                        Spacer(Modifier.height(4.dp))
                        val each = Modifier.fillMaxWidth().weight(1f, fill = false)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.Bottom)) {
                            Tool.entries.forEach { toolButton(it, each) }
                            stopButton(each)
                            speedButton(each)
                        }
                    }
                }
            } else {
                Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(Modifier.fillMaxWidth().padding(end = 80.dp)) { score() }
                    Spacer(Modifier.height(4.dp))
                    Row(Modifier.fillMaxWidth().widthIn(max = 620.dp), verticalAlignment = Alignment.CenterVertically) {
                        dayBar(Modifier.weight(1f))
                        Spacer(Modifier.width(16.dp))
                        hearts()
                        Spacer(Modifier.width(16.dp))
                        asphalt()
                    }
                    Spacer(Modifier.height(6.dp))
                    town(Modifier.fillMaxWidth().weight(1f), false)
                    Box(Modifier.fillMaxWidth().height(36.dp), contentAlignment = Alignment.Center) { hint() }
                    Row(Modifier.widthIn(max = 480.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Tool.entries.forEach { toolButton(it, Modifier.weight(1f)) }
                        stopButton(Modifier.weight(1f))
                        speedButton(Modifier.weight(1f))
                    }
                }
            }
        }

        if (state.offers.isNotEmpty().also { frame } && !state.paused) DayPanel(state)

        if (state.isGameOver.also { frame }) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color(0x73101418))
                    .pointerInput(state) { detectTapGestures { if (clock[1] > OVER_TIME) restart() } },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "Out of patience!\n${state.score} points on day ${state.day}" + (if (newBest) "\nNew best!" else "") +
                        BotScores.verdictLine(key, state.score) + "\nTap to play again",
                    color = Color.White,
                    fontSize = 24.sp,
                    lineHeight = 32.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .padding(20.dp)
                        .background(Color(0xE6161C22), RoundedCornerShape(20.dp))
                        .padding(horizontal = 22.dp, vertical = 18.dp),
                )
            }
        }

        if (state.paused.also { frame }) PausedOverlay { state.paused = false }
    }
}

/** The neighbour of [from] on the straightest way to [to]. */
private fun towards(from: Int, to: Int): Int {
    fun sign(n: Int) = n.coerceIn(-1, 1)
    return ShortcutState.index(
        ShortcutState.col(from) + sign(ShortcutState.col(to) - ShortcutState.col(from)),
        ShortcutState.row(from) + sign(ShortcutState.row(to) - ShortcutState.row(from)),
    )
}

@Composable
private fun ToolButton(label: String, modifier: Modifier, chosen: Boolean, onClick: () -> Unit, icon: DrawScope.(ink: Color) -> Unit) {
    Column(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (chosen) Color(0xFF37474F) else Panel)
            .clickable(onClick = onClick)
            .padding(vertical = 3.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Canvas(Modifier.padding(top = 1.dp).size(22.dp)) { icon(Color.White) }
        Text(label, color = if (chosen) Accent else Muted, fontSize = 10.5.sp, lineHeight = 14.sp, maxLines = 1, softWrap = false, overflow = TextOverflow.Visible)
    }
}

/** Between days: what the crew brought, and a choice of two extras. */
@Composable
private fun DayPanel(state: ShortcutState) {
    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0x99101418))
            .pointerInput(Unit) { detectTapGestures { } },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .padding(20.dp)
                .widthIn(max = 400.dp)
                .background(Color(0xFF161C22), RoundedCornerShape(20.dp))
                .padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("Day ${state.day}", color = Accent, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Text(
                "+${ShortcutState.DELIVERY} asphalt" + if (state.healed) "\nNobody gave up yesterday: +1 heart" else "",
                color = Color(0xFFCFD8DC), fontSize = 15.sp, textAlign = TextAlign.Center,
            )
            Text("Pick one more", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            for (perk in state.offers) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF2B363E))
                        .clickable { state.choose(perk) }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    Text(perk.title, color = Accent, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Text(perk.text, color = Color(0xFFCFD8DC), fontSize = 14.sp)
                }
            }
        }
    }
}
