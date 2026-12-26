package com.thomasgleiforst.androidgame.ricochet

import com.thomasgleiforst.androidgame.common.SavableGame
import com.thomasgleiforst.androidgame.common.SaveReader
import com.thomasgleiforst.androidgame.common.SaveWriter
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Aim, launch a stream of balls, and let them bounce through numbered bricks. A brick loses one
 * for each hit and breaks at zero. After each volley everything moves down a row; a brick that
 * reaches the balls' row ends the run.
 *
 * Distances are in cells: the field is [COLS] wide and [ROWS] tall, with y pointing down. Bricks
 * arrive in row 1 (row 0 stays open so balls can get behind them) and must not reach the last row.
 * The physics runs in fixed steps, so the same shot always plays out the same way.
 */
class RicochetState(private val random: Random = Random.Default) : SavableGame {

    /** What fills a cell. The wedges are half bricks, named after the corner their right angle is in. */
    enum class Kind {
        BRICK, WEDGE_TL, WEDGE_TR, WEDGE_BL, WEDGE_BR, BOMB,
        /** Pickups: balls pass through these. */
        EXTRA_BALL, LASER_ROW, LASER_COLUMN, SPLIT;

        val isBrick get() = ordinal <= BOMB.ordinal
    }

    /** [hp] is the hits left on a brick, 0 for pickups. [used] pickups go away after the volley. */
    class Cell(val kind: Kind, var hp: Int = 0, val maxHp: Int = hp, var used: Boolean = false)

    class Ball(var x: Float, var y: Float, var vx: Float, var vy: Float) {
        /** The pickup this ball is passing through, so it counts once per pass, or -1. */
        var inside = -1
        /** Whether this ball has split, or came from a split. Each launched ball splits once. */
        var split = false
    }

    /** Something to show for a moment. [x], [y] is the middle of the cell it happened in. */
    class Effect(val kind: Type, val x: Float, val y: Float, val points: Int = 0, val color: Float = 0f) {
        enum class Type { BREAK, BLAST, LASER_ROW, LASER_COLUMN, BALL, CLEAR }
        var age = 0f
    }

    private val cells = arrayOfNulls<Cell>(COLS * ROWS)
    operator fun get(col: Int, row: Int): Cell? = cells[row * COLS + col]

    val balls = mutableListOf<Ball>()
    val effects = mutableListOf<Effect>()

    var score = 0
        private set
    /** Volleys so far, counting this one. New bricks take about this many hits. */
    var turn = 1
        private set
    /** Balls in each volley. */
    var ballCount = START_BALLS
        private set
    /** Extra balls picked up in this volley; they join the next one. */
    var gained = 0
        private set
    /** Where the next volley leaves from. */
    var launchX = COLS / 2f
        private set
    /** Where the first ball came back in this volley, or below 0 while none has. */
    var nextLaunchX = -1f
        private set
    /** Balls of this volley still waiting to leave. */
    var toLaunch = 0
        private set
    /** Bricks broken in this volley. Each one is worth more than the last. */
    var streak = 0
        private set
    var flying = false
        private set
    /** Seconds since this volley started. */
    var volleyTime = 0f
        private set
    /** How far above their cells bricks are drawn while they move down a row, 1 to 0. */
    var slide = 0f
        private set

    override var isGameOver = false
        private set
    override var paused = false
    override val hasProgress get() = turn > 1 || flying

    /** Long volleys speed up by themselves. */
    val speedUp get() = when {
        !flying || volleyTime < 5f -> 1
        volleyTime < 11f -> 2
        else -> 3
    }

    /** Whether the volley has gone on long enough to offer calling the balls back. */
    val canRecall get() = flying && volleyTime > RECALL_AFTER

    /** Whether a brick is one row away from ending the run. */
    val inDanger get() = (0 until COLS).any { this[it, ROWS - 2]?.kind?.isBrick == true }

    private var dirX = 0f
    private var dirY = -1f
    private var launchTimer = 0f
    private var leftover = 0f

    init { reset() }

    override fun reset() {
        cells.fill(null)
        balls.clear()
        effects.clear()
        score = 0
        turn = 1
        ballCount = START_BALLS
        gained = 0
        launchX = COLS / 2f
        nextLaunchX = -1f
        toLaunch = 0
        streak = 0
        flying = false
        volleyTime = 0f
        slide = 0f
        leftover = 0f
        isGameOver = false
        paused = false
        addRow()
    }

    /**
     * The direction of a shot from the launch spot towards [x], [y], or null if that isn't a shot:
     * the point is level with the balls or below them. Very flat shots are raised to [MIN_ANGLE].
     */
    fun aimAt(x: Float, y: Float): Pair<Float, Float>? {
        val dx = x - launchX
        val dy = y - LAUNCH_Y
        val d = hypot(dx, dy)
        if (dy > -0.25f || d < 0.4f) return null
        val flat = sin(MIN_ANGLE)
        return if (-dy / d < flat) sign(dx) * cos(MIN_ANGLE) to -flat else dx / d to dy / d
    }

    /** Launches the volley towards [x], [y]. False if that isn't a shot, or balls are still flying. */
    fun launch(x: Float, y: Float): Boolean {
        if (flying || isGameOver || paused) return false
        val (dx, dy) = aimAt(x, y) ?: return false
        dirX = dx
        dirY = dy
        slide = 0f
        flying = true
        volleyTime = 0f
        toLaunch = ballCount
        launchTimer = 0f
        leftover = 0f
        nextLaunchX = -1f
        streak = 0
        gained = 0
        return true
    }

    /** Ends the volley now, with every ball back home. */
    fun recall() {
        if (!canRecall || paused) return
        balls.clear()
        toLaunch = 0
        endVolley()
    }

    /** The path of the first ball aimed in direction [dir]: its start, its first hit, and a bit of the bounce. */
    fun preview(dir: Pair<Float, Float>): List<Pair<Float, Float>> {
        val ball = Ball(launchX, LAUNCH_Y, dir.first * SPEED, dir.second * SPEED)
        val path = mutableListOf(ball.x to ball.y)
        var after = 0f
        for (i in 0 until 2_000) {
            val hit = move(ball) { }
            if (hit && after == 0f) path += ball.x to ball.y
            if (hit && after > 0f) break
            if (path.size > 1) after += SPEED * STEP
            if (after > PREVIEW_BOUNCE || ball.y > LAUNCH_Y) break
        }
        path += ball.x to ball.y
        return path
    }

    fun update(dt: Float) {
        if (paused) return
        effects.forEach { it.age += dt }
        effects.removeAll { it.age >= EFFECT_TIME }
        if (isGameOver) return
        slide = (slide - dt / SLIDE_TIME).coerceAtLeast(0f)
        if (!flying) return
        leftover += dt * speedUp
        volleyTime += dt
        while (leftover >= STEP && flying) {
            leftover -= STEP
            step()
        }
    }

    private fun step() {
        launchTimer -= STEP
        if (toLaunch > 0 && launchTimer <= 0f) {
            balls += Ball(launchX, LAUNCH_Y, dirX * SPEED, dirY * SPEED)
            toLaunch--
            // Big volleys leave faster, so they don't take forever.
            launchTimer += min(LAUNCH_GAP, LAUNCH_MAX_TIME / ballCount)
        }
        // By index: splits add balls at the end.
        var i = 0
        while (i < balls.size) {
            val ball = balls[i]
            move(ball) { hit(it) }
            if (ball.vy > 0f && ball.y >= LAUNCH_Y) {
                if (nextLaunchX < 0f) nextLaunchX = ball.x.coerceIn(RADIUS, COLS - RADIUS)
                balls.removeAt(i)
                continue
            }
            touchPickup(ball)
            i++
        }
        if (balls.isEmpty() && toLaunch == 0) endVolley()
    }

    /** Moves [ball] one step and bounces it. Calls [onBrick] with the cell of a brick it hits. True if it bounced. */
    private inline fun move(ball: Ball, onBrick: (Int) -> Unit): Boolean {
        ball.x += ball.vx * STEP
        ball.y += ball.vy * STEP
        var bounced = false
        if (ball.x < RADIUS) { ball.x = RADIUS; ball.vx = abs(ball.vx); bounced = true }
        if (ball.x > COLS - RADIUS) { ball.x = COLS - RADIUS; ball.vx = -abs(ball.vx); bounced = true }
        if (ball.y < RADIUS) { ball.y = RADIUS; ball.vy = abs(ball.vy); bounced = true }

        // The deepest touch goes first: where two bricks meet, that's the face, not a corner in the seam.
        var hitCell = -1
        var depth = 0f
        val c0 = (ball.x - RADIUS).toInt().coerceIn(0, COLS - 1)
        val c1 = (ball.x + RADIUS).toInt().coerceIn(0, COLS - 1)
        val r0 = (ball.y - RADIUS).toInt().coerceIn(0, ROWS - 1)
        val r1 = (ball.y + RADIUS).toInt().coerceIn(0, ROWS - 1)
        for (r in r0..r1) for (c in c0..c1) {
            val cell = this[c, r] ?: continue
            if (!cell.kind.isBrick) continue
            val d = touch(cell.kind, ball.x - c, ball.y - r)
            if (d > depth) { depth = d; hitCell = r * COLS + c; hitX = touchX; hitY = touchY }
        }
        if (hitCell >= 0) {
            ball.x += hitX * depth
            ball.y += hitY * depth
            val into = ball.vx * hitX + ball.vy * hitY
            if (into < 0f) {
                ball.vx -= 2f * into * hitX
                ball.vy -= 2f * into * hitY
                keepMoving(ball)
                bounced = true
                onBrick(hitCell)
            }
        }
        return bounced
    }

    // The direction out of the brick from the last touch(), and from the deepest one in move().
    private var touchX = 0f
    private var touchY = 0f
    private var hitX = 0f
    private var hitY = 0f

    /**
     * How deep a ball centred at [px], [py] (from the cell's top left corner) is in a brick, 0 if
     * it isn't touching. Leaves the direction out of the brick in [touchX], [touchY].
     */
    private fun touch(kind: Kind, px: Float, py: Float): Float {
        val shape = shapeOf(kind)
        val n = shape.size / 2
        var nearest = Float.MAX_VALUE
        var nearX = 0f
        var nearY = 0f
        var inside = true
        for (i in 0 until n) {
            val ax = shape[i * 2]
            val ay = shape[i * 2 + 1]
            val ex = shape[(i + 1) % n * 2] - ax
            val ey = shape[(i + 1) % n * 2 + 1] - ay
            // Corners go clockwise on screen, so the inside is on the right of every edge.
            if (ex * (py - ay) - ey * (px - ax) < 0f) inside = false
            val k = (((px - ax) * ex + (py - ay) * ey) / (ex * ex + ey * ey)).coerceIn(0f, 1f)
            val qx = px - (ax + ex * k)
            val qy = py - (ay + ey * k)
            val d = sqrt(qx * qx + qy * qy)
            if (d < nearest) {
                nearest = d
                if (d > 1e-5f) { nearX = qx / d; nearY = qy / d } else {
                    val len = sqrt(ex * ex + ey * ey)
                    nearX = ey / len; nearY = -ex / len
                    // Right on the edge: this already points out, whichever side it counts as.
                    if (inside) { nearX = -nearX; nearY = -nearY }
                }
            }
        }
        if (inside) { touchX = -nearX; touchY = -nearY; return RADIUS + nearest }
        touchX = nearX
        touchY = nearY
        return (RADIUS - nearest).coerceAtLeast(0f)
    }

    /** Keeps a ball from bouncing sideways for ever: it always moves up or down a little. */
    private fun keepMoving(ball: Ball) {
        val least = SPEED * MIN_CLIMB
        if (abs(ball.vy) < least) ball.vy = if (ball.vy < 0f) -least else least
        val k = SPEED / hypot(ball.vx, ball.vy)
        ball.vx *= k
        ball.vy *= k
    }

    private fun touchPickup(ball: Ball) {
        val c = ball.x.toInt().coerceIn(0, COLS - 1)
        val r = ball.y.toInt().coerceIn(0, ROWS - 1)
        val index = r * COLS + c
        val cell = cells[index]
        val near = cell != null && !cell.kind.isBrick && hypot(ball.x - c - 0.5f, ball.y - r - 0.5f) < PICKUP_RADIUS + RADIUS
        if (!near) { ball.inside = -1; return }
        if (ball.inside == index) return
        ball.inside = index
        val x = c + 0.5f
        val y = r + 0.5f
        when (cell!!.kind) {
            Kind.EXTRA_BALL -> {
                gained++
                cells[index] = null
                show(Effect(Effect.Type.BALL, x, y))
            }
            Kind.LASER_ROW -> {
                cell.used = true
                flash(Effect(Effect.Type.LASER_ROW, x, y))
                for (k in 0 until COLS) hit(r * COLS + k)
            }
            Kind.LASER_COLUMN -> {
                cell.used = true
                flash(Effect(Effect.Type.LASER_COLUMN, x, y))
                for (k in 0 until ROWS) hit(k * COLS + c)
            }
            Kind.SPLIT -> if (!ball.split) {
                cell.used = true
                val twin = Ball(ball.x, ball.y, ball.vx, ball.vy)
                twin.inside = index
                turnBy(ball, -SPLIT_ANGLE)
                turnBy(twin, SPLIT_ANGLE)
                ball.split = true
                twin.split = true
                balls += twin
            }
            else -> Unit
        }
    }

    private fun turnBy(ball: Ball, angle: Float) {
        val vx = ball.vx * cos(angle) - ball.vy * sin(angle)
        ball.vy = ball.vx * sin(angle) + ball.vy * cos(angle)
        ball.vx = vx
        keepMoving(ball)
    }

    /** One hit on the brick at [index], if there is one. */
    private fun hit(index: Int) {
        val before = streak
        damage(index, 1)
        if (streak > before && cells.none { it?.kind?.isBrick == true }) {
            score += CLEAR_POINTS
            show(Effect(Effect.Type.CLEAR, COLS / 2f, ROWS / 2f, CLEAR_POINTS))
        }
    }

    /** Takes [damage] off the brick at [index], if there is one, and breaks it at zero. Bombs take their neighbours along. */
    private fun damage(index: Int, damage: Int) {
        val cell = cells[index] ?: return
        if (!cell.kind.isBrick) return
        cell.hp -= damage
        if (cell.hp > 0) return
        cells[index] = null
        streak++
        val points = BREAK_POINTS * min(streak, MAX_STREAK)
        score += points
        val c = index % COLS
        val r = index / COLS
        show(Effect(Effect.Type.BREAK, c + 0.5f, r + 0.5f, points, heat(cell.maxHp)))
        if (cell.kind == Kind.BOMB) {
            show(Effect(Effect.Type.BLAST, c + 0.5f, r + 0.5f))
            for (y in (r - 1).coerceAtLeast(0)..(r + 1).coerceAtMost(ROWS - 1)) {
                for (x in (c - 1).coerceAtLeast(0)..(c + 1).coerceAtMost(COLS - 1)) damage(y * COLS + x, cell.maxHp)
            }
        }
    }

    /** How tough [hp] hits are for this point in the run, 0 (nearly gone) to 1 (a double brick). */
    fun heat(hp: Int): Float = (hp / (2f * hpFor(turn))).coerceIn(0f, 1f)

    private fun show(effect: Effect) {
        if (effects.size < MAX_EFFECTS) effects += effect
    }

    /** Shows a laser, restarting the flash if that one is still lit. */
    private fun flash(effect: Effect) {
        effects.removeAll { it.kind == effect.kind && it.x == effect.x && it.y == effect.y }
        show(effect)
    }

    private fun endVolley() {
        flying = false
        ballCount += gained
        gained = 0
        if (nextLaunchX >= 0f) launchX = nextLaunchX
        nextLaunchX = -1f
        turn++
        for (i in cells.indices) if (cells[i]?.used == true) cells[i] = null
        for (r in ROWS - 1 downTo 1) for (c in 0 until COLS) cells[r * COLS + c] = cells[(r - 1) * COLS + c]
        for (c in 0 until COLS) cells[c] = null
        for (c in 0 until COLS) {
            if (this[c, ROWS - 1]?.kind?.isBrick == true) isGameOver = true
            else cells[(ROWS - 1) * COLS + c] = null // Missed pickups are gone.
        }
        addRow()
        slide = 1f
    }

    /** Fills row 1: always an extra ball, some bricks, and sometimes another pickup. */
    private fun addRow() {
        val columns = (0 until COLS).shuffled(random)
        val bricks = 2 + random.nextInt(if (turn < 6) 3 else 4)
        put(columns[0], Cell(Kind.EXTRA_BALL))
        for (k in 1..bricks) put(columns[k], newBrick())
        if (turn >= PICKUPS_FROM && random.nextFloat() < PICKUP_CHANCE) {
            put(columns[bricks + 1], Cell(listOf(Kind.LASER_ROW, Kind.LASER_COLUMN, Kind.SPLIT).random(random)))
        }
    }

    private fun put(col: Int, cell: Cell) { cells[COLS + col] = cell }

    private fun newBrick(): Cell {
        val hp = hpFor(turn)
        val roll = random.nextFloat()
        return when {
            turn >= BOMBS_FROM && roll < 0.08f -> Cell(Kind.BOMB, hp)
            turn >= WEDGES_FROM && roll < 0.32f -> Cell(Kind.entries[1 + random.nextInt(4)], hp)
            turn >= DOUBLES_FROM && roll > 0.88f -> Cell(Kind.BRICK, hp * 2)
            else -> Cell(Kind.BRICK, hp)
        }
    }

    override fun save(out: SaveWriter) {
        out.int(SAVE_VERSION).int(score).int(turn).int(ballCount).int(gained).float(launchX).float(nextLaunchX)
        out.int(toLaunch).int(streak).bool(flying).float(volleyTime).float(dirX).float(dirY).float(launchTimer)
        cells.forEach { cell ->
            if (cell == null) out.int(-1)
            else out.int(cell.kind.ordinal).int(cell.hp).int(cell.maxHp).bool(cell.used)
        }
        out.int(balls.size)
        balls.forEach { out.float(it.x).float(it.y).float(it.vx).float(it.vy).int(it.inside).bool(it.split) }
    }

    override fun load(input: SaveReader) {
        check(input.int() == SAVE_VERSION)
        score = input.int(); turn = input.int(); ballCount = input.int(); gained = input.int()
        launchX = input.float(); nextLaunchX = input.float()
        toLaunch = input.int(); streak = input.int(); flying = input.bool(); volleyTime = input.float()
        dirX = input.float(); dirY = input.float(); launchTimer = input.float()
        for (i in cells.indices) {
            val kind = input.int()
            cells[i] = if (kind < 0) null else Cell(Kind.entries[kind], input.int(), input.int(), input.bool())
        }
        balls.clear()
        repeat(input.int()) {
            balls += Ball(input.float(), input.float(), input.float(), input.float()).apply { inside = input.int(); split = input.bool() }
        }
        effects.clear()
        slide = 0f
        leftover = 0f
        isGameOver = false
    }

    /** Test hooks: set up a board by hand. */
    internal fun clearBoard() = cells.fill(null)
    internal fun place(col: Int, row: Int, cell: Cell?) { cells[row * COLS + col] = cell }
    internal fun setBalls(count: Int) { ballCount = count }

    companion object {
        const val COLS = 7
        const val ROWS = 10
        const val RADIUS = 0.15f
        /** Balls leave from here and land here. */
        const val LAUNCH_Y = ROWS - RADIUS
        const val PICKUP_RADIUS = 0.26f
        const val START_BALLS = 3
        const val BREAK_POINTS = 10
        const val MAX_STREAK = 10
        const val CLEAR_POINTS = 250
        const val EFFECT_TIME = 0.7f
        const val WEDGES_FROM = 4
        const val DOUBLES_FROM = 6
        const val PICKUPS_FROM = 5
        const val BOMBS_FROM = 9

        /** Cells per second, and the seconds in one physics step. A step is well under a ball's width. */
        private const val SPEED = 13f
        private const val STEP = 1f / 120f
        private const val MIN_ANGLE = 0.14f
        private const val MIN_CLIMB = 0.1f
        private const val LAUNCH_GAP = 0.075f
        private const val LAUNCH_MAX_TIME = 4f
        private const val RECALL_AFTER = 2.5f
        private const val SLIDE_TIME = 0.22f
        private const val SPLIT_ANGLE = 0.3f
        private const val PREVIEW_BOUNCE = 1.6f
        private const val PICKUP_CHANCE = 0.35f
        private const val MAX_EFFECTS = 40
        private const val SAVE_VERSION = 1

        /** How many hits a normal brick takes on [turn]. It pulls ahead of the ball count, so every run ends. */
        fun hpFor(turn: Int): Int = ceil(turn * (1f + turn / 150f)).toInt()

        private val SQUARE = floatArrayOf(0f, 0f, 1f, 0f, 1f, 1f, 0f, 1f)
        private val TL = floatArrayOf(0f, 0f, 1f, 0f, 0f, 1f)
        private val TR = floatArrayOf(0f, 0f, 1f, 0f, 1f, 1f)
        private val BL = floatArrayOf(0f, 0f, 1f, 1f, 0f, 1f)
        private val BR = floatArrayOf(1f, 0f, 1f, 1f, 0f, 1f)

        /** A brick's corners inside its cell, as x, y pairs going clockwise on screen. */
        fun shapeOf(kind: Kind): FloatArray = when (kind) {
            Kind.WEDGE_TL -> TL
            Kind.WEDGE_TR -> TR
            Kind.WEDGE_BL -> BL
            Kind.WEDGE_BR -> BR
            else -> SQUARE
        }
    }
}
