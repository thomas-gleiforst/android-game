package com.thomasgleiforst.androidgame.tutorial

import com.thomasgleiforst.androidgame.Game
import com.thomasgleiforst.androidgame.alchemy.AlchemyState
import com.thomasgleiforst.androidgame.alchemy.Move
import com.thomasgleiforst.androidgame.alchemy.WordGraph
import com.thomasgleiforst.androidgame.common.KeyValueStore
import com.thomasgleiforst.androidgame.lucky21.Lucky21State
import com.thomasgleiforst.androidgame.lucky21.Lucky21State.Outcome
import com.thomasgleiforst.androidgame.wordvault.Mark
import com.thomasgleiforst.androidgame.wordvault.WordVaultState
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The pictures show made-up moves, so these check them against the games' real rules. */
class TutorialsTest {
    private class MapStore : KeyValueStore {
        val values = mutableMapOf<String, Int>()
        override fun getInt(key: String, default: Int) = values[key] ?: default
        override fun putInt(key: String, value: Int) { values[key] = value }
    }

    private fun words(name: String) = listOf("src/main/assets/words/$name", "app/src/main/assets/words/$name")
        .map(::File).first { it.exists() }.readLines()

    @Test
    fun `every game has a short tutorial`() {
        for (game in Game.entries) {
            val steps = Tutorials.of(game)
            assertTrue("${game.title} has ${steps.size} steps", steps.size in 2..6)
            for (step in steps) {
                assertTrue("${game.title}: ${step.title}", step.title.isNotBlank() && step.title.length <= 34)
                assertTrue("${game.title}: ${step.title} is ${step.text.length} long", step.text.length in 20..260)
                assertTrue(step.seconds > 0f)
            }
        }
    }

    @Test
    fun `a tutorial opens by itself once, and only for new players`() {
        val seen = TutorialsSeen(MapStore())
        assertTrue(seen.shouldOffer(Game.LUMEN, best = 0, inProgress = false))
        assertFalse(seen.shouldOffer(Game.LUMEN, best = 120, inProgress = false))
        assertFalse(seen.shouldOffer(Game.LUMEN, best = 0, inProgress = true))
        seen.markSeen(Game.LUMEN)
        assertFalse(seen.shouldOffer(Game.LUMEN, best = 0, inProgress = false))
        assertTrue(seen.shouldOffer(Game.DODGE, best = 0, inProgress = false))
    }

    @Test
    fun `lucky 21 hands do what the pictures say`() = with(Lucky21Hands) {
        assertEquals(15, Lucky21State.total(start))
        assertEquals(Outcome.CLEAR, Lucky21State.outcome(start + six))
        assertEquals(125, Lucky21State.basePoints(start + six))
        assertEquals(Outcome.BUST, Lucky21State.outcome(tooHigh + five))
        assertEquals(24, Lucky21State.hardTotal(tooHigh + five))
        assertEquals(Outcome.CLEAR, Lucky21State.outcome(ace))
        assertEquals(Outcome.CLEAR, Lucky21State.outcome(joker))
        assertEquals(Outcome.FIVE, Lucky21State.outcome(small))
        assertEquals(Outcome.CLEAR, Lucky21State.outcome(flush))
        assertTrue(Lucky21State.isFlush(flush))
    }

    @Test
    fun `word vault words are real and marked as described`() {
        assertTrue(VaultWords.SECRET in words("answers.txt"))
        assertTrue(VaultWords.GUESS in words("valid.txt"))
        assertEquals(
            listOf(Mark.PRESENT, Mark.CORRECT, Mark.ABSENT, Mark.PRESENT),
            WordVaultState.markGuess(VaultWords.GUESS, VaultWords.SECRET),
        )
    }

    @Test
    fun `word alchemy chains follow the rules`() {
        val graph = WordGraph(words("answers.txt"), words("valid.txt"))
        val all = AlchemyWords.chain + AlchemyWords.moves.flatMap { listOf(it.first, it.second) }
        for (word in all) assertTrue(word, graph.isWord(word))
        assertEquals(
            listOf(Move.CHANGE, Move.ADD, Move.DROP, Move.SHUFFLE),
            AlchemyWords.moves.map { (a, b) -> WordGraph.classify(a, b) },
        )
        // The first recipes have a par of 2, like the one shown, which scores 500 with two kinds of move.
        assertFalse(graph.reachableWithin(AlchemyWords.chain.first(), AlchemyWords.chain.last(), 1))
        val state = AlchemyState(graph)
        assertEquals(2, state.par)
        assertEquals(500, state.pointsFor(moves = 2, kinds = 2))
    }
}
