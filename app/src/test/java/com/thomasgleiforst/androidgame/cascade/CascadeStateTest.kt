package com.thomasgleiforst.androidgame.cascade

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class CascadeStateTest {

    private fun game() = CascadeState(Random(7))

    /** Fills [row] with alternating colours (no colour groups) except for the given columns. */
    private fun fillRow(g: CascadeState, row: Int, except: Set<Int> = emptySet()) {
        for (c in 0 until g.columns) if (c !in except) g.setCell(c, row, 1 + (c + row) % 2 * 2)
    }

    @Test
    fun piecesAreConnectedShapesOfThreeOrFour() {
        val g = game()
        repeat(200) {
            val p = g.next
            assertTrue(p.size in 3..4)
            val cells = p.map { it.dx to it.dy }.toSet()
            assertEquals(p.size, cells.size)
            // Connected: every block touches another.
            for ((x, y) in cells) assertTrue(listOf(x - 1 to y, x + 1 to y, x to y - 1, x to y + 1).any { it in cells })
            g.hardDrop()
            if (g.isGameOver) g.reset()
        }
    }

    @Test
    fun fullRowClearsAndBlocksAboveFall() {
        val g = game()
        fillRow(g, g.rows - 1)
        g.setCell(0, g.rows - 2, 2)
        g.resolve()
        assertEquals(0, g[1, g.rows - 1])
        assertEquals(2, g[0, g.rows - 1]) // fell down into the cleared row
        assertEquals(g.columns, g.blocksCleared)
    }

    @Test
    fun colourGroupClears() {
        val g = game()
        val bottom = g.rows - 1
        for (c in 0 until 6) g.setCell(c, bottom, 4)
        g.setCell(6, bottom, 1)
        g.resolve()
        for (c in 0 until 6) assertEquals(0, g[c, bottom])
        assertEquals(1, g[6, bottom])
    }

    @Test
    fun fiveMatchingBlocksDoNotClear() {
        val g = game()
        val bottom = g.rows - 1
        for (c in 0 until 5) g.setCell(c, bottom, 4)
        g.resolve()
        assertEquals(4, g[0, bottom])
        assertEquals(0, g.blocksCleared)
    }

    @Test
    fun looseBlocksCascadeIntoAChain() {
        val g = game()
        val bottom = g.rows - 1
        // A group of six 2s clears; the 4s resting on it drop beside three more 4s and clear too.
        for (c in 0 until 3) g.setCell(c, bottom, 4)
        for (c in 3 until 6) {
            g.setCell(c, bottom, 2)
            g.setCell(c, bottom - 1, 2)
            g.setCell(c, bottom - 2, 4)
        }
        g.resolve()
        assertTrue("expected a chain, got ${g.lastChain}", g.lastChain >= 2)
    }

    @Test
    fun movementStaysInsideTheWell() {
        val g = game()
        repeat(20) { g.moveLeft() }
        assertEquals(0, g.pieceX)
        repeat(20) { g.moveRight() }
        assertEquals(g.columns, g.pieceX + g.piece.maxOf { it.dx } + 1)
    }

    @Test
    fun stackingToTheTopEndsTheGame() {
        val g = game()
        var drops = 0
        while (!g.isGameOver && drops < 500) {
            g.hardDrop(); drops++
        }
        assertTrue(g.isGameOver)
    }

    @Test
    fun pieceFallsOverTimeAndPauseStopsIt() {
        val g = game()
        val y = g.pieceY
        g.update(g.fallInterval + 0.01f)
        assertEquals(y + 1, g.pieceY)
        g.paused = true
        g.update(5f)
        assertEquals(y + 1, g.pieceY)
    }

    @Test
    fun saveRoundTrip() {
        val g = game()
        repeat(5) { g.moveLeft(); g.hardDrop() }
        val copy = CascadeState(Random(1))
        assertTrue(copy.loadFromString(g.saveToString()))
        assertEquals(g.score, copy.score)
        assertEquals(g.piece, copy.piece)
        assertEquals(g.next, copy.next)
        for (r in 0 until g.rows) for (c in 0 until g.columns) assertEquals(g[c, r], copy[c, r])
        assertFalse(copy.isGameOver)
    }
}
