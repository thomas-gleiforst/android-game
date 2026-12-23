package com.thomasgleiforst.androidgame.tutorial

import androidx.compose.ui.graphics.Color
import com.thomasgleiforst.androidgame.lucky21.Cards
import com.thomasgleiforst.androidgame.lucky21.Lucky21State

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

private fun Stage.card(card: Int, x: Float, y: Float, w: Float = 13f) {
    val h = w * 1.4f
    box(x - w / 2f, y - h / 2f, w, h, Color(0xFFFAF7F0))
    box(x - w / 2f, y - h / 2f, w, h, Color(0x66000000), outline = 0.3f)
    val ink = if (Cards.isJoker(card)) Color(0xFF7E57C2) else if (Cards.isRed(card)) Color(0xFFD32F2F) else Color(0xFF212121)
    if (Cards.isJoker(card)) {
        label("★", x, y - h * 0.12f, w * 0.55f, ink)
        label("Joker", x, y + h * 0.26f, w * 0.26f, ink)
    } else {
        label(Cards.rankLabel(card), x, y - h * 0.2f, w * 0.48f, ink)
        label(Cards.suitLabel(card), x, y + h * 0.2f, w * 0.48f, ink)
    }
}

private fun Stage.table() = box(0f, 0f, 100f, 60f, Felt, round = 0f)

/** A lane holding [cards] side by side, with its total underneath in [color]. */
private fun Stage.lane(cards: List<Int>, x: Float, y: Float, w: Float, total: String, color: Color = Color.White, cardW: Float = 13f) {
    val h = cardW * 1.4f + 14f
    box(x - w / 2f, y - 3f, w, h, Lane)
    if (color != Color.White) box(x - w / 2f, y - 3f, w, h, color, outline = 0.8f)
    val step = cardW + 1.5f
    cards.forEachIndexed { i, c -> card(c, x + (i - (cards.size - 1) / 2f) * step, y + cardW * 0.7f, cardW) }
    label(total, x, y + cardW * 1.4f + 5.5f, 6f, color)
}

private fun Stage.heartsLeft(full: Int) {
    for (i in 0 until Lucky21State.MAX_HEARTS) label("♥", 82f + i * 6f, 7f, 6f, if (i < full) Bad else Color(0x33FFFFFF))
}

private fun total(cards: List<Int>) = "${Lucky21State.total(cards)}"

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
            "and scores. Number cards count as they are, and J, Q and K count 10.",
        seconds = 4.5f,
    ) { t ->
        table()
        val k = ease(t, 1.2f, 1.7f)
        val done = k >= 1f
        val cards = Lucky21Hands.start + if (done) listOf(Lucky21Hands.six) else emptyList()
        if (t < 2.8f) lane(cards, 34f, 6f, 50f, total(cards), if (done) Good else Color.White)
        else { lane(emptyList(), 34f, 6f, 50f, ""); label("21!  +125", 34f, 20f, 8f, Good) }
        lane(listOf(card(DIAMONDS, 13)), 78f, 6f, 26f, "10")
        if (!done) card(Lucky21Hands.six, mix(50f, 48.5f, k), mix(49f, 15f, k))
        if (t < 1.8f) finger(40f, 33f, down = t in 0.9f..1.3f)
    },
    TutorialStep(
        "Don't go over",
        "A lane that passes 21 goes bust: it's wiped and you lose one of ${Lucky21State.MAX_HEARTS} hearts. Before you tap, " +
            "lanes glow green for a clear and red for a bust.",
        seconds = 4f,
    ) { t ->
        table()
        val k = ease(t, 1.3f, 1.8f)
        val cards = Lucky21Hands.tooHigh + if (k >= 1f) listOf(Lucky21Hands.five) else emptyList()
        if (t < 2.6f) lane(cards, 38f, 8f, 50f, if (k >= 1f) "24" else total(cards), Bad)
        else { lane(emptyList(), 38f, 8f, 50f, ""); label("Bust!", 38f, 21f, 9f, Bad) }
        if (k < 1f) card(Lucky21Hands.five, mix(82f, 52.5f, k), mix(40f, 17f, k))
        heartsLeft(if (t > 2.6f) 2 else 3)
    },
    TutorialStep(
        "Special clears",
        "An ace counts as 1 or 11, whichever helps. A joker finishes any lane. Five cards without going over clear " +
            "too, whatever they add up to.",
        seconds = 4f,
    ) { t ->
        table()
        val glow = 0.6f + 0.4f * kotlin.math.abs(1f - (t % 2f))
        lane(Lucky21Hands.ace, 25f, 5f, 36f, "Ace = 11", Good.fade(glow), cardW = 9f)
        lane(Lucky21Hands.joker, 75f, 5f, 36f, "Joker", Good.fade(glow), cardW = 9f)
        lane(Lucky21Hands.small, 50f, 34f, 62f, "Five cards", Good.fade(glow), cardW = 9f)
    },
    TutorialStep(
        "Hold a card for later",
        "Tap Hold to keep a card back, or to swap it with the one you're holding. You can do that once per card. " +
            "The Next card is always shown, so plan ahead.",
        seconds = 4.5f,
    ) { t ->
        table()
        val k = ease(t, 1.2f, 1.7f)
        val a = card(HEARTS, 11)
        val b = card(SPADES, 6)
        val c = card(CLUBS, 3)
        box(15f, 18f, 15f, 21f, Color(0x33FFFFFF), outline = 0.6f)
        label("Hold", 22.5f, 46f, 5f, Dim); label("Place", 50f, 50f, 5f, Dim); label("Next", 77.5f, 46f, 5f, Dim)
        if (k > 0f) card(c, 77.5f, 28.5f, 14f * k)
        card(b, mix(77.5f, 50f, k), 28.5f, mix(14f, 20f, k))
        card(a, mix(50f, 22.5f, k), 28.5f, mix(20f, 14f, k))
        if (t < 2f) finger(24f, 33f, down = t in 0.9f..1.3f)
    },
    TutorialStep(
        "Build a streak",
        "Every clear raises your multiplier until you bust. A lane of one suit scores double. Finishing the deck pays a bonus " +
            "and wins back a heart, but from deck 2 every card has a time limit.",
        seconds = 4.5f,
    ) { t ->
        table()
        lane(Lucky21Hands.flush, 32f, 8f, 50f, "One suit: x2", Good)
        val n = (t / 1.1f).toInt().coerceAtMost(3)
        label("Streak", 79f, 14f, 5f, Dim)
        label("x${listOf("1", "1.25", "1.5", "1.75")[n]}", 79f, 24f, 10f, Accent)
        val left = 1f - (t % 2.25f) / 2.25f
        box(10f, 50f, 80f, 3.5f, Color(0x33FFFFFF), round = 1.7f)
        box(10f, 50f, 80f * left, 3.5f, if (left < 0.3f) Bad else Accent, round = 1.7f)
    },
)
