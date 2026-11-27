package com.thomasgleiforst.androidgame.towers

import com.thomasgleiforst.androidgame.common.SavableGame
import com.thomasgleiforst.androidgame.common.SaveReader
import com.thomasgleiforst.androidgame.common.SaveWriter
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Mini tower defense. Positions are in grid cells (a cell centre is col + 0.5, row + 0.5).
 * Enemies walk a fixed path; towers shoot homing bullets at the enemy furthest along.
 */
class TowersState : SavableGame {

    data class Cell(val col: Int, val row: Int)

    class Enemy(val maxHp: Float, val speed: Float, val reward: Int, val big: Boolean) {
        var hp = maxHp
        var distance = 0f
        var x = 0f
        var y = 0f
    }

    class Tower(val cell: Cell) {
        var level = 1
        var cooldown = 0f
        val range get() = 1.8f + 0.35f * level
        val damage get() = level.toFloat()
        val fireInterval get() = 0.7f * 0.85f.pow(level - 1)
    }

    class Bullet(var x: Float, var y: Float, val target: Enemy, val damage: Float)

    val columns = 7
    val rows = 11

    /** Path corners in cell-centre coordinates; starts above the grid and exits below. */
    val waypoints = listOf(
        1.5f to -1f, 1.5f to 2.5f, 5.5f to 2.5f, 5.5f to 5.5f,
        1.5f to 5.5f, 1.5f to 8.5f, 5.5f to 8.5f, 5.5f to 12f,
    )
    private val segmentLengths = waypoints.zipWithNext { a, b -> hypot(b.first - a.first, b.second - a.second) }
    private val pathLength = segmentLengths.sum()
    val pathCells: Set<Cell> = buildPathCells()

    val enemies = mutableListOf<Enemy>()
    val towers = mutableMapOf<Cell, Tower>()
    val bullets = mutableListOf<Bullet>()

    var gold = 0
        private set
    var lives = 0
        private set
    /** Waves started so far. */
    var wave = 0
        private set
    override var isGameOver = false
        private set
    override var paused = false
    override val hasProgress get() = wave > 0 || towers.isNotEmpty()
    /** Seconds until the next wave starts, or 0 while one is running. */
    var countdown = 0f
        private set
    var message = ""
        private set
    private var messageTime = 0f

    private var toSpawn = 0
    private var spawnTimer = 0f

    init {
        reset()
    }

    override fun reset() {
        paused = false
        enemies.clear(); towers.clear(); bullets.clear()
        gold = START_GOLD
        lives = START_LIVES
        wave = 0
        isGameOver = false
        countdown = 5f
        toSpawn = 0
        message = "Tap grass to build ($BUILD_COST gold)"
        messageTime = 4f
    }

    fun buildCost() = BUILD_COST
    fun upgradeCost(tower: Tower) = UPGRADE_BASE * tower.level

    /** Builds on empty grass or upgrades an existing tower. */
    fun tap(cell: Cell) {
        if (isGameOver) return
        if (cell.col !in 0 until columns || cell.row !in 0 until rows || cell in pathCells) return
        val tower = towers[cell]
        when {
            tower == null && gold >= BUILD_COST -> {
                gold -= BUILD_COST
                towers[cell] = Tower(cell)
            }
            tower == null -> say("Need $BUILD_COST gold")
            tower.level >= MAX_LEVEL -> say("Tower is maxed out")
            gold >= upgradeCost(tower) -> {
                gold -= upgradeCost(tower)
                tower.level++
            }
            else -> say("Upgrade costs ${upgradeCost(tower)} gold")
        }
    }

    fun update(dt: Float) {
        if (isGameOver || paused) return
        if (messageTime > 0f) {
            messageTime -= dt
            if (messageTime <= 0f) message = ""
        }

        if (toSpawn == 0 && enemies.isEmpty()) {
            countdown -= dt
            if (countdown <= 0f) startWave()
        } else {
            countdown = 0f
        }

        if (toSpawn > 0) {
            spawnTimer -= dt
            if (spawnTimer <= 0f) {
                spawnTimer = SPAWN_INTERVAL
                val big = wave % 5 == 0 && toSpawn <= 3
                enemies += Enemy(
                    maxHp = 3f * 1.18f.pow(wave) * (if (big) 3f else 1f),
                    speed = (1.2f + wave * 0.04f) * (if (big) 0.6f else 1f),
                    reward = (5 + wave / 2) * (if (big) 5 else 1),
                    big = big,
                ).also { place(it) }
                toSpawn--
            }
        }

        val walking = enemies.iterator()
        while (walking.hasNext()) {
            val e = walking.next()
            e.distance += e.speed * dt
            if (e.distance >= pathLength) {
                walking.remove()
                lives = max(0, lives - if (e.big) 5 else 1)
                if (lives == 0) isGameOver = true
            } else {
                place(e)
            }
        }

        for (t in towers.values) {
            t.cooldown -= dt
            if (t.cooldown > 0f) continue
            val cx = t.cell.col + 0.5f
            val cy = t.cell.row + 0.5f
            val target = enemies
                .filter { hypot(it.x - cx, it.y - cy) <= t.range }
                .maxByOrNull { it.distance } ?: continue
            bullets += Bullet(cx, cy, target, t.damage)
            t.cooldown = t.fireInterval
        }

        val flying = bullets.iterator()
        while (flying.hasNext()) {
            val b = flying.next()
            if (b.target !in enemies) {
                flying.remove(); continue
            }
            val dx = b.target.x - b.x
            val dy = b.target.y - b.y
            val d = hypot(dx, dy)
            val stepLen = BULLET_SPEED * dt
            if (d <= stepLen) {
                flying.remove()
                b.target.hp -= b.damage
                if (b.target.hp <= 0f) {
                    enemies.remove(b.target)
                    gold += b.target.reward
                }
            } else {
                b.x += dx / d * stepLen
                b.y += dy / d * stepLen
            }
        }
    }

    override fun save(out: SaveWriter) {
        out.int(SAVE_VERSION).int(gold).int(lives).int(wave).float(countdown).int(toSpawn).float(spawnTimer)
        out.int(towers.size)
        towers.values.forEach { out.int(it.cell.col).int(it.cell.row).int(it.level).float(it.cooldown) }
        out.int(enemies.size)
        enemies.forEach { out.float(it.maxHp).float(it.speed).int(it.reward).bool(it.big).float(it.hp).float(it.distance) }
        // Bullets in flight are dropped; it's a fraction of a second of shooting.
    }

    override fun load(input: SaveReader) {
        check(input.int() == SAVE_VERSION)
        gold = input.int(); lives = input.int(); wave = input.int()
        countdown = input.float(); toSpawn = input.int(); spawnTimer = input.float()
        towers.clear()
        repeat(input.int()) {
            val t = Tower(Cell(input.int(), input.int()))
            t.level = input.int()
            t.cooldown = input.float()
            towers[t.cell] = t
        }
        enemies.clear()
        repeat(input.int()) {
            val e = Enemy(input.float(), input.float(), input.int(), input.bool())
            e.hp = input.float()
            e.distance = input.float()
            place(e)
            enemies += e
        }
        bullets.clear()
        isGameOver = lives <= 0
        message = ""
        messageTime = 0f
    }

    private fun startWave() {
        wave++
        toSpawn = 5 + wave * 2
        spawnTimer = 0f
        countdown = 0f
        if (wave > 1) gold += 15 + wave * 3
    }

    private fun say(text: String) {
        message = text
        messageTime = 2f
    }

    /** Sets the enemy's x/y from its distance along the path. */
    private fun place(e: Enemy) {
        var remaining = e.distance
        for (i in segmentLengths.indices) {
            val len = segmentLengths[i]
            if (remaining <= len || i == segmentLengths.lastIndex) {
                val t = min(1f, remaining / len)
                val (ax, ay) = waypoints[i]
                val (bx, by) = waypoints[i + 1]
                e.x = ax + (bx - ax) * t
                e.y = ay + (by - ay) * t
                return
            }
            remaining -= len
        }
    }

    private fun buildPathCells(): Set<Cell> {
        val result = mutableSetOf<Cell>()
        for ((a, b) in waypoints.zipWithNext()) {
            val steps = (hypot(b.first - a.first, b.second - a.second) * 4).toInt()
            for (s in 0..steps) {
                val t = s / steps.toFloat()
                val x = a.first + (b.first - a.first) * t
                val y = a.second + (b.second - a.second) * t
                if (y >= 0f && y < rows) result += Cell(x.toInt(), y.toInt())
            }
        }
        return result
    }

    companion object {
        private const val SAVE_VERSION = 1
        const val START_GOLD = 100
        const val START_LIVES = 20
        const val BUILD_COST = 40
        const val UPGRADE_BASE = 40
        const val MAX_LEVEL = 4
        private const val SPAWN_INTERVAL = 0.8f
        private const val BULLET_SPEED = 9f
    }
}
