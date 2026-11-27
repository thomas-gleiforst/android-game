package com.thomasgleiforst.androidgame.dodge

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class DodgeStateTest {

    private fun newGame() = DodgeState(Random(42)).apply { resize(1000f, 2000f) }

    @Test
    fun playerStartsCentred() {
        assertEquals(500f, newGame().playerX)
    }

    @Test
    fun playerIsClampedToScreen() {
        val game = newGame()
        game.movePlayerTo(-500f)
        assertEquals(game.playerSize / 2f, game.playerX)
        game.movePlayerTo(5000f)
        assertEquals(1000f - game.playerSize / 2f, game.playerX)
    }

    @Test
    fun scoreGrowsWithTime() {
        val game = newGame()
        game.movePlayerTo(0f)
        game.obstacles.clear()
        game.update(0.5f)
        assertEquals(0.5f, game.score, 0.0001f)
    }

    @Test
    fun hittingObstacleEndsGameAndResetRestarts() {
        val game = newGame()
        game.addObstacle(DodgeState.Obstacle(game.playerX, game.playerY, 50f, 0f))
        game.update(0.01f)
        assertTrue(game.isGameOver)

        game.reset()
        assertFalse(game.isGameOver)
        assertTrue(game.obstacles.isEmpty())
        assertEquals(0f, game.score)
    }

    @Test
    fun saveRoundTripAndPause() {
        val game = newGame()
        game.update(1f)
        game.paused = true
        val before = game.score
        game.update(1f)
        assertEquals(before, game.score)

        val copy = DodgeState(Random(1))
        copy.load(com.thomasgleiforst.androidgame.common.SaveReader(game.saveToString()))
        assertEquals(game.score, copy.score)
        assertEquals(game.playerX, copy.playerX)
        assertEquals(game.obstacles, copy.obstacles)
    }

    @Test
    fun corruptSaveStartsFresh() {
        val game = newGame()
        assertFalse(game.loadFromString("garbage"))
        assertEquals(0f, game.score)
    }
}
