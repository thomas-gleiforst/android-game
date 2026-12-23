package com.thomasgleiforst.androidgame.lucky21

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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.thomasgleiforst.androidgame.common.PausedOverlay
import com.thomasgleiforst.androidgame.common.rememberGameLoop
import com.thomasgleiforst.androidgame.common.rememberHighScores
import com.thomasgleiforst.androidgame.lucky21.Lucky21State.Outcome
import com.thomasgleiforst.androidgame.lucky21.Lucky21State.Phase

private val Felt = Color(0xFF0F3B2E)
private val LaneColor = Color(0xFF14503E)
private val Accent = Color(0xFFFF8A65)
private val Good = Color(0xFF7CE38B)
private val Bad = Color(0xFFFF6B6B)
private val Dim = Color(0xFFB5CFC4)
private val CardFace = Color(0xFFFAF7F0)
private val RedSuit = Color(0xFFD32F2F)
private val BlackSuit = Color(0xFF212121)
private val JokerColor = Color(0xFF7E57C2)

@Composable
fun Lucky21Screen(state: Lucky21State, onExit: () -> Unit) {
    val scores = rememberHighScores()
    var best by remember { mutableIntStateOf(scores.best(Game.LUCKY_21.name)) }
    var newBest by remember { mutableStateOf(false) }
    // The run usually ends on a tap (a bust), not in update(), so check every frame
    // whether a finished run still needs its score recorded.
    var recorded by remember { mutableStateOf(false) }
    val frame by rememberGameLoop { dt ->
        state.update(dt)
        if (state.isGameOver && !recorded) {
            recorded = true
            val previous = best
            best = scores.submit(Game.LUCKY_21.name, state.score)
            newBest = best > previous
        }
    }
    // Restarting mid-run still counts the score so far.
    val restart = {
        if (!state.isGameOver) best = scores.submit(Game.LUCKY_21.name, state.score)
        state.reset()
        newBest = false
        recorded = false
    }

    GameFrame(onExit, background = Felt, game = state, onRestart = restart) {
        // Read every frame, so everything below redraws with the game.
        val f = frame
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(8.dp)
        ) {
            val wide = maxWidth > maxHeight
            if (wide) {
                Row(Modifier.fillMaxSize()) {
                    Column(Modifier.weight(1.4f).fillMaxHeight()) {
                        Header(state, f, best)
                        Spacer(Modifier.height(6.dp))
                        Lanes(state, f, Modifier.weight(1f))
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f).fillMaxHeight().padding(top = 48.dp), verticalArrangement = Arrangement.Center) {
                        Deal(state, f, newBest, best, restart, Modifier.fillMaxWidth())
                    }
                }
            } else {
                Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Header(state, f, best)
                    Spacer(Modifier.height(6.dp))
                    Lanes(state, f, Modifier.weight(1f).widthIn(max = 640.dp))
                    Spacer(Modifier.height(8.dp))
                    Deal(state, f, newBest, best, restart, Modifier.widthIn(max = 640.dp).fillMaxWidth())
                }
            }
        }
        if (state.paused) PausedOverlay { state.paused = false }
    }
}

@Composable
@NonSkippableComposable
private fun Header(state: Lucky21State, frame: Long, best: Int) {
    check(frame >= 0)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(end = 96.dp), // Room for the Menu button.
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("Deck ${state.deckNo}", color = Accent, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text(
                "Score ${"%,d".format(state.score)}   Best ${"%,d".format(maxOf(best, state.score))}",
                color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold,
            )
            Text(BotScores.bar(Game.LUCKY_21.name, state.score), color = Dim, fontSize = 13.sp)
        }
        Column(horizontalAlignment = Alignment.End) {
            Row {
                repeat(Lucky21State.MAX_HEARTS) { i ->
                    // Worked out here rather than in a graphicsLayer block: hearts isn't
                    // Compose state, so a layer block would never run again when one is lost.
                    Text(
                        "\u2665",
                        color = if (i < state.hearts) Bad else Color(0x33FFFFFF),
                        fontSize = 22.sp,
                        modifier = Modifier.padding(start = 2.dp),
                    )
                }
            }
            val streak = if (state.streak > 0) "Streak ${state.streak}  ·  " else ""
            Text("$streak×${"%.2f".format(state.multiplier).trimEnd('0').trimEnd('.')}", color = Dim, fontSize = 13.sp)
        }
    }
}

@Composable
@NonSkippableComposable
private fun Lanes(state: Lucky21State, frame: Long, modifier: Modifier) {
    check(frame >= 0)
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val gap = 8.dp
        val laneWidth = (maxWidth - gap * (Lucky21State.LANES - 1)) / Lucky21State.LANES
        val totalRow = 34.dp
        // Fit up to five cards: each one shows its top strip, the last one in full.
        val cardWidth = min(laneWidth - 10.dp, ((maxHeight - totalRow - 16.dp) / 2.4f) / 1.4f).coerceAtLeast(24.dp)
        val cardHeight = cardWidth * 1.4f
        val step = min(cardHeight * 0.34f, (maxHeight - totalRow - 16.dp - cardHeight) / 4).coerceAtLeast(10.dp)
        Row(horizontalArrangement = Arrangement.spacedBy(gap), modifier = Modifier.fillMaxSize()) {
            for (lane in 0 until Lucky21State.LANES) {
                Lane(state, lane, cardWidth, step, totalRow, Modifier.width(laneWidth).fillMaxHeight())
            }
        }
    }
}

@Composable
@NonSkippableComposable
private fun Lane(state: Lucky21State, lane: Int, cardWidth: Dp, step: Dp, totalRow: Dp, modifier: Modifier) {
    val cards = state.lanes[lane]
    val outcome = if (state.phase == Phase.PLAYING) state.preview(lane) else Outcome.NONE
    val edge = when (outcome) {
        Outcome.CLEAR, Outcome.FIVE -> Good
        Outcome.BUST -> Bad.copy(alpha = 0.7f)
        else -> Color.Transparent
    }
    Box(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .background(LaneColor)
            .border(2.dp, edge, RoundedCornerShape(12.dp))
            .clickable(enabled = state.phase == Phase.PLAYING && !state.paused) { state.place(lane) },
    ) {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.height(totalRow).fillMaxWidth(), contentAlignment = Alignment.Center) {
                val label = when {
                    cards.isEmpty() -> "0"
                    Lucky21State.isSoft(cards) -> "${Lucky21State.hardTotal(cards)}/${Lucky21State.total(cards)}"
                    else -> "${Lucky21State.total(cards)}"
                }
                Text(label, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.TopCenter) {
                cards.forEachIndexed { i, card ->
                    PlayingCard(card, cardWidth, Modifier.offset(y = step * i))
                }
                if (cards.isEmpty()) {
                    Box(
                        Modifier
                            .size(cardWidth, cardWidth * 1.4f)
                            .border(1.5.dp, Color(0x33FFFFFF), RoundedCornerShape(8.dp))
                    )
                }
                // Five-card dots: how close the lane is to a five-alive clear.
                Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp)) {
                    repeat(5) { i ->
                        Box(
                            Modifier
                                .padding(horizontal = 2.dp)
                                .size(6.dp)
                                .clip(RoundedCornerShape(50))
                                .background(if (i < cards.size) Good else Color(0x33FFFFFF))
                        )
                    }
                }
            }
        }
        FxLayer(state, lane)
    }
}

@Composable
@NonSkippableComposable
private fun FxLayer(state: Lucky21State, lane: Int) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        for (fx in state.fx) {
            if (fx.lane != lane) continue
            val t = fx.age / Lucky21State.FX_SECONDS
            Text(
                fx.text,
                color = if (fx.good) Good else Bad,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .graphicsLayer {
                        translationY = -60f * density * t
                        alpha = (1f - t).coerceIn(0f, 1f)
                    }
                    .background(Color(0xAA000000), RoundedCornerShape(8.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
    }
}

@Composable
@NonSkippableComposable
private fun Deal(
    state: Lucky21State,
    frame: Long,
    newBest: Boolean,
    best: Int,
    restart: () -> Unit,
    modifier: Modifier,
) {
    check(frame >= 0)
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        when (state.phase) {
            Phase.PLAYING -> {
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Slot("Hold", enabled = state.canHold, onTap = { state.hold() }) {
                        if (state.held >= 0) PlayingCard(state.held, 58.dp)
                        else EmptyCard(58.dp, if (state.canHold) "Tap to\nhold" else "")
                    }
                    Slot("Place", enabled = false, onTap = {}) {
                        if (state.current >= 0) PlayingCard(state.current, 84.dp)
                    }
                    Slot("Next", enabled = false, onTap = {}) {
                        if (state.next >= 0) PlayingCard(state.next, 58.dp, Modifier.graphicsLayer { alpha = 0.85f })
                        else EmptyCard(58.dp, "")
                    }
                }
                Spacer(Modifier.height(8.dp))
                if (state.cardTime > 0f) {
                    val left = (state.timeLeft / state.cardTime).coerceIn(0f, 1f)
                    Box(
                        Modifier
                            .widthIn(max = 320.dp)
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(50))
                            .background(Color(0x33FFFFFF))
                    ) {
                        Box(
                            Modifier
                                .fillMaxWidth(left)
                                .fillMaxHeight()
                                .background(if (left < 0.3f) Bad else Accent)
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                }
                val shout = state.fx.lastOrNull { it.lane == -1 }
                Text(
                    shout?.text ?: "${state.cardsLeft} cards left" +
                        if (state.cardTime > 0f) "  ·  ${state.cardTime.toInt()} s a card" else "  ·  no clock this deck",
                    color = if (shout != null && !shout.good) Bad else Dim,
                    fontSize = 14.sp,
                )
            }
            Phase.DECK_DONE -> {
                Text("Deck ${state.deckNo} cleared!", color = Good, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Text(
                    "+${"%,d".format(state.lastDeckBonus)} bonus and a heart back.\n" +
                        "Next deck: ${Lucky21State.timeFor(state.deckNo + 1).toInt()} s a card, " +
                        "${Lucky21State.jokersFor(state.deckNo + 1)} joker" + if (Lucky21State.jokersFor(state.deckNo + 1) == 1) "." else "s.",
                    color = Dim, fontSize = 15.sp, textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(10.dp))
                Pill("Deal next deck", Accent) { state.nextDeck() }
            }
            Phase.OVER -> {
                Text("Out of hearts", color = Bad, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Text(
                    "Score ${"%,d".format(state.score)}  ·  ${state.clears} clears  ·  deck ${state.deckNo}",
                    color = Color.White, fontSize = 15.sp,
                )
                Text(
                    if (newBest) "New best!" else "Best ${"%,d".format(best)}",
                    color = if (newBest) Good else Dim, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                )
                Text(
                    BotScores.verdict(Game.LUCKY_21.name, state.score),
                    color = if (BotScores.beaten(Game.LUCKY_21.name, state.score)) Good else Dim, fontSize = 15.sp,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(10.dp))
                Pill("Play again", Accent, restart)
            }
        }
        Spacer(Modifier.height(6.dp))
        if (state.placed == 0 && state.deckNo == 1 && state.phase == Phase.PLAYING) {
            Text(
                "Tap a lane to place the card. Hit exactly 21 to clear it, or fit 5 cards without going over. " +
                    "Over 21 busts and costs a heart. Aces are 1 or 11, a joker makes 21, one suit doubles points.",
                color = Dim, fontSize = 13.sp, textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
@NonSkippableComposable
private fun Slot(label: String, enabled: Boolean, onTap: () -> Unit, content: @Composable () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.clickable(enabled = enabled, onClick = onTap)) { content() }
        Spacer(Modifier.height(4.dp))
        Text(label, color = Dim, fontSize = 12.sp)
    }
}

@Composable
private fun Pill(text: String, color: Color, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(color)
            .clickable(onClick = onClick)
            .padding(horizontal = 22.dp, vertical = 10.dp)
    ) {
        Text(text, color = Color(0xFF1A1A1A), fontSize = 16.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun EmptyCard(width: Dp, text: String) {
    Box(
        Modifier
            .size(width, width * 1.4f)
            .border(1.5.dp, Color(0x55FFFFFF), RoundedCornerShape(8.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = Dim, fontSize = 11.sp, textAlign = TextAlign.Center)
    }
}

/** A card face: rank and suit in the top-left corner (the part that shows in a stack) and a big suit in the middle. */
@Composable
private fun PlayingCard(card: Int, width: Dp, modifier: Modifier = Modifier) {
    val joker = Cards.isJoker(card)
    val ink = when {
        joker -> Color.White
        Cards.isRed(card) -> RedSuit
        else -> BlackSuit
    }
    val corner = (width.value * 0.24f).coerceIn(10f, 22f).sp
    Box(
        modifier
            .size(width, width * 1.4f)
            .clip(RoundedCornerShape(8.dp))
            .background(if (joker) JokerColor else CardFace)
            .border(1.dp, Color(0x55000000), RoundedCornerShape(8.dp)),
    ) {
        Row(Modifier.padding(start = 4.dp, top = 1.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(Cards.rankLabel(card), color = ink, fontSize = corner, fontWeight = FontWeight.Bold)
            Text(Cards.suitLabel(card), color = ink, fontSize = corner)
        }
        Text(
            if (joker) "\u2605\nJOKER" else Cards.suitLabel(card),
            color = ink,
            fontSize = if (joker) (width.value * 0.16f).sp else (width.value * 0.5f).sp,
            fontWeight = if (joker) FontWeight.Bold else FontWeight.Normal,
            textAlign = TextAlign.Center,
            lineHeight = if (joker) (width.value * 0.22f).sp else (width.value * 0.55f).sp,
            modifier = Modifier.align(Alignment.Center).padding(top = width * 0.12f),
        )
    }
}
