package com.thomasgleiforst.androidgame.boomtown

import androidx.compose.animation.core.animateDpAsState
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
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
import com.thomasgleiforst.androidgame.common.GameFrame
import com.thomasgleiforst.androidgame.common.PausedOverlay
import com.thomasgleiforst.androidgame.common.rememberGameLoop
import com.thomasgleiforst.androidgame.common.rememberHighScores

private val bg = Color(0xFF14161F)
private val tile = Color(0xFF232836)
private val panel = Color(0xFF1C212C)
private val muted = Color(0xFFB0BEC5)
private val gold = Color(0xFFFFD54F)

private val playerColors = listOf(Color(0xFF4FC3F7), Color(0xFFFF8A65), Color(0xFFBA68C8), Color(0xFF9CCC65))
private val districtColors = listOf(
    Color(0xFF8D6E63), Color(0xFF7CB342), Color(0xFFFFA726),
    Color(0xFFEC407A), Color(0xFF26A69A), Color(0xFF5C6BC0),
)

private fun money(v: Int) = "\$" + "%,d".format(v)

/** Where space [i] sits on the 6 x 6 ring. Start is bottom right; play runs clockwise from there. */
private fun gridPos(i: Int): Pair<Int, Int> = when (i) {
    in 0..5 -> (5 - i) to 5
    in 6..10 -> 0 to (10 - i)
    in 11..15 -> (i - 10) to 0
    else -> 5 to (i - 15)
}

private fun icon(kind: Int) = when (kind) {
    START -> "🏁"
    EVENT -> "❓"
    TAX_SPACE -> "🧾"
    CAFE -> "☕"
    JACKPOT -> "💰"
    STORM -> "⛈"
    PARTY_SPACE -> "🎉"
    else -> ""
}

@Composable
fun BoomtownScreen(state: BoomtownState, onExit: () -> Unit) {
    val scores = rememberHighScores()
    var best by remember { mutableIntStateOf(scores.best(Game.BOOMTOWN.name)) }
    var wins by remember { mutableIntStateOf(scores.best(WINS_KEY)) }
    var newBest by remember { mutableStateOf(false) }
    var selected by remember { mutableIntStateOf(-1) }
    val frame by rememberGameLoop { dt ->
        val wasOver = state.isGameOver
        state.update(dt)
        if (!wasOver && state.isGameOver) {
            if (!state.out[HUMAN]) {
                val previous = best
                best = scores.submit(Game.BOOMTOWN.name, state.netWorth(HUMAN))
                newBest = best > previous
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

    GameFrame(onExit, background = bg, game = state) {
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(8.dp)
        ) {
            val f = frame
            val wide = maxWidth > maxHeight
            val boardSize = if (wide) min(maxHeight, maxWidth * 0.58f) else min(maxWidth, maxHeight * 0.56f)
            if (wide) {
                Row {
                    Board(state, f, boardSize, selected, onTap)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f).fillMaxHeight()) {
                        Header(state, f)
                        Players(state, f)
                        Spacer(Modifier.height(8.dp))
                        Panel(state, f, selected, best, wins, newBest, restart, Modifier.weight(1f))
                    }
                }
            } else {
                Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Header(state, f)
                    Players(state, f)
                    Spacer(Modifier.height(6.dp))
                    Board(state, f, boardSize, selected, onTap)
                    Spacer(Modifier.height(6.dp))
                    Panel(state, f, selected, best, wins, newBest, restart, Modifier.weight(1f))
                }
            }
        }
        if (state.paused) PausedOverlay { state.paused = false }
    }
}

@Composable
private fun Header(state: BoomtownState, frame: Long) {
    check(frame >= 0)
    Row(
        Modifier.fillMaxWidth().height(44.dp).padding(end = 90.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Boomtown", color = gold, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        if (state.phase != SETUP) {
            Spacer(Modifier.width(12.dp))
            Text("Round ${state.round}/${state.maxRounds}", color = muted, fontSize = 14.sp)
        }
    }
}

@Composable
private fun Players(state: BoomtownState, frame: Long) {
    check(frame >= 0)
    if (state.phase == SETUP) return
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (p in 0 until state.players) {
            val active = p == state.current && state.phase != OVER
            val c = playerColors[p]
            Column(
                Modifier
                    .weight(1f)
                    .background(if (active) c.copy(alpha = 0.18f) else panel, RoundedCornerShape(10.dp))
                    .border(if (active) 2.dp else 0.dp, if (active) c else Color.Transparent, RoundedCornerShape(10.dp))
                    .padding(horizontal = 8.dp, vertical = 5.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).background(c, CircleShape))
                    Spacer(Modifier.width(5.dp))
                    Text(PLAYER_NAMES[p], color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
                if (state.out[p]) {
                    Text("Broke", color = Color(0xFFEF5350), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                } else {
                    Text(money(state.cash[p]), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    Text(
                        "🧭${state.steer[p]}" + if (state.shield[p]) " 🛡" else "",
                        color = muted, fontSize = 11.sp, maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun Board(state: BoomtownState, frame: Long, size: Dp, selected: Int, onTap: (Int) -> Unit) {
    check(frame >= 0)
    val cell = size / 6
    val choosing = state.phase == CHOOSE && state.current == HUMAN
    val targets = if (choosing) state.moveOptions().associateBy { state.destination(HUMAN, it) } else emptyMap()
    Box(Modifier.size(size)) {
        for (i in 0 until SIZE) {
            val (gx, gy) = gridPos(i)
            SpaceCell(
                state, i, cell, selected = i == selected, step = targets[i],
                modifier = Modifier
                    .offset(cell * gx, cell * gy)
                    .size(cell)
                    .padding(1.5.dp)
                    .clickable {
                        val steps = targets[i]
                        if (steps != null) state.choose(steps) else onTap(i)
                    },
            )
        }
        Box(Modifier.offset(cell, cell).size(cell * 4).padding(6.dp)) {
            Centre(state, cell)
        }
        val hop = (HOP_TIME * 1000 * (if (state.fast) 0.4f else 0.85f)).toInt()
        for (p in 0 until MAX_PLAYERS) {
            val (gx, gy) = gridPos(state.pos[p])
            val tokenSize = cell * 0.32f
            val x by animateDpAsState(cell * gx + cell * (0.12f + 0.44f * (p % 2)), tween(hop), label = "x$p")
            val y by animateDpAsState(cell * gy + cell * (0.34f + 0.32f * (p / 2)), tween(hop), label = "y$p")
            if (p < state.players && !state.out[p] && state.phase != SETUP) {
                Box(
                    Modifier
                        .offset(x, y)
                        .size(tokenSize)
                        .background(playerColors[p], CircleShape)
                        .border(1.5.dp, Color.White, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        PLAYER_NAMES[p].take(1), color = Color(0xFF101418),
                        fontSize = (tokenSize.value * 0.55f).sp, fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

@Composable
private fun SpaceCell(state: BoomtownState, i: Int, cell: Dp, selected: Boolean, step: Int?, modifier: Modifier) {
    val kind = KIND[i]
    val o = state.owner[i]
    val shape = RoundedCornerShape(6.dp)
    val borderColor = when {
        step != null -> Color.White
        selected -> gold
        o >= 0 -> playerColors[o]
        else -> Color.Transparent
    }
    val small = (cell.value * 0.13f).coerceIn(7f, 15f).sp
    Box(
        modifier
            .background(tile, shape)
            .border(if (borderColor == Color.Transparent) 0.dp else if (step != null) 2.5.dp else 2.dp, borderColor, shape)
    ) {
        if (kind == LOT) {
            val d = DISTRICT[i]
            Column(Modifier.fillMaxSize()) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(cell * 0.2f)
                        .background(districtColors[d], RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (state.level[i] > 0) {
                        Text("★".repeat(state.level[i]), color = Color.White, fontSize = small, lineHeight = small)
                    }
                }
                Text(
                    NAMES[i], color = Color.White, fontSize = small, lineHeight = small * 1.1f,
                    textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Clip,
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
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Text(icon(kind), fontSize = (cell.value * 0.28f).sp, lineHeight = (cell.value * 0.32f).sp)
                Text(
                    if (kind == JACKPOT) money(state.pot) else NAMES[i],
                    color = if (kind == JACKPOT) gold else muted, fontSize = small, lineHeight = small,
                    textAlign = TextAlign.Center, maxLines = 2,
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
            fontSize = (cell.value * 0.24f).coerceIn(13f, 26f).sp, fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            state.log.firstOrNull() ?: "", color = Color.White,
            fontSize = (cell.value * 0.16f).coerceIn(10f, 18f).sp, textAlign = TextAlign.Center, maxLines = 3,
        )
    }
}

@Composable
private fun Die(value: Int, size: Dp) {
    Canvas(Modifier.size(size)) {
        drawRoundRect(Color.White, cornerRadius = CornerRadius(this.size.width * 0.18f))
        val r = this.size.width * 0.09f
        val a = this.size.width * 0.27f
        val c = this.size.width / 2
        val pips = when (value) {
            1 -> listOf(0 to 0)
            2 -> listOf(-1 to -1, 1 to 1)
            3 -> listOf(-1 to -1, 0 to 0, 1 to 1)
            4 -> listOf(-1 to -1, 1 to -1, -1 to 1, 1 to 1)
            5 -> listOf(-1 to -1, 1 to -1, 0 to 0, -1 to 1, 1 to 1)
            else -> listOf(-1 to -1, 1 to -1, -1 to 0, 1 to 0, -1 to 1, 1 to 1)
        }
        pips.forEach { (dx, dy) -> drawCircle(Color(0xFF101418), r, Offset(c + dx * a, c + dy * a)) }
    }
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
            state.phase == OVER -> GameOver(state, best, wins, newBest, restart)
            state.phase == OFFER -> OfferBox(state)
            state.phase == CARD -> CardBox(state)
            human && state.phase == ROLL -> {
                Title("Your turn")
                BigButton("Roll the dice 🎲") { state.roll() }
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
                Title("Upgrade ${NAMES[s]} to ★$next for ${money(upgradeCost(s))}?")
                Hint("Rent goes from ${money(state.rent(s))} to ${money(state.rentAt(s, next, HUMAN))}. Storms cost ${money(STORM_PER_LEVEL)} per star.")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BigButton("Upgrade", Modifier.weight(1f)) { state.upgrade() }
                    QuietButton("Skip", Modifier.weight(1f)) { state.pass() }
                }
            }
            else -> {
                val who = state.current
                Title(if (who == HUMAN) "Moving…" else "${PLAYER_NAMES[who]} is playing…", playerColors[who])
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
private fun Setup(state: BoomtownState, best: Int, wins: Int) {
    Title("New game")
    Text("Rivals", color = muted, fontSize = 13.sp)
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (n in 1..3) Chip(if (n == 1) "1 rival" else "$n rivals", state.players == n + 1) { state.setRivals(n) }
    }
    Hint("You'll play " + PLAYER_NAMES.slice(1 until state.players).joinToString(" and ") + ".")
    Text("Length", color = muted, fontSize = 13.sp)
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        ROUND_CHOICES.forEach { r -> Chip("$r rounds", state.maxRounds == r) { state.setRounds(r) } }
    }
    BigButton("Start") { state.start() }
    if (best > 0 || wins > 0) Hint("Best net worth ${money(best)} · Wins $wins")
    Text("How it works", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
    Hint(
        "• Roll two dice and move the total. Spend a 🧭 steer token to move by just one die instead. " +
            "Land exactly on Start or the Café for another.\n" +
            "• Land on a lot for sale to buy it. Land on your own lot to upgrade it (up to ★★★).\n" +
            "• Own both lots of a colour and their rent doubles.\n" +
            "• Before you roll, tap a rival's lot to buy it from them. They'll make you offers too.\n" +
            "• Out of cash? Upgrades, then lots, are sold to the bank at half price. Can't pay at all and you're out.\n" +
            "• Highest net worth (cash + lots + upgrades) after the last round wins."
    )
    Hint("Rivals: Penny is a careful saver, Rex buys everything, Juno loves building.")
}

@Composable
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
            o == p -> if (state.level[s] < MAX_LEVEL) "Your lot · upgrade for ${money(upgradeCost(s))}" else "Your lot, fully built"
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
private fun BuyOutBox(state: BoomtownState, s: Int) {
    val o = state.owner[s]
    val q = state.quote(s) ?: return
    Title("${NAMES[s]} · ${PLAYER_NAMES[o]}'s lot", playerColors[o])
    Hint(
        "${PLAYER_NAMES[o]} would sell it for ${money(q)}" + when {
            state.ownsDistrict(o, s) -> ", a steep price because it breaks up their ${DISTRICT_NAMES[DISTRICT[s]]}."
            state.wouldComplete(HUMAN, s) -> ". They know it would complete your ${DISTRICT_NAMES[DISTRICT[s]]}."
            else -> "."
        } + " Rent here is ${money(state.rent(s))}."
    )
    BigButton(if (state.canBuyOut(s)) "Buy it for ${money(q)}" else "Not enough cash (${money(q)})", enabled = state.canBuyOut(s)) {
        state.buyOut(s)
    }
}

@Composable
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
private fun GameOver(state: BoomtownState, best: Int, wins: Int, newBest: Boolean, restart: (Boolean) -> Unit) {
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
        Hint(if (newBest) "New best net worth: ${money(best)}!" else "Your net worth ${money(state.netWorth(HUMAN))} · best ${money(best)}")
    }
    Hint("Wins so far: $wins")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        BigButton("Rematch", Modifier.weight(1f)) { restart(true) }
        QuietButton("Change setup", Modifier.weight(1f)) { restart(false) }
    }
}

@Composable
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
                    "\nDoubled with the full set. Upgrades cost ${money(upgradeCost(s))} each.",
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
private fun Log(state: BoomtownState) {
    val lines = state.log.drop(1).take(4)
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
