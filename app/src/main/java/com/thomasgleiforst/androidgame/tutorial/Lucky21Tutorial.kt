package com.thomasgleiforst.androidgame.tutorial

import androidx.compose.ui.graphics.Color
import com.thomasgleiforst.androidgame.lucky21.Cards
import com.thomasgleiforst.androidgame.lucky21.Lucky21State
import com.thomasgleiforst.androidgame.lucky21.Lucky21State.Outcome

private val Felt = Color(0xFF0F3B2E)
private val Lane = Color(0xFF14503E)
private val Accent = Color(0xFFFF8A65)
private val Good = Color(0xFF7CE38B)
private val Bad = Color(0xFFFF6B6B)
private val Dim = Color(0xFFB5CFC4)

private const val SPADES = 0
private const val HEARTS = 1
private const val DIAMONDS = 2
private const val CLUBS = 3

/** The card with [number] on it (1 is the ace, 13 the king). */
private fun card(suit: Int, number: Int) = suit * 13 + number - 1

/** A card like the game's, [w] wide with its top middle at [x], [y]: its corner shows in a stack, with a big suit below. */
private fun Stage.card(card: Int, x: Float, y: Float, w: Float) {
    val h = w * 1.4f
    val joker = Cards.isJoker(card)
    val left = x - w / 2f
    box(left, y, w, h, if (joker) Color(0xFF7E57C2) else Color(0xFFFAF7F0), round = w * 0.1f)
    box(left, y, w, h, Color(0x55000000), round = w * 0.1f, outline = 0.3f)
    val ink = if (joker) Color.White else if (Cards.isRed(card)) Color(0xFFD32F2F) else Color(0xFF212121)
    label(Cards.rankLabel(card) + Cards.suitLabel(card), left + w * 0.07f, y + w * 0.17f, w * 0.24f, ink, fromLeft = true)
    if (joker) {
        label("★", x, y + h * 0.5f, w * 0.2f, ink)
        label("JOKER", x, y + h * 0.66f, w * 0.17f, ink)
    } else label(Cards.suitLabel(card), x, y + h * 0.56f, w * 0.5f, ink, bold = false)
}

/** An empty place for a card. */
private fun Stage.gap(x: Float, y: Float, w: Float) = box(x - w / 2f, y, w, w * 1.4f, Color(0x33FFFFFF), round = w * 0.1f, outline = 0.4f)

private fun Stage.table() = backdrop(Felt)

private const val LANE_W = 16.5f
private const val CARD_W = 14.2f

/** A lane centred on [x] holding [cards], overlapping as in the game. [next] is the card about to be placed: it lights the lane up. */
private fun Stage.lane(cards: List<Int>, x: Float, next: Int? = null, y: Float = 2f, h: Float = 56f, cardW: Float = CARD_W) {
    val left = x - LANE_W / 2f
    box(left, y, LANE_W, h, Lane, round = 2.6f)
    when (if (next != null) Lucky21State.outcome(cards + next) else Outcome.NONE) {
        Outcome.CLEAR, Outcome.FIVE -> box(left, y, LANE_W, h, Good, round = 2.6f, outline = 0.6f)
        Outcome.BUST -> box(left, y, LANE_W, h, Bad.fade(0.7f), round = 2.6f, outline = 0.6f)
        else -> Unit
    }
    val total = when {
        cards.isEmpty() -> "0"
        cards.any(Cards::isJoker) -> "21"
        Lucky21State.isSoft(cards) -> "${Lucky21State.hardTotal(cards)}/${Lucky21State.total(cards)}"
        else -> "${Lucky21State.total(cards)}"
    }
    label(total, x, y + 4f, 5f)
    if (cards.isEmpty()) gap(x, y + 8f, cardW)
    cards.forEachIndexed { i, c -> card(c, x, y + 8f + i * cardW * 1.4f * 0.34f, cardW) }
    // A dot for each card, towards the five that clear.
    for (i in 0 until 5) disc(x + (i - 2) * 2.4f, y + h - 2.6f, 0.8f, if (i < cards.size) Good else Color(0x33FFFFFF))
}

/** Words that float up from a lane when it clears or busts [since] seconds ago. */
private fun Stage.shout(text: String, x: Float, color: Color, since: Float) {
    val k = part(since, 0f, 1.6f)
    val y = 32f - 10f * k
    val lines = text.split("\n")
    box(x - 11f, y - 3.6f * lines.size, 22f, 7.2f * lines.size, Color(0xAA000000).fade(1f - k * k), round = 2f)
    lines.forEachIndexed { i, line -> label(line, x, y + (i - (lines.size - 1) / 2f) * 6.4f, 5.4f, color.fade(1f - k * k)) }
}

private fun Stage.heartsLeft(full: Int) {
    for (i in 0 until Lucky21State.MAX_HEARTS) label("♥", 82f + i * 6.5f, 8f, 6.5f, if (i < full) Bad else Color(0x33FFFFFF))
}

private fun laneX(i: Int) = 10.5f + i * 18.2f

/** The hands shown in the pictures, checked against the real rules in a test. */
internal object Lucky21Hands {
    val start = listOf(card(SPADES, 7), card(HEARTS, 8))
    val six = card(CLUBS, 6)
    val tooHigh = listOf(card(SPADES, 13), card(DIAMONDS, 9))
    val five = card(HEARTS, 5)
    val ace = listOf(card(DIAMONDS, 1), card(CLUBS, 12))
    val joker = listOf(card(SPADES, 9), Cards.JOKER)
    val small = listOf(card(HEARTS, 2), card(CLUBS, 3), card(SPADES, 2), card(DIAMONDS, 4), card(CLUBS, 5))
    val flush = listOf(card(HEARTS, 10), card(HEARTS, 4), card(HEARTS, 7))
}

internal val lucky21Tutorial = listOf(
    TutorialStep(
        "Hit exactly 21",
        "Each turn you get a card. Tap one of the four lanes to put it there. When a lane adds up to exactly 21, it clears " +
            "and scores. Number cards count as their number. J, Q and K count as 10.",
        seconds = 4.5f,
    ) { t ->
        table()
        val six = Lucky21Hands.six
        val next = if (t < 1.3f) six else null
        lane(listOf(card(DIAMONDS, 13)), laneX(0), next)
        val landed = t > 1.6f
        val cleared = t > 2.2f
        lane(if (cleared) emptyList() else if (landed) Lucky21Hands.start + six else Lucky21Hands.start, laneX(1), next)
        lane(listOf(card(CLUBS, 9)), laneX(2), next)
        lane(emptyList(), laneX(3), next)
        val k = ease(t, 1.3f, 1.6f)
        if (!landed) card(six, mix(86f, laneX(1), k), mix(18f, 23f, k), mix(17f, CARD_W, k))
        else card(card(HEARTS, 3), 86f, 18f, 17f)
        label("Place", 86f, 47f, 4f, Dim, bold = false)
        if (cleared) shout("21!\n+125", laneX(1), Good, t - 2.2f)
        if (t < 2f) finger(laneX(1) + 3f, 44f, down = t in 0.9f..1.3f)
    },
    TutorialStep(
        "Don't go over",
        "A lane that passes 21 goes bust: it's wiped and you lose one of ${Lucky21State.MAX_HEARTS} hearts. Before you tap, " +
            "lanes glow green for a clear and red for a bust.",
        seconds = 4f,
    ) { t ->
        table()
        val five = Lucky21Hands.five
        val next = if (t < 1.3f) five else null
        val landed = t > 1.6f
        val bust = t > 2.2f
        lane(listOf(card(HEARTS, 10), card(CLUBS, 6)), laneX(0), next)
        lane(if (bust) emptyList() else if (landed) Lucky21Hands.tooHigh + five else Lucky21Hands.tooHigh, laneX(1), next)
        lane(listOf(card(CLUBS, 3)), laneX(2), next)
        lane(emptyList(), laneX(3), next)
        val k = ease(t, 1.3f, 1.6f)
        if (!landed) card(five, mix(87f, laneX(1), k), mix(20f, 23f, k), mix(17f, CARD_W, k))
        else card(card(SPADES, 8), 87f, 20f, 17f)
        label("Place", 87f, 49f, 4f, Dim, bold = false)
        if (bust) shout("Bust!", laneX(1), Bad, t - 2.2f)
        heartsLeft(if (bust) 2 else 3)
        if (t < 2f) finger(laneX(1) + 3f, 44f, down = t in 0.9f..1.3f)
    },
    TutorialStep(
        "Special clears",
        "An ace counts as 1 or 11, whichever helps. A joker finishes any lane. Five cards in one lane without going over 21 " +
            "clear it too.",
        seconds = 4f,
    ) { t ->
        table()
        val hands = listOf("Ace" to Lucky21Hands.ace, "Joker" to Lucky21Hands.joker, "Five cards" to Lucky21Hands.small)
        hands.forEachIndexed { i, (name, cards) ->
            val x = 20f + i * 30f
            // The last card of each lane drops in, and the lane lights up for it.
            val down = t > 1f + i * 0.4f
            lane(if (down) cards else cards.dropLast(1), x, cards.last().takeIf { !down }, y = 1f, h = 50f, cardW = 12.4f)
            if (down) box(x - LANE_W / 2f, 1f, LANE_W, 50f, Good, round = 2.6f, outline = 0.9f)
            label(name, x, 55.5f, 4.6f, if (down) Good else Dim)
        }
    },
    TutorialStep(
        "Hold a card for later",
        "Tap Hold to save a card for later or swap it with the one you're holding. You can do that once per card. " +
            "The Next card is always shown, so plan ahead.",
        seconds = 4.5f,
    ) { t ->
        table()
        val k = ease(t, 1.2f, 1.7f)
        val a = card(HEARTS, 11)
        val b = card(SPADES, 6)
        val c = card(CLUBS, 3)
        // Small cards at the sides and a big one in the middle, all standing on one line.
        val small = 18f
        val big = 26f
        val floor = 48f
        gap(20f, floor - small * 1.4f, small)
        if (k <= 0f) { label("Tap to", 20f, 33f, 3.6f, Dim, bold = false); label("hold", 20f, 37.5f, 3.6f, Dim, bold = false) }
        label("Hold", 20f, 53f, 4f, Dim, bold = false); label("Place", 50f, 53f, 4f, Dim, bold = false); label("Next", 80f, 53f, 4f, Dim, bold = false)
        if (k > 0f) card(c, 80f, floor - small * 1.4f, small)
        val wb = mix(small, big, k)
        card(b, mix(80f, 50f, k), floor - wb * 1.4f, wb)
        val wa = mix(big, small, k)
        card(a, mix(50f, 20f, k), floor - wa * 1.4f, wa)
        if (t < 2f) finger(23f, 41f, down = t in 0.9f..1.3f)
    },
    TutorialStep(
        "Build a streak",
        "Every clear raises your multiplier until you bust. A lane of one suit scores double. Finishing the deck pays a bonus " +
            "and wins back a heart, but from deck 2 every card has a time limit.",
        seconds = 4.5f,
    ) { t ->
        table()
        val last = Lucky21Hands.flush.last()
        val down = t > 0.8f
        val cleared = t > 1.5f
        lane(if (cleared) emptyList() else if (down) Lucky21Hands.flush else Lucky21Hands.flush.dropLast(1), 18f, last.takeIf { !down })
        if (cleared) shout("Flush\n×2", 18f, Good, t - 1.5f)
        val n = if (t < 1.5f) 0 else (1 + (t - 1.5f) / 1f).toInt().coerceAtMost(3)
        label("Streak $n", 65f, 12f, 5f, Dim, bold = false)
        label("×${listOf("1", "1.25", "1.5", "1.75")[n]}", 65f, 23f, 11f, Accent)
        val left = 1f - (t % 2.25f) / 2.25f
        box(36f, 41f, 58f, 3f, Color(0x33FFFFFF), round = 1.5f)
        box(36f, 41f, 58f * left, 3f, if (left < 0.3f) Bad else Accent, round = 1.5f)
        label("${Lucky21State.timeFor(2).toInt()} s a card", 65f, 49f, 4.4f, Dim, bold = false)
    },
)
