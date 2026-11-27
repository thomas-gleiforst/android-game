package com.thomasgleiforst.androidgame.dodge

import com.thomasgleiforst.androidgame.common.SavableGame
import com.thomasgleiforst.androidgame.common.SaveReader
import com.thomasgleiforst.androidgame.common.SaveWriter
import kotlin.random.Random

/**
 * Pure game logic, independent of Android and Compose so it can be unit tested.
 *
 * Coordinates are in pixels of the play area. The player sits near the bottom and
 * moves horizontally; obstacles fall from the top. Touching one ends the run.
 */
class DodgeState(private val random: Random = Random.Default) : SavableGame {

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
    override var isGameOver = false
        private set
    override var paused = false
    override val hasProgress get() = score > 0f

    private var spawnTimer = 0f

    fun resize(newWidth: Float, newHeight: Float) {
        if (newWidth == width && newHeight == height) return
        if (width > 0f && height > 0f) {
            // Screen size changed (e.g. rotation or a restored save): scale the world to fit.
            val sx = newWidth / width
            val sy = newHeight / height
            playerX *= sx
            obstacles.replaceAll { it.copy(x = it.x * sx, y = it.y * sy, size = it.size * sx, speed = it.speed * sy) }
            width = newWidth
            height = newHeight
        } else {
            width = newWidth
            height = newHeight
            reset()
        }
    }

    override fun reset() {
        paused = false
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
        if (isGameOver || paused || width <= 0f) return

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

    override fun save(out: SaveWriter) {
        out.int(SAVE_VERSION).float(width).float(height).float(playerX).float(score).float(spawnTimer)
        out.int(obstacles.size)
        obstacles.forEach { out.float(it.x).float(it.y).float(it.size).float(it.speed) }
    }

    override fun load(input: SaveReader) {
        check(input.int() == SAVE_VERSION)
        width = input.float(); height = input.float()
        playerX = input.float(); score = input.float(); spawnTimer = input.float()
        obstacles.clear()
        repeat(input.int()) { obstacles += Obstacle(input.float(), input.float(), input.float(), input.float()) }
        isGameOver = false
    }

    /** Test hook: place an obstacle directly. */
    internal fun addObstacle(obstacle: Obstacle) {
        obstacles += obstacle
    }

    private companion object {
        const val SAVE_VERSION = 1
    }
}
