package com.thomasgleiforst.androidgame.alchemy

import com.thomasgleiforst.androidgame.alchemy.AlchemyState.Phase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.random.Random

class AlchemyStateTest {
    private val small = WordGraph(
        common = listOf("cold", "cord", "card", "ward", "warm", "word", "draw", "wards", "sword"),
        valid = listOf("corm", "worm"),
    )

    private fun AlchemyState.play(word: String): Boolean {
        repeat(input.length) { backspace() }
        word.forEach { type(it) }
        return enter()
    }

    @Test
    fun movesAreClassified() {
        assertEquals(Move.CHANGE, WordGraph.classify("cold", "cord"))
        assertEquals(Move.ADD, WordGraph.classify("ward", "wards"))
        assertEquals(Move.ADD, WordGraph.classify("word", "sword"))
        assertEquals(Move.DROP, WordGraph.classify("sword", "word"))
        assertEquals(Move.SHUFFLE, WordGraph.classify("ward", "draw"))
        assertNull(WordGraph.classify("cold", "card"))
        assertNull(WordGraph.classify("cold", "cold"))
        assertNull(WordGraph.classify("ward", "swords"))
    }

    @Test
    fun neighboursFollowEveryKindOfMove() {
        assertEquals(setOf("cold", "corm", "card", "word"), small.neighbours("cord").toSet())
        assertEquals(setOf("card", "warm", "word", "draw", "wards"), small.neighbours("ward").toSet())
        assertEquals(setOf("cold", "card", "word"), small.neighbours("cord", commonOnly = true).toSet())
    }

    @Test
    fun pathPrefersCommonWordsAndIsShortest() {
        assertChain(small.path("cold", "warm"), "cold", "warm", 4)
        // From an unusual word it steps straight back onto common ones.
        val fromRare = small.path("corm", "draw")
        assertChain(fromRare, "corm", "draw", 4)
        assertTrue(fromRare!!.drop(1).all { small.isCommon(it) })
        assertTrue(small.reachableWithin("cold", "warm", 4))
        assertFalse(small.reachableWithin("cold", "warm", 3))
    }

    private fun assertChain(path: List<String>?, from: String, to: String, moves: Int) {
        assertNotNull(path)
        assertEquals(from, path!!.first())
        assertEquals(to, path.last())
        assertEquals(moves, path.size - 1)
        assertTrue(path.zipWithNext().all { (a, b) -> WordGraph.classify(a, b) != null })
    }

    @Test
    fun refusesWordsThatAreNotOneMoveOrNotWords() {
        val s = AlchemyState(small, Random(1))
        val before = s.drops
        val far = small.common.first { WordGraph.classify(s.current, it) == null && it != s.current }
        assertFalse(s.play(far))
        assertFalse(s.play("zzzz"))
        assertFalse(s.play(s.current))
        assertEquals(before, s.drops)
        assertEquals(1, s.chain.size)
        assertEquals(3, s.rejectCount)
    }

    @Test
    fun followingHintsFinishesAtParWithBonusDropsAndPoints() {
        val s = AlchemyState(small, Random(3))
        val drops = s.drops
        val par = s.par
        assertTrue(par >= 1)
        while (s.phase == Phase.PLAYING) {
            s.hint()
            val next = assertNotNullAndGet(s.hintWord)
            assertTrue(s.play(next))
        }
        assertEquals(Phase.SOLVED, s.phase)
        assertEquals(par, s.moves)
        // Finishing at par pours back what the moves cost; each hint's drop stays spent.
        assertEquals(drops - par * AlchemyState.HINT_COST, s.drops)
        assertTrue(s.lastPoints > 0)
        assertEquals(s.lastPoints, s.score)
    }

    private fun assertNotNullAndGet(w: String?): String { assertNotNull(w); return w!! }

    @Test
    fun hintsCostADropAndNeedOneLeftToPlay() {
        val s = AlchemyState(small, Random(9))
        s.hint()
        assertEquals(AlchemyState.START_DROPS - 1, s.drops)
        assertEquals(1, s.hintsUsed)
        assertFalse(s.canHint) // Already showing one.
        // Burn drops down to 1 by bouncing between two words.
        val a = s.current
        val b = small.neighbours(a).first { it != s.goal }
        while (s.drops > 1) { assertTrue(s.play(b)); s.undo() }
        assertEquals(a, s.current)
        assertFalse(s.canHint)
        s.hint()
        assertEquals(1, s.drops)
        assertEquals(1, s.hintsUsed)
    }

    @Test
    fun repeatsAreRefusedAndUndoKeepsTheSpentDrop() {
        val s = AlchemyState(small, Random(4))
        val first = small.neighbours(s.current).first { it != s.goal }
        assertTrue(s.play(first))
        val drops = s.drops
        assertFalse(s.play(s.start))
        s.undo()
        assertEquals(1, s.chain.size)
        assertEquals(drops, s.drops)
    }

    @Test
    fun runningDryEndsTheRunAndShowsTheWay() {
        val s = AlchemyState(small, Random(5))
        // Bounce between two words that aren't the goal until the flask is empty.
        val a = s.current
        val b = small.neighbours(a).first { it != s.goal }
        var wordsLeft = s.drops
        while (s.phase == Phase.PLAYING && wordsLeft > 0) {
            if (s.current == a) assertTrue(s.play(b)) else s.undo().also { wordsLeft++ }
            wordsLeft--
        }
        assertEquals(Phase.OVER, s.phase)
        assertTrue(s.isGameOver)
        assertEquals(s.goal, s.answer.last())
    }

    @Test
    fun flairRewardsMixingMovesAndHintsHalvePoints() {
        val s = AlchemyState(small, Random(6))
        val one = s.pointsFor(s.par, 1, hints = 0)
        assertEquals((s.par * 100 * 2.0).toInt(), one)
        assertEquals((s.par * 100 * 2.0 * 1.5).toInt(), s.pointsFor(s.par, 3, hints = 0))
        assertEquals(one / 2, s.pointsFor(s.par, 1, hints = 1))
        assertTrue(s.pointsFor(s.par + 3, 1, 0) < s.pointsFor(s.par + 1, 1, 0))
    }

    @Test
    fun skippingCostsDropsAndMovesOn() {
        val s = AlchemyState(small, Random(7))
        s.skip()
        assertEquals(Phase.SKIPPED, s.phase)
        assertEquals(AlchemyState.START_DROPS - AlchemyState.SKIP_COST, s.drops)
        assertEquals(s.goal, s.answer.last())
        s.next()
        assertEquals(1, s.recipe)
        assertEquals(Phase.PLAYING, s.phase)
    }

    @Test
    fun saveAndLoadKeepTheChain() {
        val s = AlchemyState(small, Random(8))
        assertTrue(s.play(small.neighbours(s.current).first { it != s.goal }))
        s.type('w')
        val copy = AlchemyState(small, Random(99))
        assertTrue(copy.loadFromString(s.saveToString()))
        assertEquals(s.chain, copy.chain)
        assertEquals(s.goal, copy.goal)
        assertEquals(s.par, copy.par)
        assertEquals(s.drops, copy.drops)
        assertEquals(s.input, copy.input)
        assertEquals(s.saveToString(), copy.saveToString())
        assertFalse(copy.loadFromString("1 0 0"))
    }

    private fun realWords(): WordGraph {
        val dir = listOf(File("src/main/assets/words"), File("app/src/main/assets/words")).first { it.isDirectory }
        return WordGraph.fromText(File(dir, "answers.txt").readText(), File(dir, "valid.txt").readText())
    }

    @Test
    fun realRecipesHaveTrueParsAndGetHarder() {
        val words = realWords()
        val s = AlchemyState(words, Random(11))
        val pars = mutableListOf<Int>()
        repeat(14) {
            pars += s.par
            assertTrue(words.isCommon(s.start) && words.isCommon(s.goal))
            // No way through any words beats par, and the hint path matches it.
            assertFalse(words.reachableWithin(s.start, s.goal, s.par - 1))
            val path = words.path(s.start, s.goal)!!
            assertEquals(s.par + 1, path.size)
            path.drop(1).forEach { assertTrue(s.play(it)) }
            s.next()
        }
        assertEquals(listOf(2, 2, 3), pars.take(3))
        assertTrue(pars.max() >= 4)
    }

    @Test
    fun aBotPlayingAtParKeepsGoing() {
        val words = realWords()
        val s = AlchemyState(words, Random(12))
        val start = System.currentTimeMillis()
        repeat(25) {
            words.path(s.start, s.goal)!!.drop(1).forEach { assertTrue(s.play(it)) }
            assertEquals(Phase.SOLVED, s.phase)
            s.next()
        }
        assertEquals(25, s.solved)
        // Playing at par every time neither gains nor loses drops.
        assertEquals(AlchemyState.START_DROPS, s.drops)
        println("25 recipes in ${System.currentTimeMillis() - start} ms, score ${s.score}, drops ${s.drops}")
    }
}
