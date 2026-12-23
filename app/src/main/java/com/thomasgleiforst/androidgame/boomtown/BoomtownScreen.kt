package com.thomasgleiforst.androidgame.boomtown

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.NonSkippableComposable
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
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import com.thomasgleiforst.androidgame.Game
import com.thomasgleiforst.androidgame.boomtown.BoomtownState.Companion.BUY
import com.thomasgleiforst.androidgame.boomtown.BoomtownState.Companion.CAFE
import com.thomasgleiforst.androidgame.boomtown.BoomtownState.Companion.CARD
import com.thomasgleiforst.androidgame.boomtown.BoomtownState.Companion.CHOOSE
import com.thomasgleiforst.androidgame.boomtown.BoomtownState.Companion.DISTRICT
import com.thomasgleiforst.androidgame.boomtown.BoomtownState.Companion.DISTRICT_NAMES
import com.thomasgleiforst.androidgame.boomtown.BoomtownState.Companion.EVENT
import com.thomasgleiforst.androidgame.boomtown.BoomtownState.Companion.HOP_TIME
import com.thomasgleiforst.androidgame.boomtown.BoomtownState.Companion.HUMAN
import com.thomasgleiforst.androidgame.boomtown.BoomtownState.Companion.JACKPOT
import com.thomasgleiforst.androidgame.boomtown.BoomtownState.Companion.KIND
import com.thomasgleiforst.androidgame.boomtown.BoomtownState.Companion.LEVEL_MULT
import com.thomasgleiforst.androidgame.boomtown.BoomtownState.Companion.LOT
import com.thomasgleiforst.androidgame.boomtown.BoomtownState.Companion.MAX_LEVEL
import com.thomasgleiforst.androidgame.boomtown.BoomtownState.Companion.MAX_PLAYERS
import com.thomasgleiforst.androidgame.boomtown.BoomtownState.Companion.NAMES
import com.thomasgleiforst.androidgame.boomtown.BoomtownState.Companion.OFFER
import com.thomasgleiforst.androidgame.boomtown.BoomtownState.Companion.OVER
import com.thomasgleiforst.androidgame.boomtown.BoomtownState.Companion.PARTY
import com.thomasgleiforst.androidgame.boomtown.BoomtownState.Companion.PARTY_SPACE
import com.thomasgleiforst.androidgame.boomtown.BoomtownState.Companion.PAYDAY
import com.thomasgleiforst.androidgame.boomtown.BoomtownState.Companion.PLAYER_NAMES
import com.thomasgleiforst.androidgame.boomtown.BoomtownState.Companion.ROLL
import com.thomasgleiforst.androidgame.boomtown.BoomtownState.Companion.ROUND_CHOICES
import com.thomasgleiforst.androidgame.boomtown.BoomtownState.Companion.SETUP
import com.thomasgleiforst.androidgame.boomtown.BoomtownState.Companion.SIZE
import com.thomasgleiforst.androidgame.boomtown.BoomtownState.Companion.START
import com.thomasgleiforst.androidgame.boomtown.BoomtownState.Companion.STORM
import com.thomasgleiforst.androidgame.boomtown.BoomtownState.Companion.STORM_PER_LEVEL
import com.thomasgleiforst.androidgame.boomtown.BoomtownState.Companion.STYLE
import com.thomasgleiforst.androidgame.boomtown.BoomtownState.Companion.TAX
import com.thomasgleiforst.androidgame.boomtown.BoomtownState.Companion.TAX_SPACE
import com.thomasgleiforst.androidgame.boomtown.BoomtownState.Companion.UPGRADE
import com.thomasgleiforst.androidgame.boomtown.BoomtownState.Companion.WINS_KEY
import com.thomasgleiforst.androidgame.boomtown.BoomtownState.Companion.baseRent
import com.thomasgleiforst.androidgame.boomtown.BoomtownState.Companion.partner
import com.thomasgleiforst.androidgame.boomtown.BoomtownState.Companion.price
import com.thomasgleiforst.androidgame.boomtown.BoomtownState.Companion.upgradeCost
import com.thomasgleiforst.androidgame.common.BotScores
import com.thomasgleiforst.androidgame.common.GameFrame
import com.thomasgleiforst.androidgame.common.PausedOverlay
import com.thomasgleiforst.androidgame.common.rememberGameLoop
import com.thomasgleiforst.androidgame.common.rememberHighScores
import kotlin.math.PI
import kotlin.math.sin

private val bg = Color(0xFF14161F)
private val tile = Color(0xFF232836)
private val panel = Color(0xFF1C212C)
private val muted = Color(0xFFB0BEC5)
private val gold = Color(0xFFFFD54F)

internal val playerColors = listOf(Color(0xFF4FC3F7), Color(0xFFFF8A65), Color(0xFFBA68C8), Color(0xFF9CCC65))
internal val districtColors = listOf(
    Color(0xFF8D6E63), Color(0xFF7CB342), Color(0xFFFFA726),
    Color(0xFFEC407A), Color(0xFF26A69A), Color(0xFF5C6BC0),
)

private fun money(v: Int) = "\$" + "%,d".format(v)

/**
 * Where space [i] sits on a ring [cols] wide and [rows] tall. Start is bottom right, and play
 * runs left along the bottom, up the left side, across the top and down the right side.
 */
private fun gridPos(i: Int, cols: Int, rows: Int): Pair<Int, Int> {
    val left = cols - 1
    val top = left + rows - 1
    val right = top + cols - 1
    return when {
        i <= left -> (left - i) to (rows - 1)
        i <= top -> 0 to (rows - 1 - (i - left))
        i <= right -> (i - top) to 0
        else -> (cols - 1) to (i - right)
    }
}

/** The board's shape: tall on phones, wide in landscape, square otherwise. */
private class BoardShape(availW: Dp, availH: Dp) {
    val cols: Int
    val rows: Int
    val cellW: Dp
    val cellH: Dp

    init {
        when {
            availH > availW * 1.15f -> { cols = 5; rows = 7 }
            availW > availH * 1.15f -> { cols = 7; rows = 5 }
            else -> { cols = 6; rows = 6 }
        }
        var w = availW / cols
        val h = min(availH / rows, w * 1.05f)
        if (h < w * 0.75f) w = h / 0.75f
        cellW = w
        cellH = h
    }

    val width get() = cellW * cols
    val height get() = cellH * rows
}

internal fun icon(kind: Int) = when (kind) {
    START -> "🏁"
    EVENT -> "❓"
    TAX_SPACE -> "🧾"
    CAFE -> "☕"
    JACKPOT -> "💰"
    STORM -> "⛈"
    PARTY_SPACE -> "🎉"
    else -> ""
}

/** Where things are on screen, in pixels from the game's top-left, so coins can fly between them. */
private class Spots {
    var root = Offset.Zero
    val cards = Array(MAX_PLAYERS) { Rect.Zero }
    var board = Offset.Zero
    var cellW = 0f
    var cellH = 0f
    var cols = 6
    var rows = 6

    fun card(p: Int) = cards[p].center - root
    fun cell(i: Int): Offset {
        val (gx, gy) = gridPos(i, cols, rows)
        return board - root + Offset((gx + 0.5f) * cellW, (gy + 0.5f) * cellH)
    }
}

private const val FLIGHT = 0.75f
private const val FLOAT = 1.5f

private class Flight(val from: Offset, val to: Offset, val amount: Int, val start: Float)
private class Floater(val player: Int, var amount: Int, val start: Float)

/** Coins in the air and the +/- amounts rising off the player cards. */
private class Effects {
    var clock = 0f
    val flights = mutableListOf<Flight>()
    val floaters = mutableListOf<Floater>()

    fun take(state: BoomtownState, spots: Spots) {
        while (state.fx.isNotEmpty()) {
            val m = state.fx.removeFirst()
            val from = if (m.from >= 0) spots.card(m.from) else spots.cell(m.space)
            val to = if (m.to >= 0) spots.card(m.to) else spots.cell(m.space)
            flights += Flight(from, to, m.amount, clock)
            if (m.from >= 0) floater(m.from, -m.amount, clock)
            if (m.to >= 0) floater(m.to, m.amount, clock + FLIGHT)
        }
        flights.removeAll { clock - it.start > FLIGHT }
        floaters.removeAll { clock - it.start > FLOAT }
    }

    /** Several payments at once (a block party) add up into one number. */
    private fun floater(p: Int, amount: Int, start: Float) {
        val same = floaters.firstOrNull { it.player == p && kotlin.math.abs(it.start - start) < 0.1f && (it.amount > 0) == (amount > 0) }
        if (same != null) same.amount += amount else floaters += Floater(p, amount, start)
    }
}

@Composable
fun BoomtownScreen(state: BoomtownState, onExit: () -> Unit) {
    val scores = rememberHighScores()
    var wins by remember { mutableIntStateOf(scores.best(WINS_KEY)) }
    var newBest by remember { mutableStateOf(false) }
    var selected by remember { mutableIntStateOf(-1) }
    val spots = remember { Spots() }
    val effects = remember { Effects() }
    val frame by rememberGameLoop { dt ->
        val wasOver = state.isGameOver
        state.update(dt)
        if (!state.paused) effects.clock += dt
        effects.take(state, spots)
        if (!wasOver && state.isGameOver) {
            if (!state.out[HUMAN]) {
                // Each game length keeps its own best; the menu's headline best is the top of them.
                val key = BoomtownState.bestKey(state.maxRounds)
                val previous = scores.best(key)
                newBest = scores.submit(key, state.netWorth(HUMAN)) > previous
                scores.submit(Game.BOOMTOWN.name, state.netWorth(HUMAN))
            }
            if (state.humanWon) wins = scores.submit(WINS_KEY, wins + 1)
        }
    }
    val onTap = { i: Int -> selected = if (selected == i) -1 else i }
    val restart = { again: Boolean ->
        state.reset()
        newBest = false
        selected = -1
        if (again) state.start()
    }
    val keepPlaying = {
        state.keepPlaying()
        newBest = false
        selected = -1
    }

    GameFrame(
        onExit, background = bg, game = state,
        // Back to the setup screen, which still has the last choices picked.
        onRestart = { restart(false) },
        restartNote = { "An unfinished game doesn't count for your best or your wins." },
    ) {
        // Read every frame, so the pause screen comes and goes with the game.
        val f = frame
        // The best for the rounds setting picked (or being played).
        val best = scores.best(BoomtownState.bestKey(state.maxRounds))
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .onGloballyPositioned { spots.root = it.positionInRoot() }
                .safeDrawingPadding()
                .padding(8.dp)
        ) {
            val wide = maxWidth > maxHeight
            if (wide) {
                val shape = BoardShape(maxWidth * 0.6f, maxHeight)
                Row {
                    Board(state, f, shape, selected, spots, onTap)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f).fillMaxHeight()) {
                        Header(state, f)
                        Players(state, f, spots)
                        Spacer(Modifier.height(8.dp))
                        Panel(state, f, selected, best, wins, newBest, restart, keepPlaying, Modifier.weight(1f))
                    }
                }
            } else {
                // Leave room for the header, players and a panel big enough for the buttons.
                val shape = BoardShape(maxWidth, (maxHeight - 360.dp).coerceAtLeast(maxWidth * 0.8f))
                Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Header(state, f)
                    Players(state, f, spots)
                    Spacer(Modifier.height(6.dp))
                    Board(state, f, shape, selected, spots, onTap)
                    Spacer(Modifier.height(6.dp))
                    Panel(state, f, selected, best, wins, newBest, restart, keepPlaying, Modifier.weight(1f))
                }
            }
        }
        MoneyLayer(effects, spots, f)
        if (state.paused) PausedOverlay { state.paused = false }
    }
}

@Composable
private fun MoneyLayer(effects: Effects, spots: Spots, frame: Long) {
    check(frame >= 0)
    val density = LocalDensity.current
    val now = effects.clock
    Box(Modifier.fillMaxSize()) {
        for (fl in effects.flights) {
            val t = ((now - fl.start) / FLIGHT).coerceIn(0f, 1f)
            val e = t * t * (3 - 2 * t)
            val lift = with(density) { 50.dp.toPx() } * sin(PI.toFloat() * t)
            val p = Offset(fl.from.x + (fl.to.x - fl.from.x) * e, fl.from.y + (fl.to.y - fl.from.y) * e - lift)
            with(density) {
                Text(
                    "🪙 ${money(fl.amount)}",
                    color = Color(0xFF3E2C00), fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                    modifier = Modifier
                        .offset(p.x.toDp() - 30.dp, p.y.toDp() - 12.dp)
                        .background(gold, RoundedCornerShape(50))
                        .padding(horizontal = 7.dp, vertical = 2.dp),
                )
            }
        }
        for (fl in effects.floaters) {
            val age = now - fl.start
            if (age < 0f) continue
            val t = age / FLOAT
            val c = spots.card(fl.player)
            with(density) {
                Text(
                    (if (fl.amount > 0) "+" else "−") + money(kotlin.math.abs(fl.amount)),
                    color = (if (fl.amount > 0) Color(0xFF69F0AE) else Color(0xFFFF5252)).copy(alpha = (1f - t * t).coerceIn(0f, 1f)),
                    fontSize = 18.sp, fontWeight = FontWeight.Black, maxLines = 1,
                    modifier = Modifier.offset(c.x.toDp() - 10.dp, c.y.toDp() - 8.dp - 34.dp * t),
                )
            }
        }
    }
}

@Composable
@NonSkippableComposable
private fun Header(state: BoomtownState, frame: Long) {
    check(frame >= 0)
    Row(
        Modifier.fillMaxWidth().height(44.dp).padding(end = 90.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Boomtown", color = gold, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        if (state.phase != SETUP) {
            Spacer(Modifier.width(12.dp))
            Text(if (state.endless) "Round ${state.round}" else "Round ${state.round}/${state.maxRounds}", color = muted, fontSize = 14.sp)
            if (state.boom() > 1f) {
                Spacer(Modifier.width(8.dp))
                Text("Rent ×${"%.1f".format(state.boom())}", color = Color(0xFFFF8A65), fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
            // The jackpot is on the board too, so it gives way to the rent multiplier.
            if (state.boom() == 1f) {
                Spacer(Modifier.width(10.dp))
                Text("💰 ${money(state.pot)}", color = gold, fontSize = 14.sp, maxLines = 1)
            }
        }
    }
}

@Composable
@NonSkippableComposable
private fun Players(state: BoomtownState, frame: Long, spots: Spots) {
    check(frame >= 0)
    if (state.phase == SETUP) return
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (p in 0 until state.players) {
            val active = p == state.current && state.phase != OVER
            val c = playerColors[p]
            // Rolls the number up or down, so you can see money come and go.
            val shown by animateIntAsState(state.cash[p], tween(700), label = "cash$p")
            Column(
                Modifier
                    .weight(1f)
                    .onGloballyPositioned { spots.cards[p] = it.boundsInRoot() }
                    .background(if (active) c.copy(alpha = 0.18f) else panel, RoundedCornerShape(10.dp))
                    .border(if (active) 2.dp else 0.dp, if (active) c else Color.Transparent, RoundedCornerShape(10.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(9.dp).background(c, CircleShape))
                    Spacer(Modifier.width(5.dp))
                    Text(PLAYER_NAMES[p], color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    Spacer(Modifier.weight(1f))
                    if (!state.out[p]) Text(
                        "🧭${state.steer[p]}" + if (state.shield[p]) "🛡" else "",
                        color = muted, fontSize = 11.sp, maxLines = 1,
                    )
                }
                if (state.out[p]) {
                    Text("Broke", color = Color(0xFFEF5350), fontSize = 15.sp, fontWeight = FontWeight.Bold)
                } else {
                    Text(money(shown), color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
        }
    }
}

@Composable
@NonSkippableComposable
private fun Board(state: BoomtownState, frame: Long, shape: BoardShape, selected: Int, spots: Spots, onTap: (Int) -> Unit) {
    check(frame >= 0)
    val cw = shape.cellW
    val ch = shape.cellH
    val cols = shape.cols
    val rows = shape.rows
    val choosing = state.phase == CHOOSE && state.current == HUMAN
    val targets = if (choosing) state.moveOptions().associateBy { state.destination(HUMAN, it) } else emptyMap()
    Box(
        Modifier
            .size(shape.width, shape.height)
            .onGloballyPositioned {
                spots.board = it.positionInRoot()
                spots.cellW = it.size.width / cols.toFloat()
                spots.cellH = it.size.height / rows.toFloat()
                spots.cols = cols
                spots.rows = rows
            }
    ) {
        for (i in 0 until SIZE) {
            val (gx, gy) = gridPos(i, cols, rows)
            SpaceCell(
                state, i, cw, ch, selected = i == selected, step = targets[i],
                modifier = Modifier
                    .offset(cw * gx, ch * gy)
                    .size(cw, ch)
                    .padding(1.5.dp)
                    .clickable {
                        val steps = targets[i]
                        if (steps != null) state.choose(steps) else onTap(i)
                    },
            )
        }
        Box(Modifier.offset(cw, ch).size(cw * (cols - 2), ch * (rows - 2)).padding(6.dp)) {
            Centre(state, min(cw, ch))
        }
        val hop = (HOP_TIME * 1000 * (if (state.fast) 0.4f else 0.85f)).toInt()
        val tok = min(cw * 0.26f, ch * 0.3f)
        val gap = 2.dp
        for (p in 0 until MAX_PLAYERS) {
            val here = state.pos[p]
            val (gx, gy) = gridPos(here, cols, rows)
            // Share the cell with anyone else standing on it, side by side.
            val others = (0 until state.players).filter { !state.out[it] && state.pos[it] == here }
            val k = others.indexOf(p).coerceAtLeast(0)
            val n = others.size.coerceAtLeast(1)
            val startX = (cw - tok * n - gap * (n - 1)) / 2
            val x by animateDpAsState(cw * gx + startX + (tok + gap) * k, tween(hop), label = "x$p")
            val y by animateDpAsState(ch * gy + ch * 0.56f - tok / 2, tween(hop), label = "y$p")
            if (p < state.players && !state.out[p] && state.phase != SETUP) {
                Box(
                    Modifier
                        .offset(x, y)
                        .size(tok)
                        .background(playerColors[p], CircleShape)
                        .border(1.5.dp, Color.White, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        PLAYER_NAMES[p].take(1), color = Color(0xFF101418),
                        fontSize = (tok.value * 0.55f).sp, lineHeight = (tok.value * 0.6f).sp, fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

@Composable
@NonSkippableComposable
private fun SpaceCell(state: BoomtownState, i: Int, cw: Dp, ch: Dp, selected: Boolean, step: Int?, modifier: Modifier) {
    val kind = KIND[i]
    val o = state.owner[i]
    val shape = RoundedCornerShape(6.dp)
    val borderColor = when {
        step != null -> Color.White
        selected -> gold
        o >= 0 -> playerColors[o]
        else -> Color.Transparent
    }
    val small = kotlin.math.min(cw.value * 0.14f, ch.value * 0.16f).coerceIn(7f, 15f).sp
    Box(
        modifier
            .background(tile, shape)
            .background(if (o >= 0) playerColors[o].copy(alpha = 0.16f) else Color.Transparent, shape)
            .border(if (borderColor == Color.Transparent) 0.dp else if (step != null || selected) 2.5.dp else 2.dp, borderColor, shape)
    ) {
        if (kind == LOT) {
            val d = DISTRICT[i]
            Column(Modifier.fillMaxSize()) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(ch * 0.17f)
                        .background(districtColors[d], RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (state.level[i] > 0) {
                        Text("★".repeat(state.level[i]), color = Color.White, fontSize = small, lineHeight = small)
                    }
                }
                Text(
                    NAMES[i], color = Color.White, fontSize = small, lineHeight = small * 1.1f,
                    textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp, vertical = 1.dp),
                )
                Spacer(Modifier.weight(1f))
                Text(
                    if (o < 0) money(price(i)) else money(state.rent(i)),
                    color = if (o < 0) muted else playerColors[o], fontSize = small, lineHeight = small,
                    textAlign = TextAlign.Center, fontWeight = FontWeight.Bold,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 2.dp),
                )
            }
        } else {
            Column(Modifier.fillMaxSize().padding(vertical = 2.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(icon(kind), fontSize = (ch.value * 0.22f).sp, lineHeight = (ch.value * 0.26f).sp)
                Spacer(Modifier.weight(1f))
                Text(
                    if (kind == JACKPOT) money(state.pot) else NAMES[i],
                    color = if (kind == JACKPOT) gold else muted, fontSize = small, lineHeight = small,
                    textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (step != null) {
            Text(
                "$step", color = Color(0xFF101418), fontSize = small, fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(2.dp)
                    .background(Color.White, CircleShape)
                    .padding(horizontal = 4.dp),
            )
        }
    }
}

@Composable
@NonSkippableComposable
private fun Centre(state: BoomtownState, cell: Dp) {
    Column(
        Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        if (state.phase == SETUP) {
            Text("🏙", fontSize = (cell.value * 0.7f).sp)
            Text("Boomtown", color = gold, fontSize = (cell.value * 0.3f).sp, fontWeight = FontWeight.Bold)
            return@Column
        }
        if (state.dieA > 0) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Die(state.dieA, cell * 0.6f)
                Die(state.dieB, cell * 0.6f)
            }
            Spacer(Modifier.height(8.dp))
        }
        val who = state.current
        Text(
            when (state.phase) {
                OVER -> if (state.humanWon) "You win! 🎉" else "${PLAYER_NAMES[state.standings().first()]} wins"
                else -> if (who == HUMAN) "Your turn" else "${PLAYER_NAMES[who]}'s turn"
            },
            color = if (state.phase == OVER) gold else playerColors[who],
            fontSize = (cell.value * 0.26f).coerceIn(14f, 26f).sp, fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(4.dp))
        // The latest news in white, with the two before it fading out underneath.
        state.log.take(3).forEachIndexed { k, line ->
            Text(
                line,
                color = if (k == 0) Color.White else Color.White.copy(alpha = 0.55f - 0.2f * k),
                fontSize = (cell.value * (if (k == 0) 0.17f else 0.15f)).coerceIn(10f, 18f).sp,
                textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 3.dp),
            )
        }
    }
}

@Composable
private fun Die(value: Int, size: Dp) = Canvas(Modifier.size(size)) { drawDie(value, Offset.Zero, this.size.width) }

/** A die [size] wide with its top left corner at [at]. */
internal fun DrawScope.drawDie(value: Int, at: Offset, size: Float) {
    drawRoundRect(Color.White, at, Size(size, size), CornerRadius(size * 0.18f))
    val r = size * 0.09f
    val a = size * 0.27f
    val c = at + Offset(size / 2, size / 2)
    val pips = when (value) {
        1 -> listOf(0 to 0)
        2 -> listOf(-1 to -1, 1 to 1)
        3 -> listOf(-1 to -1, 0 to 0, 1 to 1)
        4 -> listOf(-1 to -1, 1 to -1, -1 to 1, 1 to 1)
        5 -> listOf(-1 to -1, 1 to -1, 0 to 0, -1 to 1, 1 to 1)
        else -> listOf(-1 to -1, 1 to -1, -1 to 0, 1 to 0, -1 to 1, 1 to 1)
    }
    pips.forEach { (dx, dy) -> drawCircle(Color(0xFF101418), r, c + Offset(dx * a, dy * a)) }
}


// ---- The panel under (or beside) the board ----

@Composable
private fun Panel(
    state: BoomtownState,
    frame: Long,
    selected: Int,
    best: Int,
    wins: Int,
    newBest: Boolean,
    restart: (Boolean) -> Unit,
    keepPlaying: () -> Unit,
    modifier: Modifier,
) {
    check(frame >= 0)
    Column(
        modifier
            .fillMaxWidth()
            .background(panel, RoundedCornerShape(12.dp))
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val human = state.current == HUMAN
        when {
            state.phase == SETUP -> Setup(state, best, wins)
            state.phase == OVER -> GameOver(state, best, wins, newBest, restart, keepPlaying)
            state.phase == BoomtownState.DEBT -> DebtBox(state)
            state.phase == OFFER -> OfferBox(state)
            state.phase == CARD -> CardBox(state)
            human && state.phase == ROLL -> {
                Title("Your turn")
                BigButton("Roll the dice 🎲") { state.roll() }
                BuildBox(state)
                if (selected >= 0 && KIND[selected] == LOT && state.owner[selected] > HUMAN) BuyOutBox(state, selected)
                else Hint("Tip: tap a rival's lot to make them an offer before you roll.")
            }
            human && state.phase == CHOOSE -> ChooseBox(state)
            human && state.phase == BUY -> {
                val s = state.pos[HUMAN]
                Title("Buy ${NAMES[s]} for ${money(price(s))}?")
                Hint(
                    "Rent ${money(baseRent(s))}" +
                        if (state.wouldComplete(HUMAN, s)) ". You own ${NAMES[partner(s)]}, so this completes ${DISTRICT_NAMES[DISTRICT[s]]} and doubles rent on both!"
                        else ", doubled if you also get ${NAMES[partner(s)]}."
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BigButton("Buy", Modifier.weight(1f)) { state.buy() }
                    QuietButton("Skip", Modifier.weight(1f)) { state.pass() }
                }
            }
            human && state.phase == UPGRADE -> {
                val s = state.pos[HUMAN]
                val next = state.level[s] + 1
                Title("Upgrade ${NAMES[s]} to ★$next for ${money(BoomtownState.landingCost(s))}?")
                Hint("You landed on your own lot, so this upgrade is half price.")
                Hint("Rent goes from ${money(state.rent(s))} to ${money(state.rentAt(s, next, HUMAN))}. Storms cost ${money(STORM_PER_LEVEL)} per star.")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BigButton("Upgrade", Modifier.weight(1f)) { state.upgrade() }
                    QuietButton("Skip", Modifier.weight(1f)) { state.pass() }
                }
            }
            else -> {
                val who = state.current
                Title(if (who == HUMAN) "On your way…" else "${PLAYER_NAMES[who]} is playing…", playerColors[who])
            }
        }
        if (state.phase != SETUP) {
            if (selected >= 0 && !(state.phase == ROLL && human && KIND[selected] == LOT && state.owner[selected] > HUMAN)) {
                SpaceInfo(state, selected)
            }
            Log(state)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Rival speed", color = muted, fontSize = 13.sp)
                Spacer(Modifier.width(8.dp))
                Chip("Normal", !state.fast) { state.fast = false }
                Spacer(Modifier.width(6.dp))
                Chip("Fast", state.fast) { state.fast = true }
            }
        }
    }
}

@Composable
@NonSkippableComposable
private fun Setup(state: BoomtownState, best: Int, wins: Int) {
    Title("New game")
    Text("Rivals", color = muted, fontSize = 13.sp)
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (n in 1..3) Chip(if (n == 1) "1 rival" else "$n rivals", state.players == n + 1) { state.setRivals(n) }
    }
    Hint("You'll play " + PLAYER_NAMES.slice(1 until state.players).joinToString(" and ") + ".")
    Text("Rounds", color = muted, fontSize = 13.sp)
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        ROUND_CHOICES.forEach { r -> Chip(if (r == 0) "Endless ∞" else "$r", state.maxRounds == r) { state.setRounds(r) } }
    }
    if (state.endless) Hint("Play until one player is left. From round ${BoomtownState.BOOM_START + 1}, rents rise 10% every round.")
    Text("Upgrades", color = muted, fontSize = 13.sp)
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Chip("Any lot", !state.setsOnly) { state.setsOnly = false }
        Chip("Full colour sets only", state.setsOnly) { state.setsOnly = true }
    }
    Hint(
        if (state.setsOnly) "You need both lots of a colour before you can upgrade them. Slower, with more trading."
        else "Upgrade any lot you own. Quick and punchy."
    )
    BigButton("Start") { state.start() }
    if (best > 0 || wins > 0) Hint("Best for ${BoomtownState.roundsLabel(state.maxRounds).lowercase()}: ${money(best)} · Wins $wins")
    val botKey = BoomtownState.bestKey(state.maxRounds)
    if (BotScores.has(botKey)) {
        Hint("Bot's best net worth for ${BoomtownState.roundsLabel(state.maxRounds).lowercase()} against 3 rivals: ${money(BotScores.of(botKey))}" +
            if (BotScores.beaten(botKey, best)) " · beaten ✓" else "")
    }
    Text("How it works", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
    Hint(
        "• Roll two dice and move the total. Spend a 🧭 steer token to move by just one die instead. " +
            "Land exactly on Start or the Café for another.\n" +
            "• Land on a lot for sale to buy it.\n" +
            "• Before you roll, build one ★ upgrade on a lot you own (up to ★★★). Landing on your own lot offers one at half price.\n" +
            "• Own both lots of a colour and their rent doubles.\n" +
            "• Before you roll, tap a rival's lot to buy it from them (one per turn). Prices rise as you pull ahead, and nobody sells their last lot or breaks up a pair unless they're nearly broke. They'll make you offers too.\n" +
            "• Can't pay? You choose what to sell: upgrades or lots to the bank at half price, or a lot to a rival who wants it. Can't raise enough and you're out.\n" +
            "• Highest net worth (cash + lots + upgrades) after the last round wins. In Endless, the last player standing wins."
    )
    Hint("Rivals: Penny is a careful saver, Rex buys everything, Juno loves building.")
}

/** Your lots you can build on before rolling. */
@Composable
@NonSkippableComposable
private fun BuildBox(state: BoomtownState) {
    val mine = state.lotsOf(HUMAN)
    when {
        mine.isEmpty() -> return
        state.builtThisTurn -> Row(
            Modifier
                .fillMaxWidth()
                .background(Color(0xFF1E3A2A), RoundedCornerShape(10.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("✓", color = Color(0xFF69F0AE), fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(10.dp))
            Column {
                val lot = state.builtLot
                Text(
                    if (lot >= 0) "Built ${NAMES[lot]} up to ${"★".repeat(state.level[lot])}" else "Upgrade built this turn",
                    color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                )
                Text("That's your one upgrade for this turn. Roll to carry on.", color = muted, fontSize = 13.sp)
            }
        }
        else -> {
            val lots = state.buildable()
            if (lots.isEmpty()) {
                Hint(
                    when {
                        state.setsOnly && mine.none { state.ownsDistrict(HUMAN, it) } ->
                            "Upgrades need both lots of a colour. Buy or trade for a pair to start building."
                        mine.none { state.upgradable(HUMAN, it) } -> "Your lots that can be upgraded are fully built."
                        else -> "Not enough cash to build an upgrade right now."
                    }
                )
                return
            }
            Text("Build one upgrade before you roll:", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            for (s in lots) {
                val next = state.level[s] + 1
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF2A3142), RoundedCornerShape(10.dp))
                        .clickable { state.build(s) }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(12.dp).background(districtColors[DISTRICT[s]], RoundedCornerShape(3.dp)))
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text("${NAMES[s]} → ${"★".repeat(next)}", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Text("Rent ${money(state.rent(s))} → ${money(state.rentAt(s, next, HUMAN))}", color = muted, fontSize = 12.sp)
                    }
                    Text(money(upgradeCost(s)), color = gold, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
@NonSkippableComposable
private fun ChooseBox(state: BoomtownState) {
    Title("You rolled ${state.dieA} and ${state.dieB}")
    val total = state.dieA + state.dieB
    for (steps in state.moveOptions().sortedByDescending { it == total }) {
        val steer = state.usesSteer(steps)
        val s = state.destination(HUMAN, steps)
        Column(
            Modifier
                .fillMaxWidth()
                .background(if (steer) Color(0xFF2A3142) else Color(0xFF2E4A3A), RoundedCornerShape(10.dp))
                .clickable { state.choose(steps) }
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Text(
                "Move $steps → ${NAMES[s]}" + if (steer) "  🧭" else "",
                color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold,
            )
            Text(outcome(state, steps), color = muted, fontSize = 13.sp)
        }
    }
    Hint(
        if (state.steer[HUMAN] > 0) "🧭 options use one of your ${state.steer[HUMAN]} steer tokens. You can also tap a highlighted space."
        else "No steer tokens left, so you move the total. Land on Start or the Café to get one."
    )
}

/** What landing [steps] ahead would do, in a few words. */
private fun outcome(state: BoomtownState, steps: Int): String {
    val p = state.current
    val s = state.destination(p, steps)
    val payday = if (state.pos[p] + steps >= SIZE) "+${money(PAYDAY)} payday · " else ""
    val o = state.owner[s]
    return payday + when (KIND[s]) {
        LOT -> when {
            o < 0 && state.cash[p] >= price(s) ->
                "For sale, ${money(price(s))}" + if (state.wouldComplete(p, s)) " · completes your set!" else ""
            o < 0 -> "For sale, ${money(price(s))} (can't afford)"
            o == p -> if (state.level[s] < MAX_LEVEL) "Your lot · half-price upgrade, ${money(BoomtownState.landingCost(s))}" else "Your lot, fully built"
            state.shield[p] -> "${PLAYER_NAMES[o]}'s lot · your shield blocks the rent"
            else -> "Pay ${money(state.rent(s))} rent to ${PLAYER_NAMES[o]}"
        }
        EVENT -> "Draw a Surprise card"
        TAX_SPACE -> "Pay a ${money(TAX)} fine"
        JACKPOT -> "Win the ${money(state.pot)} jackpot"
        STORM -> state.upgradesOf(p).let { if (it > 0) "Pay ${money(STORM_PER_LEVEL * it)} storm repairs" else "Nothing to repair" }
        PARTY_SPACE -> "Collect ${money(PARTY)} from everyone"
        CAFE -> if (state.steer[p] < BoomtownState.MAX_STEER) "Coffee and a steer token" else "Coffee break"
        else -> if (state.steer[p] < BoomtownState.MAX_STEER) "Payday and a steer token" else "Payday"
    }
}

@Composable
@NonSkippableComposable
private fun BuyOutBox(state: BoomtownState, s: Int) {
    val o = state.owner[s]
    Title("${NAMES[s]} · ${PLAYER_NAMES[o]}'s lot", playerColors[o])
    val q = state.quote(s)
    if (q == null) {
        Hint((state.refusal(s) ?: "${PLAYER_NAMES[o]} won't sell it.") + " Rent here is ${money(state.rent(s))}.")
        return
    }
    val reasons = buildList {
        if (state.wouldComplete(HUMAN, s)) add("it would finish your ${DISTRICT_NAMES[DISTRICT[s]]}")
        if (state.lotsOf(o).size == 2) add("it's one of their last two lots")
        if (state.boughtFrom[o] > 0) add("you've bought from them before")
    }
    Hint(
        "${PLAYER_NAMES[o]} wants ${money(q)}" +
            (if (reasons.isEmpty()) "." else ", more because " + reasons.joinToString(" and ") + ".") +
            " The further ahead you are, the more rivals ask. Rent here is ${money(state.rent(s))}."
    )
    BigButton(
        when {
            state.boughtThisTurn -> "One buy-out per turn"
            state.canBuyOut(s) -> "Buy it for ${money(q)}"
            else -> "Not enough cash (${money(q)})"
        },
        enabled = state.canBuyOut(s),
    ) {
        state.buyOut(s)
    }
}

/** You owe more than you have: sell things, one tap at a time, until you can pay. */
@Composable
@NonSkippableComposable
private fun DebtBox(state: BoomtownState) {
    val owed = state.debtOwed
    val short = owed - state.cash[HUMAN]
    Title("You owe ${money(owed)} to ${state.payeeName(state.debtTo)}", Color(0xFFFF8A65))
    Hint(
        "You have ${money(state.cash[HUMAN])}, so raise ${money(short)} more. Sell a ★ or a lot to the bank " +
            "at half price, or sell a lot to a rival. It's paid as soon as you have enough."
    )
    if (state.cash[HUMAN] + state.bankValue(HUMAN) < owed && state.lotsOf(HUMAN).none { state.rivalBid(it) != null }) {
        Hint("Even selling everything to the bank won't cover it.")
    }
    for (s in state.lotsOf(HUMAN).sortedBy { price(it) }) {
        Column(
            Modifier
                .fillMaxWidth()
                .background(Color(0xFF2A3142), RoundedCornerShape(10.dp))
                .padding(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(12.dp).background(districtColors[DISTRICT[s]], RoundedCornerShape(3.dp)))
                Spacer(Modifier.width(8.dp))
                Text(
                    NAMES[s] + if (state.level[s] > 0) "  " + "★".repeat(state.level[s]) else "",
                    color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f),
                )
                Text("rent ${money(state.rent(s))}", color = muted, fontSize = 12.sp)
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (state.level[s] > 0) SellChip("Sell ★ +${money(state.upgradeRefund(s))}") { state.sellUpgrade(s) }
                SellChip("Bank +${money(state.lotRefund(s))}") { state.sellToBank(s) }
                state.rivalBid(s)?.let { (r, bid) ->
                    SellChip("${PLAYER_NAMES[r]} +${money(bid)}", playerColors[r]) { state.sellToRival(s) }
                }
            }
        }
    }
    QuietButton("Give up and go broke") { state.giveUp() }
}

@Composable
private fun SellChip(label: String, color: Color = gold, onClick: () -> Unit) {
    Text(
        label,
        color = Color(0xFF101418), fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1,
        modifier = Modifier
            .background(color, RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
    )
}

@Composable
@NonSkippableComposable
private fun OfferBox(state: BoomtownState) {
    val buyer = state.current
    val s = state.offerLot
    Title("${PLAYER_NAMES[buyer]} makes an offer", playerColors[buyer])
    Text(
        "${money(state.offerPrice)} for your ${NAMES[s]}",
        color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold,
    )
    Hint(
        "It cost ${money(state.lotValue(s))} with upgrades and earns ${money(state.rent(s))} rent. " +
            "Selling it hands ${PLAYER_NAMES[buyer]} the whole of ${DISTRICT_NAMES[DISTRICT[s]]}, so its rent doubles."
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        BigButton("Sell", Modifier.weight(1f)) { state.acceptOffer() }
        QuietButton("No thanks", Modifier.weight(1f)) { state.declineOffer() }
    }
}

@Composable
@NonSkippableComposable
private fun CardBox(state: BoomtownState) {
    val who = state.current
    Column(
        Modifier
            .fillMaxWidth()
            .background(Color(0xFFFFF3C4), RoundedCornerShape(12.dp))
            .padding(14.dp)
    ) {
        Text("❓ Surprise · ${if (who == HUMAN) "you" else PLAYER_NAMES[who]}", color = Color(0xFF6D4C00), fontSize = 13.sp)
        Text(state.cardTitle(), color = Color(0xFF3E2C00), fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text(state.cardText(), color = Color(0xFF3E2C00), fontSize = 15.sp)
    }
    if (who == HUMAN) BigButton("OK") { state.dismissCard() }
}

@Composable
@NonSkippableComposable
private fun GameOver(state: BoomtownState, best: Int, wins: Int, newBest: Boolean, restart: (Boolean) -> Unit, keepPlaying: () -> Unit) {
    Title(if (state.humanWon) "You win! 🎉" else if (state.out[HUMAN]) "You went broke" else "Game over")
    state.standings().forEachIndexed { k, p ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${k + 1}.", color = muted, fontSize = 15.sp, modifier = Modifier.width(26.dp))
            Box(Modifier.size(10.dp).background(playerColors[p], CircleShape))
            Spacer(Modifier.width(6.dp))
            Text(PLAYER_NAMES[p], color = Color.White, fontSize = 15.sp, modifier = Modifier.weight(1f))
            Text(if (state.out[p]) "Broke" else money(state.netWorth(p)), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
    }
    if (!state.out[HUMAN]) {
        val length = BoomtownState.roundsLabel(state.maxRounds).lowercase()
        Hint(
            if (newBest) "New best for $length: ${money(best)}!"
            else "Your net worth ${money(state.netWorth(HUMAN))} · best for $length ${money(best)}"
        )
        val verdict = BotScores.verdict(BoomtownState.bestKey(state.maxRounds), state.netWorth(HUMAN), ::money)
        if (verdict.isNotEmpty()) Hint(verdict)
    }
    Hint("Wins so far: $wins")
    if (state.canKeepPlaying) {
        BigButton("Keep playing: Endless ∞") { keepPlaying() }
        Hint("Carry on from here until one player is left. Rents start rising 10% a round. This game's score above is already saved.")
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        BigButton("Rematch", Modifier.weight(1f)) { restart(true) }
        QuietButton("Change setup", Modifier.weight(1f)) { restart(false) }
    }
}

@Composable
@NonSkippableComposable
private fun SpaceInfo(state: BoomtownState, s: Int) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(tile, RoundedCornerShape(10.dp))
            .padding(10.dp)
    ) {
        if (KIND[s] == LOT) {
            val d = DISTRICT[s]
            val o = state.owner[s]
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(12.dp).background(districtColors[d], RoundedCornerShape(3.dp)))
                Spacer(Modifier.width(6.dp))
                Text("${NAMES[s]} · ${DISTRICT_NAMES[d]}", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
            Text(
                (if (o < 0) "For sale, ${money(price(s))}" else "Owned by ${PLAYER_NAMES[o]}" + if (state.level[s] > 0) " · ${"★".repeat(state.level[s])}" else "") +
                    " · pairs with ${NAMES[partner(s)]}",
                color = muted, fontSize = 13.sp,
            )
            Text(
                "Rent: " + (0..MAX_LEVEL).joinToString("  ") { lv -> (if (lv == 0) "" else "★$lv ") + money(baseRent(s) * LEVEL_MULT[lv]) } +
                    "\nDoubled with the full set. Upgrades cost ${money(upgradeCost(s))} each, half if you land here.",
                color = muted, fontSize = 12.sp,
            )
        } else {
            Text("${icon(KIND[s])} ${NAMES[s]}", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Text(
                when (KIND[s]) {
                    START -> "Pass it for a ${money(PAYDAY)} payday. Land right on it for a steer token too."
                    EVENT -> "Draw a Surprise card: money, a free upgrade, a ride, or a bill."
                    TAX_SPACE -> "Pay ${money(TAX)}. It goes into the jackpot."
                    CAFE -> "Take a break and pick up a steer token."
                    JACKPOT -> "Collect every fine and bill paid so far: ${money(state.pot)} right now."
                    STORM -> "Pay ${money(STORM_PER_LEVEL)} for every ★ you own."
                    else -> "Everyone else pays you ${money(PARTY)}."
                },
                color = muted, fontSize = 13.sp,
            )
        }
    }
}

@Composable
@NonSkippableComposable
private fun Log(state: BoomtownState) {
    // The newest three are in the middle of the board.
    val lines = state.log.drop(3).take(4)
    if (lines.isEmpty()) return
    Column {
        lines.forEach { Text("· $it", color = Color(0xFF8A96A3), fontSize = 12.sp, maxLines = 2) }
    }
}

@Composable
private fun Title(text: String, color: Color = Color.White) {
    Text(text, color = color, fontSize = 18.sp, fontWeight = FontWeight.Bold)
}

@Composable
private fun Hint(text: String) {
    Text(text, color = muted, fontSize = 13.sp)
}

@Composable
private fun BigButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.fillMaxWidth().height(48.dp),
        colors = ButtonDefaults.buttonColors(containerColor = gold, contentColor = Color(0xFF101418)),
    ) {
        Text(text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun QuietButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, modifier = modifier.fillMaxWidth().height(48.dp)) {
        Text(text, color = Color.White, fontSize = 16.sp)
    }
}

@Composable
private fun Chip(label: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        label,
        color = if (selected) Color(0xFF101418) else Color(0xFFCFD8DC),
        fontSize = 13.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        modifier = Modifier
            .background(if (selected) gold else Color(0xFF2A3142), RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
    )
}
