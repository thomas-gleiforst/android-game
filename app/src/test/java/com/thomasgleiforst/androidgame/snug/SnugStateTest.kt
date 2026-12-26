package com.thomasgleiforst.androidgame.snug

import com.thomasgleiforst.androidgame.common.SaveWriter
import com.thomasgleiforst.androidgame.snug.SnugState.Companion.SIZE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class SnugStateTest {
    private val single = SnugState.Piece(0, 0)
    private val bar3 = SnugState.Piece(2, 0)
    private val square = SnugState.Piece(5, 0)

    /**
     * A game with a drawn board ('#' filled, '*' filled with a gem) and a given tray, built
     * through the save format.
     */
    private fun game(vararg rows: String, tray: List<SnugState.Piece?>, spins: Int = 1, combo: Int = 0, comboLeft: Int = 0, score: Int = 10): SnugState {
        val out = SaveWriter().int(1).int(score).int(spins).int(combo).int(comboLeft).int(1)
        for (r in 0 until SIZE) for (c in 0 until SIZE) {
            out.int(when (rows.getOrNull(r)?.getOrNull(c)) { '#' -> 2; '*' -> 3; else -> 0 })
        }
        for (i in 0 until 3) tray.getOrNull(i).let { p ->
            if (p == null) out.int(-1) else out.int(p.shape).int(p.dealt).int(p.turns).int(p.gem)
        }
        return SnugState(Random(1)).also { assertTrue(it.loadFromString(out.toString())) }
    }

    @Test
    fun `a full row clears and scores`() {
        val g = game("#####...", "#", tray = listOf(bar3, square))
        assertTrue(g.place(0, 5, 0))
        assertEquals(10 + 3 + 100, g.score)
        assertEquals(1, g.lastClear!!.lines)
        assertTrue((0 until SIZE).all { g[it, 0] == 0 })
        assertEquals(1, g[0, 1])
    }

    @Test
    fun `a row and a column clear together for more`() {
        val g = game("#######.", *Array(7) { ".......#" }, "", tray = listOf(single, square))
        assertEquals(15, g.wouldClear(single, 7, 0).size)
        assertTrue(g.place(0, 7, 0))
        val clear = g.lastClear!!
        assertEquals(2, clear.lines)
        assertTrue(clear.emptied)
        assertEquals(300 + SnugState.EMPTY_POINTS, clear.points)
    }

    @Test
    fun `pieces can't overlap or hang off the board`() {
        val g = game("#", tray = listOf(square))
        assertFalse(g.place(0, 0, 0))
        assertFalse(g.place(0, 7, 3))
        assertFalse(g.place(0, -1, 3))
        assertTrue(g.place(0, 1, 0))
        assertFalse("already placed", g.tray[0] == square && g.place(1, 1, 0))
    }

    @Test
    fun `a combo multiplies clears and runs out after three dry pieces`() {
        val g = game("#######.", "#######.", "", "#", tray = listOf(single, single, single))
        g.place(0, 7, 0)
        assertEquals(1, g.combo)
        g.place(1, 7, 1)
        assertEquals(2, g.combo)
        assertEquals(200, g.lastClear!!.points)

        val dry = game("#", tray = listOf(single, single, single), combo = 4, comboLeft = 3)
        dry.place(0, 2, 2); dry.place(1, 4, 4)
        assertEquals(4, dry.combo)
        dry.place(2, 6, 6)
        assertEquals(0, dry.combo)
    }

    @Test
    fun `turning is free to try and costs a spin when placed`() {
        val g = game("#", tray = listOf(bar3, bar3, square), spins = 1)
        assertFalse("squares don't turn", g.turn(2))
        assertTrue(g.turn(0))
        assertFalse("the only spin is spoken for", g.turn(1))
        assertTrue(g.turn(0))
        assertFalse("back as dealt", g.tray[0]!!.turned)
        assertEquals(1, g.freeSpins)
        assertTrue(g.turn(0))
        assertEquals(3, g.tray[0]!!.height)
        assertEquals(1, g.spins)
        g.place(0, 3, 3)
        assertEquals(0, g.spins)
        g.place(1, 3, 0)
        assertEquals(0, g.spins)
    }

    @Test
    fun `clearing a gem earns a spin, or points when full`() {
        val g = game("###*###.", "#", tray = listOf(single, square), spins = 1)
        g.place(0, 7, 0)
        assertEquals(2, g.spins)
        assertEquals(1, g.lastClear!!.spinsEarned)
        assertFalse(g.hasGem(3, 0))

        val full = game("###*###.", "#", tray = listOf(single, square), spins = SnugState.MAX_SPINS)
        full.place(0, 7, 0)
        assertEquals(SnugState.MAX_SPINS, full.spins)
        assertEquals(100 + SnugState.SPARE_GEM_POINTS, full.lastClear!!.points)
    }

    @Test
    fun `the gem stays on its block as the piece turns`() {
        val piece = SnugState.Piece(9, 0, gem = 0) // The big corner: the gem is at the end of an arm.
        assertEquals(SnugState.Cell(0, 0), piece.cells[0])
        assertEquals(SnugState.Cell(2, 0), piece.turn().cells[0])
        assertEquals(piece, piece.turn().turn().turn().turn())
    }

    @Test
    fun `it's over when nothing fits, but not while a spin could help`() {
        // A checkerboard, so no two empty cells touch, with one block taken out to leave an upright gap of three.
        val column = Array(SIZE) { r -> String(CharArray(SIZE) { c -> if ((r + c) % 2 == 0 || r == 2 && c != 2 && c < 5) '#' else '.' }) }
        column[1] = ".#.#.#.#".replaceRange(2, 3, ".")
        column[2] = "##.##.#."
        column[3] = ".#.#.#.#"
        assertFalse(game(*column, tray = listOf(bar3), spins = 1).isGameOver)
        assertTrue(game(*column, tray = listOf(bar3), spins = 0).isGameOver)
    }

    @Test
    fun `every deal can be placed in full`() {
        repeat(20) { seed ->
            val g = SnugState(Random(seed))
            val rnd = Random(seed + 100)
            while (!g.isGameOver) {
                if (g.tray.all { it != null }) assertTrue(SnugState.allFit(g.filled, g.tray.map { it!! }))
                // Anywhere it fits, so boards get messy.
                val moves = g.tray.flatMapIndexed { i, p ->
                    if (p == null) emptyList() else (0 until SIZE * SIZE).filter { g.canPlace(p, it % SIZE, it / SIZE) }.map { i to it }
                }
                if (moves.isEmpty()) { // Only a turned piece fits.
                    val slot = (0 until 3).first { g.canPlaceAnywhere(it) }
                    assertTrue(g.turn(slot))
                    continue
                }
                val (slot, at) = moves.random(rnd)
                assertTrue(g.place(slot, at % SIZE, at / SIZE))
            }
        }
    }

    @Test
    fun `a save restores the exact game`() {
        val g = SnugState(Random(5))
        val rnd = Random(9)
        repeat(7) {
            val slot = g.tray.indices.filter { g.tray[it] != null }.random(rnd)
            val at = (0 until SIZE * SIZE).first { g.canPlace(g.tray[slot]!!, it % SIZE, it / SIZE) }
            g.place(slot, at % SIZE, at / SIZE)
        }
        g.tray.indices.firstOrNull { g.tray[it]?.canTurn == true }?.let { g.turn(it) }
        val copy = SnugState(Random(0))
        assertTrue(copy.loadFromString(g.saveToString()))
        assertEquals(g.saveToString(), copy.saveToString())
        assertEquals(g.tray, copy.tray)
        assertEquals(g.filled, copy.filled)
    }

    @Test
    fun `a broken save starts a fresh game`() {
        val g = SnugState(Random(5))
        assertFalse(g.loadFromString("1 50 1 0"))
        assertEquals(0, g.score)
        assertNull(g.lastClear)
        assertFalse(g.hasProgress)
        assertTrue(g.tray.all { it != null })
    }
}
