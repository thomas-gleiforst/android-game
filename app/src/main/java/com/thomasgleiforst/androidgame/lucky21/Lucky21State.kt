package com.thomasgleiforst.androidgame.lucky21

import com.thomasgleiforst.androidgame.common.SavableGame
import com.thomasgleiforst.androidgame.common.SaveReader
import com.thomasgleiforst.androidgame.common.SaveWriter
import kotlin.random.Random

/**
 * A playing card stored as an Int: 0..51 are the normal cards (suit = id / 13, rank = id % 13
 * with 0 = ace and 12 = king), and [JOKER] and above are jokers.
 */
object Cards {
    const val JOKER = 52
    const val ACE = 0
    val SUITS = listOf("\u2660", "\u2665", "\u2666", "\u2663") // spades, hearts, diamonds, clubs
    private val RANKS = listOf("A", "2", "3", "4", "5", "6", "7", "8", "9", "10", "J", "Q", "K")

    fun isJoker(card: Int) = card >= JOKER
    fun rank(card: Int) = card % 13
    fun suit(card: Int) = card / 13
    fun isRed(card: Int) = !isJoker(card) && (suit(card) == 1 || suit(card) == 2)
    /** Counting value with aces as 1; jokers count 0 (they finish a lane instead). */
    fun value(card: Int) = if (isJoker(card)) 0 else minOf(rank(card) + 1, 10)
    fun rankLabel(card: Int) = if (isJoker(card)) "\u2605" else RANKS[rank(card)]
    fun suitLabel(card: Int) = if (isJoker(card)) "" else SUITS[suit(card)]
    fun label(card: Int) = if (isJoker(card)) "Joker" else rankLabel(card) + suitLabel(card)
}

/**
 * Lucky 21: deal cards into four lanes and hit exactly 21.
 *
 * Each card goes into one of [LANES] lanes. A lane that adds up to exactly 21 clears for points
 * (aces count 1 or 11, faces 10). Five cards in a lane without going over also clear ("five
 * alive"). Going over 21 busts the lane and costs a heart; the run ends when the hearts are gone.
 * A joker finishes any lane at 21. Cards of one suit make a flush that doubles the clear.
 * Every clear since the last bust adds to a multiplier. One card can be kept in the hold slot,
 * swapped once per card, and the next card is always shown.
 *
 * Getting through a deck pays a bonus and gives back a heart, then a fresh deck comes. From the
 * second deck on each card has a time limit that shrinks every deck: run out and the card burns
 * and the multiplier drops.
 */
class Lucky21State(private val random: Random = Random.Default) : SavableGame {
    enum class Phase { PLAYING, DECK_DONE, OVER }

    /** A short-lived "+300" or "Bust!" for the screen to float above a lane (-1 = the deal area). */
    class Fx(val lane: Int, val text: String, val good: Boolean) {
        var age = 0f
    }

    var phase = Phase.PLAYING; private set
    val lanes: List<MutableList<Int>> = List(LANES) { mutableListOf() }
    /** Cards still to come; the next card is the last one. */
    val deck = mutableListOf<Int>()
    /** The card to place now, or -1 between decks. */
    var current = -1; private set
    /** The card in the hold slot, or -1. */
    var held = -1; private set
    /** The hold slot can be used once per card placed. */
    var holdUsed = false; private set
    var hearts = MAX_HEARTS; private set
    var score = 0; private set
    /** Clears since the last bust or burned card. */
    var streak = 0; private set
    var deckNo = 1; private set
    var clears = 0; private set
    var busts = 0; private set
    var placed = 0; private set
    /** Seconds left to place the current card; only counts when [cardTime] > 0. */
    var timeLeft = 0f; private set
    /** What the last finished deck paid. */
    var lastDeckBonus = 0; private set
    val fx = mutableListOf<Fx>()

    override var paused = false

    init { newDeck() }

    override val isGameOver get() = phase == Phase.OVER
    override val hasProgress get() = placed > 0 || deckNo > 1 || held >= 0

    /** Seconds per card in the current deck, or 0 for no clock. */
    val cardTime: Float get() = timeFor(deckNo)

    /** The multiplier the next clear will score with. */
    val multiplier: Float get() = 1f + 0.25f * minOf(streak, MAX_STREAK_STEPS)

    /** The card after [current], or -1 if there isn't one. */
    val next: Int get() = deck.lastOrNull() ?: -1

    /** Cards left to deal after the current one (the held card not included). */
    val cardsLeft get() = deck.size

    override fun reset() {
        phase = Phase.PLAYING
        lanes.forEach { it.clear() }
        held = -1; holdUsed = false
        hearts = MAX_HEARTS; score = 0; streak = 0; deckNo = 1
        clears = 0; busts = 0; placed = 0; lastDeckBonus = 0
        paused = false
        fx.clear()
        newDeck()
    }

    private fun newDeck() {
        deck.clear()
        deck += (0 until 52)
        repeat(jokersFor(deckNo)) { deck += Cards.JOKER + it }
        deck.shuffle(random)
        lanes.forEach { it.clear() }
        held = -1; holdUsed = false
        phase = Phase.PLAYING
        draw()
    }

    /** Deals the next card, or finishes the deck when there are none left. */
    private fun draw() {
        holdUsed = false
        timeLeft = cardTime
        current = when {
            deck.isNotEmpty() -> deck.removeAt(deck.lastIndex)
            held >= 0 -> held.also { held = -1 }
            else -> -1
        }
        if (current < 0) finishDeck()
    }

    private fun finishDeck() {
        lastDeckBonus = DECK_BONUS * deckNo + HEART_BONUS * hearts
        score += lastDeckBonus
        if (hearts < MAX_HEARTS) hearts++
        phase = Phase.DECK_DONE
        fx += Fx(-1, "Deck ${deckNo} done! +${lastDeckBonus}", true)
    }

    /** Starts the next deck after a deck has been finished. */
    fun nextDeck() {
        if (phase != Phase.DECK_DONE) return
        deckNo++
        newDeck()
    }

    /** Whether the hold slot can be used now. */
    val canHold get() = phase == Phase.PLAYING && current >= 0 && !holdUsed && (held >= 0 || deck.isNotEmpty())

    /** Puts the current card in the hold slot (dealing the next) or swaps it with the held card. */
    fun hold() {
        if (!canHold) return
        if (held < 0) {
            held = current
            current = deck.removeAt(deck.lastIndex)
        } else {
            val h = held
            held = current
            current = h
        }
        holdUsed = true
    }

    /** What placing the current card on [lane] would do, without doing it. */
    fun preview(lane: Int): Outcome {
        if (current < 0) return Outcome.NONE
        return outcome(lanes[lane] + current)
    }

    enum class Outcome { NONE, ADD, CLEAR, FIVE, BUST }

    /** Places the current card on [lane]. */
    fun place(lane: Int) {
        if (phase != Phase.PLAYING || current < 0 || lane !in 0 until LANES) return
        val cards = lanes[lane]
        cards += current
        placed++
        when (outcome(cards)) {
            Outcome.CLEAR, Outcome.FIVE -> clear(lane)
            Outcome.BUST -> bust(lane)
            else -> {}
        }
        if (phase == Phase.PLAYING) draw()
    }

    private fun clear(lane: Int) {
        val cards = lanes[lane]
        val points = (basePoints(cards) * multiplier).toInt()
        score += points
        clears++
        streak++
        val tag = when {
            cards.any(Cards::isJoker) -> "Joker"
            outcome(cards) == Outcome.FIVE -> "Five alive"
            cards.size >= 5 -> "Five-card 21"
            else -> "21"
        }
        fx += Fx(lane, (if (isFlush(cards)) "Flush $tag" else tag) + "\n+$points", true)
        cards.clear()
    }

    private fun bust(lane: Int) {
        lanes[lane].clear()
        busts++
        streak = 0
        hearts--
        fx += Fx(lane, "Bust!", false)
        if (hearts <= 0) {
            phase = Phase.OVER
            current = -1
        }
    }

    /** The clock ran out on the current card: it burns and the streak ends. */
    private fun burn() {
        streak = 0
        fx += Fx(-1, "Too slow! ${Cards.label(current)} burned", false)
        draw()
    }

    fun update(dt: Float) {
        if (paused) return
        fx.forEach { it.age += dt }
        fx.removeAll { it.age > FX_SECONDS }
        if (phase == Phase.PLAYING && cardTime > 0f && current >= 0) {
            timeLeft -= dt
            if (timeLeft <= 0f) burn()
        }
    }

    override fun save(out: SaveWriter) {
        out.int(SAVE_VERSION)
        out.int(phase.ordinal); out.int(score); out.int(hearts); out.int(streak); out.int(deckNo)
        out.int(clears); out.int(busts); out.int(placed); out.int(lastDeckBonus)
        out.int(current); out.int(held); out.bool(holdUsed); out.float(timeLeft)
        out.int(deck.size); deck.forEach { out.int(it) }
        lanes.forEach { lane -> out.int(lane.size); lane.forEach { out.int(it) } }
    }

    override fun load(input: SaveReader) {
        check(input.int() == SAVE_VERSION) { "Old save" }
        val phase = Phase.entries[input.int()]
        val score = input.int(); val hearts = input.int(); val streak = input.int(); val deckNo = input.int()
        val clears = input.int(); val busts = input.int(); val placed = input.int(); val lastDeckBonus = input.int()
        val current = input.int(); val held = input.int(); val holdUsed = input.bool(); val timeLeft = input.float()
        fun card() = input.int().also { check(it in 0 until Cards.JOKER + 2) }
        val deck = List(input.int()) { card() }
        val lanes = List(LANES) { List(input.int().also { check(it in 0..5) }) { card() } }
        check(deckNo >= 1 && hearts in 0..MAX_HEARTS)
        check(current in -1 until Cards.JOKER + 2 && held in -1 until Cards.JOKER + 2)
        this.phase = phase; this.score = score; this.hearts = hearts; this.streak = streak; this.deckNo = deckNo
        this.clears = clears; this.busts = busts; this.placed = placed; this.lastDeckBonus = lastDeckBonus
        this.current = current; this.held = held; this.holdUsed = holdUsed; this.timeLeft = timeLeft
        this.deck.clear(); this.deck += deck
        this.lanes.forEachIndexed { i, lane -> lane.clear(); lane += lanes[i] }
        fx.clear()
    }

    companion object {
        const val LANES = 4
        const val MAX_HEARTS = 3
        const val MAX_STREAK_STEPS = 8
        const val DECK_BONUS = 150
        const val HEART_BONUS = 50
        const val FIVE_BONUS = 150
        const val FX_SECONDS = 1.4f
        private const val SAVE_VERSION = 1

        fun jokersFor(deckNo: Int) = if (deckNo <= 1) 2 else 1

        /** No clock on the first deck, then 8 s per card, a second less each deck, down to 3 s. */
        fun timeFor(deckNo: Int): Float = if (deckNo <= 1) 0f else maxOf(3f, 10f - deckNo)

        /** The lane's total with aces as 1. */
        fun hardTotal(cards: List<Int>) = cards.sumOf(Cards::value)

        /** The best total of a lane: one ace counts 11 when that doesn't go over 21. */
        fun total(cards: List<Int>): Int {
            val hard = hardTotal(cards)
            val hasAce = cards.any { !Cards.isJoker(it) && Cards.rank(it) == Cards.ACE }
            return if (hasAce && hard + 10 <= 21) hard + 10 else hard
        }

        /** True when the total shown can still drop by 10 (an ace counted as 11). */
        fun isSoft(cards: List<Int>) = total(cards) != hardTotal(cards)

        fun outcome(cards: List<Int>): Outcome = when {
            cards.isEmpty() -> Outcome.NONE
            cards.any(Cards::isJoker) -> Outcome.CLEAR
            hardTotal(cards) > 21 -> Outcome.BUST
            total(cards) == 21 -> Outcome.CLEAR
            cards.size >= 5 -> Outcome.FIVE
            else -> Outcome.ADD
        }

        /** Two or more normal cards, all of one suit (a joker fits any suit). */
        fun isFlush(cards: List<Int>): Boolean {
            val natural = cards.filterNot(Cards::isJoker)
            return natural.size >= 2 && natural.all { Cards.suit(it) == Cards.suit(natural[0]) }
        }

        /** Points for clearing [cards], before the streak multiplier. */
        fun basePoints(cards: List<Int>): Int {
            val base = when {
                cards.any(Cards::isJoker) -> 50 + 25 * (cards.size - 1)
                outcome(cards) == Outcome.FIVE -> FIVE_BONUS + 5 * total(cards)
                else -> 100 + 25 * (cards.size - 2) + if (cards.size >= 5) FIVE_BONUS else 0
            }
            return if (isFlush(cards)) base * 2 else base
        }
    }
}
