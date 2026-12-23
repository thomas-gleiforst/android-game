package com.thomasgleiforst.androidgame.alchemy

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import com.thomasgleiforst.androidgame.Game
import com.thomasgleiforst.androidgame.alchemy.AlchemyState.Phase
import com.thomasgleiforst.androidgame.common.BotScores
import com.thomasgleiforst.androidgame.common.GameFrame
import com.thomasgleiforst.androidgame.common.rememberHighScores
import kotlin.math.sin

private val Bg = Color(0xFF15121C)
private val Violet = Color(0xFFB388FF)
private val Elixir = Color(0xFF4DD0B5)
private val Gold = Color(0xFFE8C25A)
private val TileFill = Color(0xFF241F2E)
private val TileEdge = Color(0xFF443B55)
private val Match = Color(0xFF3FA372)
private val KeyColor = Color(0xFF4A4358)
private val Dim = Color(0xFFA79FB5)
private val Warn = Color(0xFFE59A4C)

private fun fmt(n: Int) = "%,d".format(n)

@Composable
fun AlchemyScreen(state: AlchemyState, onExit: () -> Unit) {
    val scores = rememberHighScores()
    val key = Game.WORD_ALCHEMY.name
    var best by remember { mutableIntStateOf(scores.best(key)) }
    // The best before this run, so the end banner can say when it was beaten.
    var bestBeforeRun by remember { mutableIntStateOf(if (state.hasProgress) minOf(best, state.score) else best) }
    // The game state isn't Compose state: bump this after every action to redraw.
    var tick by remember { mutableIntStateOf(0) }
    // Turn based, so there's nothing to pause; just clear the flag.
    state.paused = false

    val shake = remember { Animatable(0f) }
    var lastReject by remember { mutableIntStateOf(state.rejectCount) }
    var ask by remember { mutableStateOf<String?>(null) }

    fun act(block: () -> Unit) {
        block()
        if (state.score > best) best = scores.submit(key, state.score)
        tick++
    }

    // The best is kept up to date as you score, so there's nothing to record here.
    val restart = {
        act { state.reset() }
        bestBeforeRun = best
    }

    LaunchedEffect(state.rejectCount) {
        if (state.rejectCount != lastReject) {
            lastReject = state.rejectCount
            shake.snapTo(0f)
            shake.animateTo(1f, tween(350))
            shake.snapTo(0f)
        }
    }

    when (ask) {
        "hint" -> Confirm(
            title = "Use a hint?",
            text = "A hint shows the next word on a shortest way to ${state.goal.uppercase()}. It costs ${AlchemyState.HINT_COST} drop of elixir and halves what this recipe is worth.",
            yes = "Show me",
            onYes = { ask = null; act { state.hint() } },
            onNo = { ask = null },
        )
        "skip" -> Confirm(
            title = "Skip this recipe?",
            text = "Skipping pours away ${AlchemyState.SKIP_COST} drops of elixir and scores nothing, but shows you a way it could be done." +
                if (state.drops <= AlchemyState.SKIP_COST) " You only have ${state.drops} left, so this ends the run." else "",
            yes = "Skip",
            onYes = { ask = null; act { state.skip() } },
            onNo = { ask = null },
        )
    }

    GameFrame(onExit, background = Bg, game = state, onRestart = restart) {
        Column(
            Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            check(tick >= 0)
            Header(state, best, tick)
            Spacer(Modifier.height(8.dp))
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                val gap = 5.dp
                val tile = min((min(maxWidth, 420.dp) - 56.dp - gap * (WordGraph.MAX_LENGTH - 1)) / WordGraph.MAX_LENGTH, 46.dp)
                Workbench(state, tile, gap, shake.value, tick)
            }
            Spacer(Modifier.height(6.dp))
            Status(
                state, tick, best, newBest = state.score > bestBeforeRun,
                onUndo = { act { state.undo() } },
                onCopy = { act { state.copyCurrent() } },
                onHint = { ask = "hint" },
                onSkip = { ask = "skip" },
                onNext = { act { state.next() } },
                onRestart = restart,
            )
            Spacer(Modifier.height(6.dp))
            Keyboard(
                state, tick,
                onKey = { c -> act { state.type(c) } },
                onBack = { act { state.backspace() } },
                onEnter = { act { state.enter() } },
            )
        }
    }
}

@Composable
private fun Confirm(title: String, text: String, yes: String, onYes: () -> Unit, onNo: () -> Unit) {
    AlertDialog(
        onDismissRequest = onNo,
        containerColor = TileFill,
        title = { Text(title, color = Color.White) },
        text = { Text(text, color = Dim) },
        confirmButton = { TextButton(onClick = onYes) { Text(yes, color = Violet) } },
        dismissButton = { TextButton(onClick = onNo) { Text("Cancel", color = Dim) } },
    )
}

@Composable
private fun Header(state: AlchemyState, best: Int, tick: Int) {
    check(tick >= 0)
    Row(
        Modifier.fillMaxWidth().padding(end = 96.dp), // Room for the Menu button.
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("Recipe ${state.recipe + 1}", color = Violet, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text(
                "Score ${fmt(state.score)}   Best ${fmt(maxOf(best, state.score))}",
                color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold,
            )
            Text(BotScores.bar(Game.WORD_ALCHEMY.name, state.score), color = Dim, fontSize = 13.sp)
        }
        Flask(state.drops)
    }
}

/** The elixir left, as a bar of drops with the count beside it. */
@Composable
private fun Flask(drops: Int) {
    Column(horizontalAlignment = Alignment.End) {
        Text(
            "$drops drops",
            color = if (drops <= 3) Warn else Elixir,
            fontSize = 14.sp, fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(3.dp))
        Box(
            Modifier
                .width(84.dp)
                .height(10.dp)
                .clip(RoundedCornerShape(50))
                .background(TileFill)
                .border(1.dp, TileEdge, RoundedCornerShape(50)),
        ) {
            Box(
                Modifier
                    .fillMaxWidth(drops.coerceIn(0, AlchemyState.MAX_DROPS) / AlchemyState.MAX_DROPS.toFloat())
                    .height(10.dp)
                    .background(if (drops <= 3) Warn else Elixir),
            )
        }
    }
}

/** The chain of words so far, the word being typed, and the goal at the bottom. */
@Composable
private fun Workbench(state: AlchemyState, tile: Dp, gap: Dp, shake: Float, tick: Int) {
    check(tick >= 0)
    val scroll = rememberScrollState()
    LaunchedEffect(state.chain.size, state.phase, state.recipe) { scroll.animateScrollTo(scroll.maxValue) }
    Column(
        Modifier.widthIn(max = 420.dp).fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            "Turn ${state.start.uppercase()} into ${state.goal.uppercase()}   ·   par ${state.par}",
            color = Dim, fontSize = 14.sp,
        )
        Spacer(Modifier.height(6.dp))
        Column(
            Modifier.weight(1f, fill = false).verticalScroll(scroll),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            val moves = state.movesUsed()
            state.chain.forEachIndexed { i, word ->
                if (i > 0) MoveBadge(moves[i - 1])
                val isCurrent = i == state.chain.lastIndex
                WordRow(
                    word, tile, gap,
                    matches = state.matchesGoal(word),
                    fill = if (word == state.goal) Gold.copy(alpha = 0.85f) else TileFill,
                    edge = if (isCurrent) Violet else TileEdge,
                    faded = !isCurrent && word != state.goal,
                )
            }
            if (state.phase == Phase.PLAYING) {
                val typed = state.input
                val next = if (typed.length > 0) WordGraph.classify(state.current, typed) else null
                MoveBadge(next, hint = if (typed.isEmpty()) state.hintWord?.let { "Hint: ${it.uppercase()}" } else null)
                val offset = if (shake > 0f) (sin(shake * 6 * Math.PI) * 10 * (1 - shake)).toFloat() else 0f
                Box(Modifier.graphicsLayer { translationX = offset * density }) {
                    InputRow(typed, state.hintWord, tile, gap)
                }
            }
            if (state.phase == Phase.SKIPPED || state.phase == Phase.OVER) {
                if (state.answer.size > 1) {
                    Spacer(Modifier.height(4.dp))
                    Text("One way from here:", color = Dim, fontSize = 13.sp)
                    state.answer.drop(1).forEach { w ->
                        WordRow(w, tile * 0.75f, gap, matches = state.matchesGoal(w), fill = TileFill, edge = TileEdge, faded = true)
                    }
                }
            }
        }
        if (state.chain.last() != state.goal) {
            Spacer(Modifier.height(6.dp))
            Text("goal", color = Gold, fontSize = 12.sp)
            WordRow(state.goal, tile, gap, matches = List(state.goal.length) { false }, fill = TileFill, edge = Gold, letterColor = Gold)
        }
    }
}

@Composable
private fun MoveBadge(move: Move?, hint: String? = null) {
    val text = hint ?: move?.let { "${it.symbol}  ${it.label}" } ?: "↓"
    Text(text, color = if (hint != null) Violet else Dim.copy(alpha = 0.8f), fontSize = 12.sp, modifier = Modifier.height(16.dp))
}

@Composable
private fun WordRow(
    word: String,
    tile: Dp,
    gap: Dp,
    matches: List<Boolean>,
    fill: Color,
    edge: Color,
    faded: Boolean = false,
    letterColor: Color = Color.White,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(gap),
        modifier = Modifier.graphicsLayer { alpha = if (faded) 0.6f else 1f },
    ) {
        word.forEachIndexed { i, c ->
            Tile(c, if (matches.getOrElse(i) { false } && fill == TileFill) Match else fill, edge, tile, letterColor)
        }
    }
}

@Composable
private fun InputRow(typed: String, hint: String?, tile: Dp, gap: Dp) {
    val slots = maxOf(typed.length + 1, hint?.length ?: 0, WordGraph.MIN_LENGTH).coerceAtMost(WordGraph.MAX_LENGTH)
    Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
        for (i in 0 until slots) {
            val c = typed.getOrNull(i)
            val ghost = if (typed.isEmpty()) hint?.getOrNull(i) else null
            Tile(
                letter = c ?: ghost,
                fill = Color.Transparent,
                edge = if (c != null) Dim else TileEdge,
                size = tile,
                letterColor = if (c != null) Color.White else Violet.copy(alpha = 0.6f),
            )
        }
    }
}

@Composable
private fun Tile(letter: Char?, fill: Color, edge: Color, size: Dp, letterColor: Color = Color.White) {
    Box(
        Modifier
            .size(size)
            .clip(RoundedCornerShape(6.dp))
            .background(fill)
            .border(2.dp, edge, RoundedCornerShape(6.dp)),
        contentAlignment = Alignment.Center,
    ) {
        if (letter != null) {
            Text(
                letter.uppercaseChar().toString(),
                color = letterColor,
                fontSize = (size.value * 0.5f).sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun Status(
    state: AlchemyState,
    tick: Int,
    best: Int,
    newBest: Boolean,
    onUndo: () -> Unit,
    onCopy: () -> Unit,
    onHint: () -> Unit,
    onSkip: () -> Unit,
    onNext: () -> Unit,
    onRestart: () -> Unit,
) {
    check(tick >= 0)
    Box(Modifier.widthIn(max = 560.dp).fillMaxWidth().height(76.dp), contentAlignment = Alignment.Center) {
        when (state.phase) {
            Phase.PLAYING -> Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    state.message ?: "Moves ${state.moves}  ·  par ${state.par}  ·  each word costs a drop",
                    color = if (state.message != null) Warn else Dim,
                    fontSize = 13.sp,
                    maxLines = 1,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Pill("Edit ${state.current.uppercase()}", TileFill, Color.White, true, onCopy, Modifier.weight(1.6f))
                    Pill("Undo", TileFill, Color.White, state.canUndo, onUndo, Modifier.weight(1f))
                    Pill("Hint", TileFill, Violet, state.canHint, onHint, Modifier.weight(1f))
                    Pill("Skip", TileFill, Warn, true, onSkip, Modifier.weight(1f))
                }
            }
            Phase.SOLVED -> Banner(
                title = "${state.rating()}! +${fmt(state.lastPoints)}" + if (state.lastDrops > 0) "  +${state.lastDrops} drops" else "",
                subtitle = "${state.moves} moves (par ${state.par})" + flairText(state),
                titleColor = Match,
                button = "Next recipe", onClick = onNext,
            )
            Phase.SKIPPED -> Banner(
                title = "Skipped  −${AlchemyState.SKIP_COST} drops",
                subtitle = "Scroll up to see a way it could be done",
                titleColor = Warn,
                button = "Next recipe", onClick = onNext,
            )
            Phase.OVER -> Banner(
                title = (if (newBest) "New best! " else "") + "The flask is dry",
                subtitle = "${state.solved} recipes, ${fmt(state.score)} points (best ${fmt(maxOf(best, state.score))})" +
                    BotScores.verdictLine(Game.WORD_ALCHEMY.name, state.score),
                titleColor = Gold,
                button = "New run", onClick = onRestart,
            )
        }
    }
}

private fun flairText(state: AlchemyState): String {
    val kinds = state.movesUsed().toSet().size
    return if (kinds > 1) "  ·  flair ×${"%.2f".format(1 + AlchemyState.FLAIR_BONUS * (kinds - 1)).trimEnd('0').trimEnd('.')}" else ""
}

@Composable
private fun Banner(title: String, subtitle: String, titleColor: Color, button: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = titleColor, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Text(subtitle, color = Dim, fontSize = 13.sp)
        }
        Pill(button, Violet, Bg, enabled = true, onClick = onClick, modifier = Modifier.padding(start = 8.dp))
    }
}

@Composable
private fun Pill(text: String, bg: Color, fg: Color, enabled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Text(
        text,
        color = fg,
        fontWeight = FontWeight.Bold,
        fontSize = 14.sp,
        textAlign = TextAlign.Center,
        maxLines = 1,
        modifier = modifier
            .graphicsLayer { alpha = if (enabled) 1f else 0.35f }
            .clip(RoundedCornerShape(50))
            .background(bg)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 9.dp),
    )
}

private val ROWS = listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")

@Composable
private fun Keyboard(state: AlchemyState, tick: Int, onKey: (Char) -> Unit, onBack: () -> Unit, onEnter: () -> Unit) {
    check(tick >= 0)
    val playing = state.phase == Phase.PLAYING
    // Letters of the goal glow a little, as a nudge.
    val goalLetters = state.goal.toSet()
    Column(Modifier.widthIn(max = 560.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        ROWS.forEachIndexed { r, letters ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                if (r == 1) Spacer(Modifier.weight(0.5f))
                if (r == 2) Key("Enter", 1.5f, if (playing) Violet else KeyColor, Bg, onEnter)
                letters.forEach { c ->
                    Key(c.uppercase(), 1f, if (c in goalLetters) Color(0xFF5E4F78) else KeyColor, Color.White) { onKey(c) }
                }
                if (r == 2) Key("⌫", 1.5f, KeyColor, Color.White, onBack)
                if (r == 1) Spacer(Modifier.weight(0.5f))
            }
        }
    }
}

@Composable
private fun RowScope.Key(label: String, weight: Float, bg: Color, fg: Color, onClick: () -> Unit) {
    Box(
        Modifier
            .weight(weight)
            .height(52.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            color = fg,
            fontSize = if (label.length > 1) 14.sp else 19.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
    }
}
