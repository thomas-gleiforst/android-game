package com.thomasgleiforst.androidgame.merge

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class MergeBoardTest {

    private fun board() = MergeBoard(columns = 3, rows = 3, random = Random(1))

    @Test
    fun tileFallsToBottom() {
        val b = board()
        b.next = 2
        assertTrue(b.drop(1))
        assertEquals(2, b[1, 0])
    }

    @Test
    fun equalTilesMerge() {
        val b = board()
        b[0, 0] = 4
        b.next = 4
        b.drop(0)
        assertEquals(8, b[0, 0])
        assertEquals(0, b[0, 1])
        assertEquals(8, b.score)
    }

    @Test
    fun mergesChainAfterGravity() {
        val b = board()
        b[0, 0] = 4
        b[1, 0] = 2
        b.next = 2
        b.drop(1)
        // 2 lands on 2 -> 4 falls to the bottom, then merges with the 4 beside it.
        assertEquals(8, b[1, 0])
        assertEquals(0, b[0, 0])
        assertEquals(12, b.score)
        assertEquals(2, b.lastChain)
    }

    @Test
    fun moveRecordsEachStepOfAChain() {
        val b = board()
        b[0, 0] = 4
        b[1, 0] = 2
        b.next = 2
        b.drop(1)
        val move = b.lastMove!!
        assertEquals(MergeBoard.Cell(1, 1), move.landing)
        assertEquals(2, move.value)
        assertEquals(0, move.before[1, 1])
        assertEquals(2, move.steps.size)

        val first = move.steps[0]
        assertEquals(MergeBoard.Cell(1, 1), first.target)
        assertEquals(listOf(MergeBoard.Cell(1, 0)), first.absorbed)
        assertEquals(2, first.before[1, 1])
        assertEquals(4, first.result)
        assertEquals(mapOf(MergeBoard.Cell(1, 1) to MergeBoard.Cell(1, 0)), first.falls)

        val second = move.steps[1]
        assertEquals(4, second.value)
        assertEquals(8, second.result)
        assertEquals(4, second.before[1, 0])
        assertEquals(12, move.points)
    }

    @Test
    fun fallenTileJoinsEveryMatchingNeighbour() {
        // The dropped 16 merges right into a 32 at (0, 1). The 32 at (1, 2) then falls to
        // (1, 1), which touches that 32 on its left and another 32 below. It should take both.
        val b = board()
        b[0, 0] = 8
        b[1, 0] = 32
        b[1, 1] = 16
        b[1, 2] = 32
        b.next = 16
        b.drop(0)
        assertEquals(128, b[1, 0])
        assertEquals(0, b[0, 1])
        assertEquals(8, b[0, 0])
        assertEquals(3, b.lastMove!!.steps[1].count)
    }

    @Test
    fun absorbingSeveralNeighboursMultiplies() {
        val b = board()
        b[0, 0] = 2
        b[2, 0] = 2
        b.next = 2
        b.drop(1)
        assertEquals(8, b[1, 0])
        assertEquals(0, b[0, 0])
        assertEquals(0, b[2, 0])
    }

    @Test
    fun fullColumnRejectsDropAndFullBoardEndsGame() {
        val b = board()
        var v = 2
        for (row in 0 until 3) for (col in 0 until 3) {
            b[col, row] = v; v *= 2
        }
        assertFalse(b.drop(0))
        val b2 = board()
        v = 2
        for (row in 0 until 3) for (col in 0 until 3) {
            if (row == 2 && col == 2) continue
            b2[col, row] = v; v *= 2
        }
        b2.next = 2
        b2.drop(2)
        assertTrue(b2.isGameOver)
    }

    @Test
    fun saveRoundTrip() {
        val b = board()
        b[0, 0] = 8
        b[1, 0] = 2
        b.next = 4
        b.drop(2)
        val copy = board()
        assertTrue(copy.loadFromString(b.saveToString()))
        for (r in 0 until 3) for (c in 0 until 3) assertEquals(b[c, r], copy[c, r])
        assertEquals(b.score, copy.score)
        assertEquals(b.next, copy.next)
        assertTrue(copy.hasProgress)
    }
}
