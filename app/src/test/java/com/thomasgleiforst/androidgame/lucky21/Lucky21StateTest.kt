package com.thomasgleiforst.androidgame.lucky21

import com.thomasgleiforst.androidgame.lucky21.Lucky21State.Companion.basePoints
import com.thomasgleiforst.androidgame.lucky21.Lucky21State.Companion.outcome
import com.thomasgleiforst.androidgame.lucky21.Lucky21State.Companion.total
import com.thomasgleiforst.androidgame.lucky21.Lucky21State.Outcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class Lucky21StateTest {
    // Card ids: suit * 13 + rank, rank 0 = ace.
    private fun spade(rank: Int) = rank - 1
    private fun heart(rank: Int) = 13 + rank - 1
    private val joker = Cards.JOKER

    /** Makes the next cards dealt [cards], in order, by rigging the deck. */
    private fun Lucky21State.rig(vararg cards: Int) {
        deck.clear()
        deck += cards.drop(1).reversed()
        // Swap the current card in through a save, since it's private to set.
        val s = saveToString().split(' ').toMutableList()
        s[10] = cards[0].toString()
        loadFromString(s.joinToString(" "))
    }

    @Test
    fun acesCountElevenWhenThatFits() {
        assertEquals(21, total(listOf(spade(1), spade(13))))
        assertEquals(12, total(listOf(spade(1), heart(1))))
        assertEquals(21, total(listOf(spade(1), spade(5), heart(5))))
        assertEquals(Outcome.BUST, outcome(listOf(spade(10), spade(9), heart(5))))
        assertEquals(Outcome.FIVE, outcome(listOf(spade(2), heart(2), spade(3), heart(3), spade(4))))
        assertEquals(Outcome.CLEAR, outcome(listOf(spade(2), joker)))
    }

    @Test
    fun flushDoublesAndFiveCardTwentyOneBeatsFiveAlive() {
        assertEquals(200, basePoints(listOf(spade(1), spade(12))))
        assertEquals(100, basePoints(listOf(spade(1), heart(12))))
        val fiveAlive = basePoints(listOf(spade(2), heart(2), spade(3), heart(3), spade(10)))
        val fiveTwentyOne = basePoints(listOf(spade(2), heart(2), spade(3), heart(4), spade(10)))
        assertTrue(fiveTwentyOne > fiveAlive)
    }

    @Test
    fun hittingTwentyOneClearsTheLaneAndScores() {
        val game = Lucky21State(Random(1))
        game.rig(spade(10), heart(1), spade(5))
        game.place(0)
        game.place(0)
        assertTrue(game.lanes[0].isEmpty())
        assertEquals(100, game.score)
        assertEquals(1, game.streak)
        assertEquals(spade(5), game.current)
    }

    @Test
    fun bustingCostsAHeartAndTheStreak() {
        val game = Lucky21State(Random(1))
        game.rig(spade(10), heart(1), spade(10), heart(9), spade(5), spade(2))
        game.place(0); game.place(0) // 21
        game.place(1); game.place(1); game.place(1) // 10 + 9 + 5 = bust
        assertEquals(Lucky21State.MAX_HEARTS - 1, game.hearts)
        assertEquals(0, game.streak)
        assertTrue(game.lanes[1].isEmpty())
    }

    @Test
    fun runEndsWhenTheHeartsAreGone() {
        val game = Lucky21State(Random(1))
        val cards = IntArray(9) { spade(10) }
        game.rig(*cards)
        repeat(Lucky21State.MAX_HEARTS) { game.place(0); game.place(0); game.place(0) }
        assertTrue(game.isGameOver)
        game.place(1)
        assertTrue(game.lanes[1].isEmpty())
    }

    @Test
    fun holdKeepsACardAndSwapsOncePerCard() {
        val game = Lucky21State(Random(1))
        game.rig(spade(7), heart(3), spade(9))
        game.hold()
        assertEquals(spade(7), game.held)
        assertEquals(heart(3), game.current)
        assertFalse(game.canHold)
        game.place(0)
        assertTrue(game.canHold)
        game.hold()
        assertEquals(spade(7), game.current)
        assertEquals(spade(9), game.held)
    }

    @Test
    fun finishingTheDeckPaysAndStartsAClockedDeck() {
        val game = Lucky21State(Random(1))
        game.rig(spade(10), spade(5))
        game.place(0); game.place(1)
        assertEquals(Lucky21State.Phase.DECK_DONE, game.phase)
        assertEquals(Lucky21State.DECK_BONUS + Lucky21State.HEART_BONUS * 3, game.score)
        game.nextDeck()
        assertEquals(2, game.deckNo)
        assertEquals(53 - 1, game.cardsLeft)
        assertTrue(game.lanes.all { it.isEmpty() })
        assertTrue(game.cardTime > 0f)
    }

    @Test
    fun theClockBurnsTheCard() {
        val game = Lucky21State(Random(1))
        game.rig(spade(10)); game.place(0) // finish deck 1
        game.nextDeck()
        assertEquals(8f, game.cardTime)
        val left = game.cardsLeft
        repeat(165) { game.update(0.05f) } // a little over 8 s: one card burns
        assertEquals(left - 1, game.cardsLeft)
        assertEquals(0, game.streak)
        assertTrue(game.lanes.all { it.isEmpty() })
        game.paused = true
        repeat(400) { game.update(0.05f) }
        assertEquals(left - 1, game.cardsLeft)
    }

    @Test
    fun saveAndLoadRestoresTheRun() {
        val game = Lucky21State(Random(3))
        repeat(7) { game.place(it % 4) }
        game.hold()
        val copy = Lucky21State(Random(99))
        assertTrue(copy.loadFromString(game.saveToString()))
        assertEquals(game.saveToString(), copy.saveToString())
        assertEquals(game.lanes, copy.lanes)
        assertEquals(game.current, copy.current)
    }

    /** A simple player: clear if it can, never bust if it can help it, keep lanes low otherwise. */
    private fun play(game: Lucky21State) {
        fun rate(cards: List<Int>): Double = when (outcome(cards)) {
            Outcome.CLEAR, Outcome.FIVE -> 1000.0 + basePoints(cards)
            Outcome.BUST -> -1000.0
            else -> {
                val t = total(cards)
                // Prefer totals that leave room, and avoid the 12-16 dead zone where most cards bust.
                -(if (t in 12..16) 30.0 else 0.0) - t - cards.size * 2
            }
        }
        var guard = 0
        while (!game.isGameOver && game.deckNo <= 30 && guard++ < 10_000) {
            if (game.phase == Lucky21State.Phase.DECK_DONE) { game.nextDeck(); continue }
            val card = game.current
            val best = (0 until Lucky21State.LANES).maxBy { rate(game.lanes[it] + card) }
            val bestScore = rate(game.lanes[best] + card)
            // A joker is worth saving for a high lane.
            if (Cards.isJoker(card) && game.canHold && game.held < 0 && game.lanes.all { total(it) < 12 }) {
                game.hold(); continue
            }
            if (bestScore < -500 && game.canHold) {
                game.hold()
                continue
            }
            game.place(best)
        }
    }

    @Test
    fun aSimplePlayerGetsThroughAFewDecksButNotForever() {
        val decks = mutableListOf<Int>()
        val scores = mutableListOf<Int>()
        repeat(200) { seed ->
            val game = Lucky21State(Random(seed))
            play(game)
            decks += game.deckNo
            scores += game.score
        }
        val avg = decks.average()
        println("Lucky 21 bot: decks reached avg ${"%.2f".format(avg)}, median ${decks.sorted()[100]}, " +
            "max ${decks.max()}, score avg ${scores.average().toInt()}, max ${scores.max()}")
        assertTrue("too hard: $avg", avg >= 1.3)
        assertTrue("too easy: $avg", avg <= 15)
    }
}
