package com.thomasgleiforst.androidgame.dodge

import kotlin.random.Random

/**
 * Pure game logic, independent of Android and Compose so it can be unit tested.
 *
 * Coordinates are in pixels of the play area. The player sits near the bottom and
 * moves horizontally; obstacles fall from the top. Touching one ends the run.
 */
class DodgeState(private val random: Random = Random.Default) {

    data class Obstacle(val x: Float, val y: Float, val size: Float, val speed: Float)

    var width = 0f
        private set
    var height = 0f
        private set

    var playerX = 0f
        private set
    val playerSize get() = width * 0.1f
    val playerY get() = height - playerSize * 2f

    val obstacles = mutableListOf<Obstacle>()

    var score = 0f
        private set
    var isGameOver = false
        private set

    private var spawnTimer = 0f

    fun resize(newWidth: Float, newHeight: Float) {
        if (newWidth == width && newHeight == height) return
        width = newWidth
        height = newHeight
        reset()
    }

    fun reset() {
        playerX = width / 2f
        obstacles.clear()
        score = 0f
        spawnTimer = 0f
        isGameOver = false
    }

    fun movePlayerTo(x: Float) {
        if (isGameOver) return
        playerX = x.coerceIn(playerSize / 2f, width - playerSize / 2f)
    }

    /** Advances the simulation by [dt] seconds. */
    fun update(dt: Float) {
        if (isGameOver || width <= 0f) return

        score += dt
        // Difficulty ramps up with time survived.
        val difficulty = 1f + score / 20f

        spawnTimer -= dt
        if (spawnTimer <= 0f) {
            spawnTimer = 0.8f / difficulty
            val size = width * (0.06f + random.nextFloat() * 0.08f)
            obstacles += Obstacle(
                x = size / 2f + random.nextFloat() * (width - size),
                y = -size,
                size = size,
                speed = height * (0.35f + random.nextFloat() * 0.25f) * difficulty,
            )
        }

        val iterator = obstacles.listIterator()
        while (iterator.hasNext()) {
            val o = iterator.next()
            val moved = o.copy(y = o.y + o.speed * dt)
            if (moved.y - moved.size / 2f > height) iterator.remove() else iterator.set(moved)
        }

        if (obstacles.any { collides(it) }) isGameOver = true
    }

    private fun collides(o: Obstacle): Boolean {
        val reach = (o.size + playerSize) / 2f
        return kotlin.math.abs(o.x - playerX) < reach && kotlin.math.abs(o.y - playerY) < reach
    }

    /** Test hook: place an obstacle directly. */
    internal fun addObstacle(obstacle: Obstacle) {
        obstacles += obstacle
    }
}
