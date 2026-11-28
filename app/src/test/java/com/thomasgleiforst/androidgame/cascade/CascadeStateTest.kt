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
    fun piecesAreConnectedShapesOfFourOrFive() {
        val g = game()
        repeat(200) {
            val p = g.next
            assertTrue(p.size in 4..5)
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
    fun overhangKeepsItsHoleAfterARowClears() {
        val g = game()
        val bottom = g.rows - 1
        fillRow(g, bottom, except = setOf(0)) // a hole at the bottom left
        fillRow(g, bottom - 1)                // a full row that will clear
        // A flat piece lying on top, reaching over the hole's column.
        g.setCell(0, bottom - 2, 2, id = 500)
        g.setCell(1, bottom - 2, 2, id = 500)
        g.setCell(2, bottom - 2, 4, id = 500)
        g.resolve()
        assertEquals(g.columns, g.blocksCleared)
        // The piece came down one row as a whole and now bridges the hole, which stays open.
        assertEquals(2, g[0, bottom - 1])
        assertEquals(4, g[2, bottom - 1])
        assertEquals(0, g[0, bottom])
        assertTrue(g.linked(0, bottom - 1, 1, 0))
    }

    @Test
    fun pieceStillRestingOnTheStackDoesNotFall() {
        val g = game()
        val bottom = g.rows - 1
        fillRow(g, bottom)
        // A tall pillar at column 7 (alternating colours, all loose).
        for (r in bottom - 4 until bottom) g.setCell(7, r, 1 + r % 2 * 2)
        // A piece hooked onto the top of the pillar, hanging out to the left in mid-air.
        g.setCell(7, bottom - 5, 2, id = 700)
        g.setCell(6, bottom - 5, 2, id = 700)
        g.setCell(5, bottom - 5, 4, id = 700)
        g.resolve() // the bottom row clears; the pillar and the hooked piece drop together by one
        assertEquals(2, g[6, bottom - 4])
        assertEquals(0, g[6, bottom])
        assertEquals(0, g[5, bottom])
    }

    @Test
    fun splitPieceHalvesFallSeparately() {
        val g = game()
        val bottom = g.rows - 1
        // A vertical piece crossing a full row: the part above the row falls once the row clears.
        fillRow(g, bottom - 1, except = setOf(3))
        g.setCell(3, bottom - 2, 2, id = 900)
        g.setCell(3, bottom - 1, 4, id = 900)
        g.resolve()
        assertEquals(2, g[3, bottom])
    }

    @Test
    fun oldSavesStillLoad() {
        val g = game()
        val v2 = g.saveToString().split(' ')
        // Version 1 had no ids after the grid.
        val gridEnd = v2.size - 1 - g.rows * g.columns
        val v1 = (listOf("1") + v2.subList(1, gridEnd)).joinToString(" ")
        val copy = CascadeState(Random(1))
        assertTrue(copy.loadFromString(v1))
        assertEquals(g.piece, copy.piece)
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
