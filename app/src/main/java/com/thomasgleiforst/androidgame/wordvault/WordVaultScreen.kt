package com.thomasgleiforst.androidgame.wordvault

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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.alpha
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
import com.thomasgleiforst.androidgame.common.BotScores
import com.thomasgleiforst.androidgame.common.GameFrame
import com.thomasgleiforst.androidgame.common.rememberHighScores
import com.thomasgleiforst.androidgame.wordvault.WordVaultState.Phase
import kotlin.math.sin

private val Bg = Color(0xFF13161C)
private val Gold = Color(0xFFE0B354)
private val TileEmpty = Color(0xFF1E232B)
private val TileBorder = Color(0xFF3A424E)
private val TileTyped = Color(0xFF6B7686)
private val CorrectColor = Color(0xFF3FA372)
private val PresentColor = Color(0xFFC9892B)
private val AbsentColor = Color(0xFF39404A)
private val KeyColor = Color(0xFF5A6472)
private val Dim = Color(0xFF9AA5B1)

private fun Mark.color(): Color = when (this) {
    Mark.CORRECT -> CorrectColor
    Mark.PRESENT -> PresentColor
    Mark.ABSENT -> AbsentColor
    Mark.UNKNOWN -> KeyColor
}

/** How long each tile of a new guess takes to turn over. */
private const val FLIP_MS = 220

/** The longest a whole row takes to turn over, so long words don't keep you waiting. */
private const val MAX_ROW_FLIP_MS = 1400

@Composable
fun WordVaultScreen(state: WordVaultState, onExit: () -> Unit) {
    val scores = rememberHighScores()
    var best by remember { mutableIntStateOf(scores.best(Game.WORD_VAULT.name)) }
    var newBest by remember { mutableStateOf(false) }
    // The game state isn't Compose state: bump this after every action to redraw.
    var tick by remember { mutableIntStateOf(0) }
    // The game is turn based, so there's nothing to pause; just clear the flag.
    state.paused = false

    // Turns over the tiles of the newest guess one by one.
    val reveal = remember { Animatable(1f) }
    var revealedRows by remember { mutableIntStateOf(state.guesses.size) }
    val shake = remember { Animatable(0f) }
    var lastReject by remember { mutableIntStateOf(state.rejectCount) }

    fun act(block: () -> Unit) {
        val wasOver = state.isGameOver
        block()
        if (!wasOver && state.isGameOver) {
            val previous = best
            best = scores.submit(Game.WORD_VAULT.name, state.score)
            newBest = best > previous
        }
        if (!state.isGameOver) newBest = false
        tick++
    }

    LaunchedEffect(state.guesses.size, state.vault) {
        if (state.guesses.size > revealedRows) {
            revealedRows = state.guesses.size
            reveal.snapTo(0f)
            reveal.animateTo(1f, tween((FLIP_MS * state.length).coerceAtMost(MAX_ROW_FLIP_MS)))
        } else {
            revealedRows = state.guesses.size
            reveal.snapTo(1f)
        }
    }
    LaunchedEffect(state.rejectCount) {
        if (state.rejectCount != lastReject) {
            lastReject = state.rejectCount
            shake.snapTo(0f)
            shake.animateTo(1f, tween(350))
            shake.snapTo(0f)
        }
    }
    // Restarting mid-run still counts the score so far.
    val restart = {
        if (!state.isGameOver) best = scores.submit(Game.WORD_VAULT.name, state.score)
        act { state.reset() }
    }
    val animating = reveal.value < 1f
    var askHint by remember { mutableStateOf(false) }

    if (askHint && state.canHint) {
        val now = state.pointsIfCrackedNext()
        val after = state.pointsIfCrackedNext(state.hinted.size + 1)
        AlertDialog(
            onDismissRequest = { askHint = false },
            containerColor = Color(0xFF1E232B),
            title = { Text("Use a hint?", color = Color.White) },
            text = {
                Text(
                    "A hint shows you one letter, but it costs a key: you'd go from ${state.keys} keys to ${state.keys - 1}. " +
                        "It also halves what this vault is worth: cracking it on your next guess would score " +
                        "${"%,d".format(after)} points instead of ${"%,d".format(now)}. " +
                        "A vault cracked with a hint never wins a key back.",
                    color = Dim,
                )
            },
            confirmButton = {
                TextButton(onClick = { askHint = false; act { state.hint() } }) { Text("Use hint", color = Gold) }
            },
            dismissButton = {
                TextButton(onClick = { askHint = false }) { Text("Cancel", color = Dim) }
            },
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
            Spacer(Modifier.height(6.dp))
            BoxWithConstraints(
                Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                val gap = 6.dp
                val byWidth = (min(maxWidth, 460.dp) - gap * (state.length - 1)) / state.length
                val byHeight = (maxHeight - gap * (state.maxGuesses - 1)) / state.maxGuesses
                val tile = min(min(byWidth, byHeight), 72.dp)
                Board(state, tile, gap, reveal.value, shake.value, tick)
            }
            Spacer(Modifier.height(6.dp))
            Status(state, tick, animating, newBest, best,
                onHint = { askHint = true },
                onNext = { act { state.next() } },
                onRestart = restart,
            )
            Spacer(Modifier.height(6.dp))
            Keyboard(
                state, tick,
                // Keep the old colours until the new row has turned over.
                marks = if (animating) state.keyMarksBefore() else state.keyMarks(),
                onKey = { c -> act { state.type(c) } },
                onBack = { act { state.backspace() } },
                onEnter = { act { if (!animating) state.enter() } },
            )
        }
    }
}

/** Keyboard colours from every guess but the newest. */
private fun WordVaultState.keyMarksBefore(): Map<Char, Mark> {
    val out = mutableMapOf<Char, Mark>()
    for (g in guesses.dropLast(1)) {
        marks(g).forEachIndexed { i, m -> if (m.ordinal > (out[g[i]] ?: Mark.UNKNOWN).ordinal) out[g[i]] = m }
    }
    for (i in hinted) out[secret[i]] = Mark.CORRECT
    return out
}

@Composable
private fun Header(state: WordVaultState, best: Int, tick: Int) {
    check(tick >= 0)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(end = 96.dp), // Room for the Menu button.
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("Vault ${state.vault + 1}", color = Gold, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text("${state.length} letters", color = Dim, fontSize = 13.sp)
            Text(
                "Score ${"%,d".format(state.score)}   Best ${"%,d".format(maxOf(best, state.score))}",
                color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold,
            )
            Text(BotScores.bar(Game.WORD_VAULT.name, state.score), color = Dim, fontSize = 13.sp)
        }
        Column(horizontalAlignment = Alignment.End) {
            Row {
                repeat(WordVaultState.START_KEYS) { i ->
                    Text(
                        "\uD83D\uDD11",
                        fontSize = 18.sp,
                        modifier = Modifier
                            .padding(start = 2.dp)
                            // Not a graphicsLayer block: keys isn't Compose state, so one would never rerun.
                            .alpha(if (i < state.keys) 1f else 0.18f),
                    )
                }
            }
            val streakText = if (state.streak > 0) "Streak ${state.streak}  ·  " else ""
            Text("$streakText×${"%.1f".format(state.multiplier)}", color = Dim, fontSize = 13.sp)
        }
    }
}

@Composable
private fun Board(state: WordVaultState, tile: Dp, gap: Dp, reveal: Float, shake: Float, tick: Int) {
    check(tick >= 0)
    Column(verticalArrangement = Arrangement.spacedBy(gap)) {
        for (row in 0 until state.maxGuesses) {
            val guess = state.guesses.getOrNull(row)
            val isNewest = guess != null && row == state.guesses.size - 1
            val isInput = row == state.guesses.size && state.phase == Phase.PLAYING
            val offset = if (isInput && shake > 0f) (sin(shake * 6 * Math.PI) * 10 * (1 - shake)).toFloat() else 0f
            Row(
                horizontalArrangement = Arrangement.spacedBy(gap),
                modifier = Modifier.graphicsLayer { translationX = offset * density },
            ) {
                val marks = guess?.let { state.marks(it) }
                for (i in 0 until state.length) {
                    when {
                        guess != null -> {
                            // Each tile of the newest row turns over in turn.
                            val t = if (isNewest) (reveal * state.length - i).coerceIn(0f, 1f) else 1f
                            val shown = t >= 0.5f
                            Tile(
                                letter = guess[i],
                                fill = if (shown) marks!![i].color() else TileEmpty,
                                border = if (shown) Color.Transparent else TileTyped,
                                size = tile,
                                scaleY = if (t < 1f) kotlin.math.abs(1f - 2f * t) else 1f,
                            )
                        }
                        isInput -> {
                            val typed = state.input.getOrNull(i)
                            val hintLetter = if (i in state.hinted) state.secret[i] else null
                            Tile(
                                letter = typed ?: hintLetter,
                                fill = TileEmpty,
                                border = if (typed != null) TileTyped else if (hintLetter != null) CorrectColor else TileBorder,
                                size = tile,
                                letterColor = if (typed == null && hintLetter != null) CorrectColor.copy(alpha = 0.8f) else Color.White,
                            )
                        }
                        else -> Tile(null, TileEmpty, TileBorder, tile)
                    }
                }
            }
        }
    }
}

@Composable
private fun Tile(
    letter: Char?,
    fill: Color,
    border: Color,
    size: Dp,
    scaleY: Float = 1f,
    letterColor: Color = Color.White,
) {
    Box(
        Modifier
            .size(size)
            .graphicsLayer { this.scaleY = scaleY }
            .clip(RoundedCornerShape(6.dp))
            .background(fill)
            .border(2.dp, border, RoundedCornerShape(6.dp)),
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
    state: WordVaultState,
    tick: Int,
    animating: Boolean,
    newBest: Boolean,
    best: Int,
    onHint: () -> Unit,
    onNext: () -> Unit,
    onRestart: () -> Unit,
) {
    check(tick >= 0)
    Box(Modifier.fillMaxWidth().heightIn(min = 64.dp), contentAlignment = Alignment.Center) {
        when {
            animating -> {}
            state.phase == Phase.PLAYING -> Row(
                Modifier.widthIn(max = 460.dp).fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    state.message ?: "${state.guessesLeft} guesses left",
                    color = if (state.message != null) PresentColor else Dim,
                    fontSize = 15.sp,
                    modifier = Modifier.weight(1f),
                )
                if (state.canHint) {
                    Pill(if (state.hinted.isEmpty()) "Hint (1 key)" else "Another hint (1 key)", Color(0xFF2A313B), Gold, onHint)
                } else if (state.hintBlockedByKeys && state.message == null) {
                    Text("No hints on your last key", color = Dim, fontSize = 13.sp)
                }
            }
            state.phase == Phase.CRACKED -> Banner(
                title = "Cracked! +${"%,d".format(state.lastPoints)}" + if (state.lastKeyWon) "  +1 key" else "",
                subtitle = "${state.secret.uppercase()} in ${state.guesses.size}",
                titleColor = CorrectColor,
                button = "Next vault", onClick = onNext,
            )
            state.phase == Phase.FAILED -> Banner(
                title = "Locked out. It was ${state.secret.uppercase()}",
                subtitle = "You lost a key",
                titleColor = PresentColor,
                button = "Next vault", onClick = onNext,
            )
            else -> Banner(
                title = (if (newBest) "New best! " else "") + "Out of keys. It was ${state.secret.uppercase()}",
                subtitle = "${state.cracked} vaults cracked, ${"%,d".format(state.score)} points (best ${"%,d".format(best)})" +
                    BotScores.verdictLine(Game.WORD_VAULT.name, state.score),
                titleColor = Gold,
                button = "New run", onClick = onRestart,
            )
        }
    }
}

@Composable
private fun Banner(title: String, subtitle: String, titleColor: Color, button: String, onClick: () -> Unit) {
    Row(Modifier.widthIn(max = 460.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = titleColor, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Text(subtitle, color = Dim, fontSize = 13.sp)
        }
        Pill(button, Gold, Bg, onClick)
    }
}

@Composable
private fun Pill(text: String, bg: Color, fg: Color, onClick: () -> Unit) {
    Text(
        text,
        color = fg,
        fontWeight = FontWeight.Bold,
        fontSize = 15.sp,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
    )
}

private val ROWS = listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")

@Composable
private fun Keyboard(
    state: WordVaultState,
    tick: Int,
    marks: Map<Char, Mark>,
    onKey: (Char) -> Unit,
    onBack: () -> Unit,
    onEnter: () -> Unit,
) {
    check(tick >= 0)
    val playing = state.phase == Phase.PLAYING
    Column(
        Modifier.widthIn(max = 560.dp).fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        ROWS.forEachIndexed { r, letters ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                if (r == 1) Spacer(Modifier.weight(0.5f))
                if (r == 2) Key("Enter", 1.5f, if (playing) Gold.copy(alpha = 0.85f) else KeyColor, Bg, onEnter)
                letters.forEach { c ->
                    Key(c.uppercase(), 1f, (marks[c] ?: Mark.UNKNOWN).color(), Color.White) { onKey(c) }
                }
                if (r == 2) Key("\u232B", 1.5f, KeyColor, Color.White, onBack)
                if (r == 1) Spacer(Modifier.weight(0.5f))
            }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.Key(
    label: String,
    weight: Float,
    bg: Color,
    fg: Color,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .weight(weight)
            .height(54.dp)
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
