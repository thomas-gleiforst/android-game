package com.thomasgleiforst.androidgame.overflow

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class OverflowStateTest {

    /** A game with empty tubes, so each test sets up exactly what it needs. */
    private fun emptyGame() = OverflowState(Random(7)).apply { tubes.forEach { it.clear() } }

    private fun OverflowState.fill(tube: Int, vararg colors: Int) {
        tubes[tube].clear(); tubes[tube].addAll(colors.toList())
    }

    /** Runs until the pending drip lands. */
    private fun OverflowState.landDrip() {
        val before = clears + tubes.sumOf { it.size } + lives
        repeat(1000) {
            update(0.05f)
            if (clears + tubes.sumOf { it.size } + lives != before || isGameOver) return
        }
    }

    @Test
    fun startsWithSomeBlobsAndNoDripsUntilFirstTap() {
        val game = OverflowState(Random(1))
        assertEquals(OverflowState.START_COLORS + 2, game.tubes.size)
        assertEquals(OverflowState.START_COLORS * 2, game.tubes.sumOf { it.size })
        assertTrue(game.tubes.all { it.size <= 2 })
        repeat(200) { game.update(0.1f) }
        assertEquals(OverflowState.START_COLORS * 2, game.tubes.sumOf { it.size })
        assertFalse(game.hasProgress)
    }

    @Test
    fun poursTopRunOntoAnyColour() {
        val game = emptyGame()
        game.fill(0, 1, 2, 2)
        game.fill(1, 2)
        game.fill(2, 3, 3, 3)
        assertEquals(1, game.pourAmount(0, 2)) // a different colour is fine, as far as there's room
        assertEquals(2, game.pourAmount(0, 1))
        game.tap(0); game.tap(1)
        game.finishPours()
        assertEquals(listOf(1), game.tubes[0])
        assertEquals(listOf(2, 2, 2), game.tubes[1])
        assertEquals(-1, game.selected)
    }

    @Test
    fun pourStopsWhenTubeIsFull() {
        val game = emptyGame()
        game.fill(0, 0, 0, 0)
        game.fill(1, 1, 0, 0)
        assertEquals(1, game.pourAmount(1, 0))
    }

    @Test
    fun fullTubeOfOneColourClearsForPoints() {
        val game = emptyGame()
        game.fill(0, 3, 3, 3)
        game.fill(1, 3)
        game.tap(1); game.tap(0)
        game.finishPours()
        assertTrue(game.tubes[0].isEmpty())
        assertEquals(1, game.clears)
        assertEquals(10, game.score)
    }

    @Test
    fun quickClearsBuildACombo() {
        val game = emptyGame()
        game.fill(0, 1, 1, 1); game.fill(1, 1)
        game.fill(2, 2, 2, 2); game.fill(3, 2)
        game.tap(1); game.tap(0)
        game.tap(3); game.tap(2) // two pours at once, on different tubes
        game.finishPours()
        assertEquals(2, game.combo)
        assertEquals(10 + 20, game.score)
    }

    @Test
    fun pourTakesLongerForMoreAndLocksBothTubes() {
        val game = emptyGame()
        game.fill(0, 1, 2, 2, 2)
        game.fill(2, 3)
        game.tap(0); game.tap(1)
        assertTrue(game.isBusy(0) && game.isBusy(1))
        assertEquals(0, game.pourAmount(2, 1)) // target is busy
        game.tap(2); game.tap(0) // source is busy: nothing happens to it
        assertEquals(listOf(1, 2, 2, 2), game.tubes[0])
        game.aimDrip(4, 0)
        game.update(game.pourTime(2) + 0.01f)
        assertEquals(2, game.tubes[1].size)
        assertTrue(game.isBusy(1))
        game.update(OverflowState.POUR_PER_BLOB)
        assertEquals(listOf(2, 2, 2), game.tubes[1])
        assertEquals(listOf(1), game.tubes[0])
        assertFalse(game.isBusy(1)) // the target is free straight away
        assertTrue(game.isBusy(0)) // the source is still tipping back
        game.update(OverflowState.RETURN_TIME + 0.01f)
        assertFalse(game.isBusy(0))
    }

    @Test
    fun dripOnTheSourceStopsThePour() {
        val game = emptyGame()
        game.fill(0, 2, 2, 2)
        game.fill(1, 2)
        game.tap(0); game.tap(1)
        game.aimDrip(0, 3)
        game.dripNow()
        game.landDrip() // lands on the source before the pour moves anything
        game.finishPours()
        assertEquals(listOf(2), game.tubes[1])
        assertEquals(listOf(2, 2, 2, 3), game.tubes[0])
    }

    @Test
    fun aNewRowWaitsUntilEveryRowIsFull() {
        val game = emptyGame()
        fun levelUp() = repeat(OverflowState.CLEARS_PER_LEVEL) {
            game.fill(0, 0, 0, 0); game.fill(1, 0)
            game.tap(1); game.tap(0)
            game.finishPours()
        }
        repeat(2 * OverflowState.LEVELS_PER_ROW - 2) { levelUp() }
        assertEquals(2 * OverflowState.LEVELS_PER_ROW - 1, game.level)
        assertEquals(OverflowState.MAX_ROW_TUBES, game.tubesInRow(1).size)
        // As if from an older save: the second row is one tube short.
        val moved = game.tubesInRow(1).first { it != game.nozzles[1].tube }
        game.rowOf[moved] = 0
        levelUp()
        assertEquals(2, game.rows)
        assertFalse(game.newRowThisLevel)
        assertEquals(OverflowState.MAX_ROW_TUBES, game.tubesInRow(1).size)
        // Once full, the next row level brings the row.
        repeat(OverflowState.LEVELS_PER_ROW) { levelUp() }
        assertEquals(3, game.rows)
        assertTrue(game.newRowThisLevel)
    }

    @Test
    fun rowsStopAtTheMaximumAndAllGrowToFull() {
        val game = emptyGame()
        repeat(OverflowState.CLEARS_PER_LEVEL * (6 * OverflowState.LEVELS_PER_ROW - 1)) {
            game.fill(0, 0, 0, 0); game.fill(1, 0)
            game.tap(1); game.tap(0)
            game.finishPours()
        }
        assertEquals(6 * OverflowState.LEVELS_PER_ROW, game.level)
        assertEquals(OverflowState.MAX_ROWS, game.rows)
        assertFalse(game.newRowThisLevel)
        repeat(OverflowState.MAX_ROWS) { assertEquals(OverflowState.MAX_ROW_TUBES, game.tubesInRow(it).size) }
    }

    @Test
    fun laterRowsGrowUntilTheyMatchTheFirst() {
        val game = emptyGame()
        repeat(OverflowState.CLEARS_PER_LEVEL * (2 * OverflowState.LEVELS_PER_ROW - 1)) {
            game.fill(0, 0, 0, 0); game.fill(1, 0)
            game.tap(1); game.tap(0)
            game.finishPours()
        }
        assertEquals(2 * OverflowState.LEVELS_PER_ROW, game.level)
        assertEquals(3, game.rows)
        assertEquals(OverflowState.MAX_ROW_TUBES, game.tubesInRow(0).size)
        assertEquals(OverflowState.MAX_ROW_TUBES, game.tubesInRow(1).size)
        assertEquals(OverflowState.NEW_ROW_TUBES, game.tubesInRow(2).size)
        assertEquals(OverflowState.MAX_COLORS, game.colors)
    }

    @Test
    fun everyTenthLevelResetsThePaceAndAddsARowWithItsOwnPipe() {
        val game = emptyGame()
        val before = game.tubes.size
        repeat(OverflowState.CLEARS_PER_LEVEL * (OverflowState.LEVELS_PER_ROW - 1)) {
            game.fill(0, 0, 0, 0); game.fill(1, 0)
            game.tap(1); game.tap(0)
            game.finishPours()
        }
        assertEquals(OverflowState.LEVELS_PER_ROW, game.level)
        assertEquals(2, game.rows)
        assertEquals(OverflowState.CALM_INTERVAL, game.interval, 0.001f)
        val newRow = game.tubesInRow(1)
        assertEquals(OverflowState.NEW_ROW_TUBES, newRow.size)
        assertEquals(before + (OverflowState.MAX_COLORS - OverflowState.START_COLORS) + OverflowState.NEW_ROW_TUBES, game.tubes.size)
        assertTrue(game.nozzles[1].tube in newRow)
        // New tubes arrive with a little in them.
        assertTrue(newRow.all { game.tubes[it].size == OverflowState.SPAWN_BLOBS })
        // Pouring between rows works.
        game.fill(0, 5)
        game.tap(0); game.tap(newRow[0])
        game.finishPours()
        assertEquals(OverflowState.SPAWN_BLOBS + 1, game.tubes[newRow[0]].size)
        assertEquals(5, game.tubes[newRow[0]].last())
        // Both pipes drip, each into its own row.
        val countBefore = game.tubes.sumOf { it.size }
        val rowBefore = game.tubesInRow(1).sumOf { game.tubes[it].size }
        repeat(100) { game.update(0.05f) }
        assertTrue(game.tubesInRow(1).sumOf { game.tubes[it].size } > rowBefore || game.lives < OverflowState.START_LIVES)
        assertTrue(game.tubes.sumOf { it.size } > countBefore)
    }

    @Test
    fun dripLandsInTargetTube() {
        val game = emptyGame()
        game.tap(0) // starts the game (empty tube, so nothing is picked up)
        game.aimDrip(2, 4)
        game.landDrip()
        assertEquals(listOf(4), game.tubes[2])
        assertTrue(game.nozzles[0].tube != 2)
    }

    @Test
    fun dripIntoFullTubeSpillsAndCostsALife() {
        val game = emptyGame()
        game.fill(1, 0, 1, 0, 1)
        game.tap(0)
        game.aimDrip(1, 2)
        game.landDrip()
        assertEquals(OverflowState.START_LIVES - 1, game.lives)
        assertEquals(listOf(0, 1, 0, 1), game.tubes[1])
    }

    @Test
    fun losingAllLivesEndsTheGame() {
        val game = emptyGame()
        for (t in game.tubes.indices) game.fill(t, 0, 1, 0, 1)
        game.tap(0)
        repeat(OverflowState.START_LIVES) { game.landDrip() }
        assertTrue(game.isGameOver)
        game.reset()
        assertFalse(game.isGameOver)
        assertEquals(OverflowState.START_LIVES, game.lives)
    }

    @Test
    fun levelsSpeedUpAndAddColoursAndTubes() {
        val game = emptyGame()
        val tubesBefore = game.tubes.size
        repeat(OverflowState.CLEARS_PER_LEVEL * 2) {
            game.fill(0, 0, 0, 0); game.fill(1, 0)
            game.tap(1); game.tap(0)
            game.finishPours()
        }
        assertEquals(3, game.level)
        // Level 2 sped up; level 3 brought a colour instead.
        assertEquals(OverflowState.START_INTERVAL * OverflowState.FIRST_ROW_SPEEDUP, game.interval, 0.001f)
        assertEquals(OverflowState.START_COLORS + 1, game.colors)
        assertEquals(tubesBefore + 1, game.tubes.size)
    }

    @Test
    fun saveAndLoadRestoresTheBoard() {
        val game = OverflowState(Random(3))
        game.tap(0)
        repeat(50) { game.update(0.1f) }
        val saved = game.saveToString()
        val copy = OverflowState(Random(9))
        assertTrue(copy.loadFromString(saved))
        assertEquals(game.tubes, copy.tubes)
        assertEquals(game.nozzles, copy.nozzles)
        assertEquals(game.rowOf, copy.rowOf)
        assertEquals(game.score, copy.score)
        assertEquals(saved, copy.saveToString())
        assertFalse(OverflowState().loadFromString("garbage"))
    }

    /** A simple bot should survive a while, so the pace is playable. */
    @Test
    fun greedyBotSurvivesAMinute() {
        val game = OverflowState(Random(11))
        game.tap(0); game.tap(0)
        var t = 0f
        while (t < 60f && !game.isGameOver) {
            // Two moves a second, like a relaxed player.
            botMove(game)
            repeat(5) { game.update(0.1f) }
            t += 0.5f
        }
        assertFalse("bot lost at level ${game.level}", game.isGameOver)
    }

    @Test
    fun zenModeOnlyEndsWhenEveryTubeIsFullAndDoesNotSpeedUp() {
        val game = emptyGame()
        game.zen = true
        val last = game.tubes.lastIndex
        for (t in 0 until last) game.fill(t, 0, 1, 0, 1)
        game.tap(last)
        game.zen = false // can't switch once started
        assertTrue(game.zen)
        repeat(OverflowState.START_LIVES + 2) {
            game.aimDrip(it % last, 2)
            game.dripNow()
            repeat(10) { game.update(0.05f) }
        }
        assertFalse(game.isGameOver)
        assertEquals(OverflowState.START_LIVES, game.lives)
        // Fill the last tube too: the next spill ends it.
        game.fill(last, 0, 1, 0, 1)
        game.aimDrip(0, 2)
        game.dripNow()
        repeat(10) { game.update(0.05f) }
        assertTrue(game.isGameOver)
        game.reset()
        assertTrue(game.zen)
        for (t in game.tubes.indices) game.tubes[t].clear()
        repeat(OverflowState.CLEARS_PER_LEVEL * 2) {
            game.fill(0, 0, 0, 0); game.fill(1, 0)
            game.tap(1); game.tap(0)
            game.finishPours()
        }
        assertEquals(OverflowState.CALM_INTERVAL, game.interval, 0.001f)
        val copy = OverflowState()
        assertTrue(copy.loadFromString(game.saveToString()))
        assertTrue(copy.zen)
        assertEquals(OverflowState.CALM_INTERVAL, copy.interval, 0.001f)
        game.reset()
        assertTrue(game.zen) // the mode sticks for the next game
    }

    @Test
    fun switchingModeBeforeTheStartSwitchesThePace() {
        val game = OverflowState(Random(1))
        assertEquals(OverflowState.START_INTERVAL, game.nozzles[0].timer, 0.001f)
        game.zen = true
        assertEquals(OverflowState.CALM_INTERVAL, game.interval, 0.001f)
        assertEquals(OverflowState.CALM_INTERVAL, game.nozzles[0].timer, 0.001f)
        game.zen = false
        assertEquals(OverflowState.START_INTERVAL, game.interval, 0.001f)
        assertEquals(OverflowState.START_INTERVAL, game.nozzles[0].timer, 0.001f)
    }

    private fun botMove(game: OverflowState) {
        val n = game.tubes.size
        val moves = (0 until n).flatMap { a -> (0 until n).map { b -> a to b } }.filter { (a, b) -> game.pourAmount(a, b) > 0 }
        fun value(a: Int, b: Int): Int {
            var v = 0
            val dst = game.tubes[b]
            if (dst.isNotEmpty()) v += if (dst.last() == game.tubes[a].last()) 10 else -15 // same colour, not a mix
            if (game.tubes[a].all { it == game.tubes[a].last() }) v -= 8 // don't split a pure tube
            if (game.nozzles.any { it.tube == a } && game.isFull(a)) v += 30 // make room under the spout
            if (game.nozzles.any { it.tube == b } && game.tubes[b].size + game.pourAmount(a, b) >= OverflowState.CAPACITY) v -= 20
            return v
        }
        val best = moves.maxByOrNull { (a, b) -> value(a, b) } ?: return
        if (value(best.first, best.second) > 0) game.pour(best.first, best.second)
    }
}
