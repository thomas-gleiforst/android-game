package com.thomasgleiforst.androidgame.lumen

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class LumenStateTest {

    /** Finds a set of pieces to turn that solves the board, using the fewest turns. */
    private fun LumenState.solution(): List<Int> {
        val rot = (0 until size * size).filter { canTurn(it) }
        for (flips in 0..rot.size) {
            for (mask in 0 until (1 shl rot.size)) {
                if (Integer.bitCount(mask) != flips) continue
                val copy = LumenState(Random(0))
                copy.loadFromString(saveToString())
                val picked = rot.filterIndexed { k, _ -> (mask shr k) and 1 == 1 }
                for (i in picked) copy.tap(i % size, i / size)
                if (copy.solved) return picked
            }
        }
        error("No solution")
    }

    private fun LumenState.solveNow() {
        for (i in solution()) tap(i % size, i / size)
    }

    private fun LumenState.finishSolve() {
        repeat(100) { if (solving) update(0.05f) }
    }

    @Test
    fun everyBoardIsSolvableButNotSolvedYet() {
        for (seed in 0 until 6) {
            val game = LumenState(Random(seed))
            while (game.level <= 25) {
                assertFalse("seed $seed level ${game.level} starts solved", game.solved)
                assertTrue(game.crystalsTotal >= 1)
                assertTrue(game.par >= 1)
                assertEquals(LumenState.sizeFor(game.level), game.size)
                assertTrue((0 until game.size * game.size).count { game.canTurn(it) } <= LumenState.MAX_ROTATABLE)
                val level = game.level
                game.solveNow()
                assertTrue("seed $seed level $level", game.solved)
                assertTrue(game.lastPerfect)
                game.finishSolve()
                assertEquals(level + 1, game.level)
            }
        }
    }

    @Test
    fun laterLevelsBringNewPieces() {
        val game = LumenState(Random(3))
        val seen = mutableSetOf<Int>()
        var bolted = false
        while (game.level <= 20) {
            game.kind.forEach { seen += it }
            if (game.fixed.any { it }) bolted = true
            game.solveNow()
            game.finishSolve()
        }
        assertTrue(seen.containsAll(listOf(LumenState.WALL, LumenState.MIRROR, LumenState.SPLITTER, LumenState.CRYSTAL, LumenState.MINE)))
        assertTrue(bolted)
    }

    @Test
    fun clockWaitsForTheFirstTapThenRunsOut() {
        val game = LumenState(Random(1))
        repeat(100) { game.update(1f) }
        assertEquals(LumenState.START_TIME, game.timeLeft, 0.001f)
        assertFalse(game.hasProgress)
        val i = (0 until game.size * game.size).first { game.canTurn(it) }
        game.tap(i % game.size, i / game.size)
        if (game.solved) return
        assertTrue(game.hasProgress)
        repeat(50) { game.update(1f) }
        assertTrue(game.isGameOver)
        assertFalse(game.tap(i % game.size, i / game.size))
    }

    @Test
    fun solvingScoresAndAddsTime() {
        val game = LumenState(Random(2))
        game.update(0f)
        val par = game.par
        game.solveNow()
        assertEquals(LumenState.points(1, true), game.score)
        assertEquals(LumenState.START_TIME + LumenState.timeBonus(par, true), game.timeLeft, 0.001f)
        // The clock stops while the solved board is shown.
        val time = game.timeLeft
        game.update(0.5f)
        assertEquals(time, game.timeLeft, 0.001f)
    }

    @Test
    fun extraTurnsLoseThePerfectBonus() {
        val game = LumenState(Random(4))
        val sol = game.solution()
        // Turn a piece that isn't needed there and back: same board, two wasted moves.
        val spare = (0 until game.size * game.size).first { game.canTurn(it) && it !in sol }
        game.tap(spare % game.size, spare / game.size)
        assertFalse(game.solved)
        game.tap(spare % game.size, spare / game.size)
        assertEquals(2, game.moves)
        game.solveNow()
        assertTrue(game.solved)
        assertFalse(game.lastPerfect)
        assertEquals(LumenState.points(1, false), game.score)
    }

    @Test
    fun skipCostsTimeAndGivesANewBoard() {
        val game = LumenState(Random(5))
        val before = game.board
        game.skip()
        assertEquals(before + 1, game.board)
        assertEquals(1, game.level)
        assertEquals(LumenState.START_TIME - LumenState.SKIP_COST, game.timeLeft, 0.001f)
        repeat(10) { game.skip() }
        assertTrue(game.isGameOver)
    }

    @Test
    fun boltedAndEmptyCellsDontTurn() {
        val game = LumenState(Random(6))
        val i = (0 until game.size * game.size).first { game.kind[it] == LumenState.EMPTY }
        assertFalse(game.tap(i % game.size, i / game.size))
        assertEquals(0, game.moves)
    }

    @Test
    fun zenHasNoClockAndNeverEnds() {
        val game = LumenState(Random(9))
        game.zen = true
        repeat(3) { game.solveNow(); game.finishSolve() }
        assertEquals(3, game.solvedCount)
        assertEquals(LumenState.START_TIME, game.timeLeft, 0.001f)
        repeat(20) { game.skip() }
        repeat(500) { game.update(1f) }
        assertFalse(game.isGameOver)
        assertEquals(LumenState.START_TIME, game.timeLeft, 0.001f)
        // The mode is locked once the run has started.
        game.zen = false
        assertTrue(game.zen)
        // Nothing to pause or resume in Zen, but the run is still saved.
        game.paused = true
        assertFalse(game.paused)
        assertTrue(game.hasProgress)
        assertFalse(game.offerResume)
        // It survives a save.
        val copy = LumenState(Random(1))
        assertTrue(copy.loadFromString(game.saveToString()))
        assertTrue(copy.zen)
        assertEquals(3, copy.solvedCount)
        assertFalse(copy.offerResume)
        // A timed run does offer to resume.
        val timed = LumenState(Random(3))
        timed.skip()
        assertTrue(timed.offerResume)
    }

    @Test
    fun readsSavesFromBeforeZen() {
        val game = LumenState(Random(10))
        val tokens = game.saveToString().split(' ').toMutableList()
        tokens[0] = "1"
        // Version 1 had no zen flag or solved count after the solve timer.
        tokens.removeAt(9); tokens.removeAt(8)
        val copy = LumenState(Random(2))
        assertTrue(copy.loadFromString(tokens.joinToString(" ")))
        assertFalse(copy.zen)
        assertEquals(game.par, copy.par)
        assertTrue(game.kind.contentEquals(copy.kind))
    }

    @Test
    fun saveRoundTrip() {
        val game = LumenState(Random(8))
        repeat(4) { game.solveNow(); game.finishSolve() }
        val i = (0 until game.size * game.size).first { game.canTurn(it) }
        game.tap(i % game.size, i / game.size)
        game.update(1.5f)
        val saved = game.saveToString()
        val copy = LumenState(Random(99))
        assertTrue(copy.loadFromString(saved))
        assertEquals(saved, copy.saveToString())
        assertEquals(game.level, copy.level)
        assertEquals(game.crystalsLit, copy.crystalsLit)
        assertTrue(game.beamIn.contentEquals(copy.beamIn))
        assertFalse(LumenState().loadFromString("garbage"))
    }
}
