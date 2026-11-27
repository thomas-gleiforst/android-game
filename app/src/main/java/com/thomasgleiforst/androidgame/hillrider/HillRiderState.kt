package com.thomasgleiforst.androidgame.hillrider

import com.thomasgleiforst.androidgame.common.SavableGame
import com.thomasgleiforst.androidgame.common.SaveReader
import com.thomasgleiforst.androidgame.common.SaveWriter
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * A small soft-body car on endless hills, simulated with Verlet particles.
 *
 * World units are metres, y points up. The car is four particles (two wheels, two roof
 * corners) held together by distance constraints; the wheel-to-roof links are soft, which
 * gives the suspension. Wheels collide with the terrain; the roof touching it is a crash.
 *
 * The car's shape and handling come from a [CarSpec] (body, tyres and upgrades). Coins along
 * the track add to [coinsThisRun]; [runEarnings] is what the run pays out.
 */
class HillRiderState : SavableGame {

    class Particle(var x: Float, var y: Float) {
        var px = x
        var py = y
        fun place(nx: Float, ny: Float) {
            x = nx; y = ny; px = nx; py = ny
        }
    }

    private class Link(val a: Particle, val b: Particle, val stiffness: Float) {
        val length = dist(a, b)
    }

    enum class End { NONE, CRASHED, OUT_OF_FUEL }

    val rearWheel = Particle(0f, 0f)
    val frontWheel = Particle(0f, 0f)
    val rearRoof = Particle(0f, 0f)
    val frontRoof = Particle(0f, 0f)
    private val particles = listOf(rearWheel, frontWheel, rearRoof, frontRoof)
    private val wheels = listOf(rearWheel, frontWheel)
    private lateinit var links: List<Link>

    var gas = false
    var brake = false

    /** 0..1 */
    var fuel = 1f
        internal set
    var end = End.NONE
        private set
    override val isGameOver get() = end != End.NONE
    override var paused = false
    override val hasProgress get() = distance > 0 || fuel < 1f
    var timeSinceEnd = 0f
        private set

    /** Wheel rotation in radians, for drawing spokes. */
    var wheelAngle = 0f
        private set
    var groundedWheels = 0
        private set

    /** The car in use for this run. */
    var spec = CarSpec()
        private set
    /** The car to use from the next [reset] on (e.g. after a garage visit). */
    var nextSpec = CarSpec()

    val fuelCans = mutableListOf<Float>()
    private var nextCanX = FIRST_CAN

    val coins = mutableListOf<P>()
    private var nextCoinX = FIRST_COIN
    var coinsThisRun = 0
        private set
    /** Coins collected plus a distance bonus. */
    val runEarnings get() = coinsThisRun + distance / 10

    private var accumulator = 0f
    private var stoppedTime = 0f
    private var furthestX = 0f

    val carX get() = (rearWheel.x + frontWheel.x) / 2f
    val carY get() = (rearWheel.y + frontWheel.y + rearRoof.y + frontRoof.y) / 4f
    val distance get() = max(0, (carX - START_X - spec.wheelbaseHalf).toInt())

    init {
        reset()
    }

    override fun reset() {
        paused = false
        spec = nextSpec
        placeCar()
        fuel = 1f
        end = End.NONE
        timeSinceEnd = 0f
        wheelAngle = 0f
        accumulator = 0f
        stoppedTime = 0f
        furthestX = carX
        gas = false
        brake = false
        fuelCans.clear()
        nextCanX = FIRST_CAN
        coins.clear()
        nextCoinX = FIRST_COIN
        coinsThisRun = 0
        spawnCans()
    }

    /** Puts the car at the start at rest and rebuilds its links for the current [spec]. */
    private fun placeCar() {
        val body = spec.body
        val wheelY = terrainHeight(START_X) + spec.wheelRadius
        rearWheel.place(START_X, wheelY)
        frontWheel.place(START_X + body.wheelbase, wheelY)
        rearRoof.place(START_X + body.rearRoof.x, wheelY + body.rearRoof.y)
        frontRoof.place(START_X + body.frontRoof.x, wheelY + body.frontRoof.y)
        val soft = spec.suspension
        links = listOf(
            Link(rearWheel, frontWheel, 1f),
            Link(rearRoof, frontRoof, 1f),
            Link(rearWheel, rearRoof, soft),
            Link(frontWheel, frontRoof, soft),
            Link(rearWheel, frontRoof, soft),
            Link(frontWheel, rearRoof, soft),
        )
    }

    fun update(dt: Float) {
        if (paused) {
            gas = false
            brake = false
            return
        }
        if (isGameOver) {
            timeSinceEnd += dt
            // Let the wreck keep tumbling for a moment.
            if (timeSinceEnd < 2f) simulate(dt, controls = false)
            return
        }
        simulate(dt, controls = true)

        if (gas && fuel > 0f) fuel = max(0f, fuel - dt / spec.fuelSeconds)

        val coinIterator = coins.iterator()
        while (coinIterator.hasNext()) {
            val c = coinIterator.next()
            if (particles.any { hypot(it.x - c.x, it.y - c.y) < COIN_REACH }) {
                coinsThisRun += coinValue(c.x)
                coinIterator.remove()
            }
        }

        val iterator = fuelCans.iterator()
        while (iterator.hasNext()) {
            val canX = iterator.next()
            if (abs(canX - carX) < 1.6f) {
                fuel = 1f
                iterator.remove()
            }
        }
        spawnCans()

        if (roofHitsGround()) {
            end = End.CRASHED
        } else if (fuel <= 0f) {
            // Out of fuel: end once the car stops making progress (it may rock in a valley).
            if (carX > furthestX + 0.5f) {
                furthestX = carX
                stoppedTime = 0f
            } else {
                stoppedTime += dt
                if (stoppedTime > 3f) end = End.OUT_OF_FUEL
            }
        } else {
            furthestX = max(furthestX, carX)
        }
    }

    override fun save(out: SaveWriter) {
        out.int(SAVE_VERSION)
        nextSpec.save(out)
        spec.save(out)
        particles.forEach { out.float(it.x).float(it.y).float(it.px).float(it.py) }
        out.float(fuel).float(wheelAngle).float(nextCanX).float(stoppedTime).float(furthestX)
        out.int(fuelCans.size)
        fuelCans.forEach { out.float(it) }
        out.int(coinsThisRun).float(nextCoinX).int(coins.size)
        coins.forEach { out.float(it.x).float(it.y) }
    }

    override fun load(input: SaveReader) {
        check(input.int() == SAVE_VERSION)
        val savedNext = CarSpec.load(input)
        nextSpec = CarSpec.load(input)
        reset() // rebuilds the car's links at their rest lengths before positions are restored
        nextSpec = savedNext
        particles.forEach {
            it.x = input.float(); it.y = input.float(); it.px = input.float(); it.py = input.float()
        }
        fuel = input.float(); wheelAngle = input.float(); nextCanX = input.float()
        stoppedTime = input.float(); furthestX = input.float()
        fuelCans.clear()
        repeat(input.int()) { fuelCans += input.float() }
        coinsThisRun = input.int()
        nextCoinX = input.float()
        coins.clear()
        repeat(input.int()) { coins += P(input.float(), input.float()) }
    }

    private fun simulate(dt: Float, controls: Boolean) {
        accumulator = min(accumulator + dt, STEP * MAX_STEPS)
        while (accumulator >= STEP) {
            step(controls)
            accumulator -= STEP
        }
    }

    private fun step(controls: Boolean) {
        val driving = controls && gas && fuel > 0f
        val braking = controls && brake

        for (p in particles) {
            val vx = (p.x - p.px) * AIR_DAMPING
            val vy = (p.y - p.py) * AIR_DAMPING
            p.px = p.x
            p.py = p.y
            p.x += vx
            p.y += vy - GRAVITY * STEP * STEP
        }

        // Mid-air control: gas tips the nose up, brake tips it down.
        if (groundedWheels == 0 && (driving || braking)) {
            val ax = frontRoof.x - rearRoof.x
            val ay = frontRoof.y - rearRoof.y
            val len = sqrt(ax * ax + ay * ay)
            val nx = -ay / len
            val ny = ax / len
            val push = spec.airSpin * STEP * STEP * (if (driving) 1f else -1f)
            frontRoof.x += nx * push; frontRoof.y += ny * push
            rearRoof.x -= nx * push; rearRoof.y -= ny * push
            frontWheel.x += nx * push; frontWheel.y += ny * push
            rearWheel.x -= nx * push; rearWheel.y -= ny * push
        }

        var grounded = 0
        repeat(ITERATIONS) { i ->
            for (link in links) solve(link)
            for (p in particles) if (p.x < WALL_X) p.x = WALL_X
            if (i == ITERATIONS - 1) {
                for (w in wheels) if (collideWheel(w)) grounded++
            } else {
                for (w in wheels) collideWheel(w)
            }
        }
        groundedWheels = grounded

        // Traction for grounded wheels: drive, brake, rolling resistance, no bounce.
        for (w in wheels) {
            val h = terrainHeight(w.x)
            val s = terrainSlope(w.x)
            val nLen = sqrt(1f + s * s)
            val nx = -s / nLen
            val ny = 1f / nLen
            if ((w.y - h) * ny > spec.wheelRadius + 0.03f) continue
            val tx = ny
            val ty = -nx
            val vx = w.x - w.px
            val vy = w.y - w.py
            var vn = vx * nx + vy * ny
            var vt = vx * tx + vy * ty
            if (vn < 0f) vn = -vn * spec.bounce
            val maxStep = spec.maxSpeed * STEP
            // Tyres can only push as hard as their grip allows; less on steep ground.
            val traction = spec.grip * TRACTION * ny
            val accel = min(spec.driveAccel, traction) * STEP * STEP
            when {
                driving -> if (vt < maxStep) vt = min(maxStep, vt + accel)
                braking -> vt = if (vt > 0f) max(0f, vt - min(BRAKE_ACCEL, traction) * STEP * STEP)
                else max(-REVERSE_SPEED * STEP, vt - accel * 0.5f)
                else -> vt *= ROLLING_RESISTANCE
            }
            w.px = w.x - (tx * vt + nx * vn)
            w.py = w.y - (ty * vt + ny * vn)
        }

        val travelled = ((rearWheel.x - rearWheel.px) + (frontWheel.x - frontWheel.px)) / 2f
        wheelAngle -= travelled / spec.wheelRadius
    }

    private fun solve(link: Link) {
        val dx = link.b.x - link.a.x
        val dy = link.b.y - link.a.y
        val d = sqrt(dx * dx + dy * dy)
        if (d < 1e-5f) return
        val diff = (d - link.length) / d * link.stiffness * 0.5f
        link.a.x += dx * diff; link.a.y += dy * diff
        link.b.x -= dx * diff; link.b.y -= dy * diff
    }

    /** Pushes the wheel out of the ground. Returns true if it was touching. */
    private fun collideWheel(w: Particle): Boolean {
        val h = terrainHeight(w.x)
        val s = terrainSlope(w.x)
        val nLen = sqrt(1f + s * s)
        val nx = -s / nLen
        val ny = 1f / nLen
        val distance = (w.y - h) * ny
        if (distance >= spec.wheelRadius) return false
        val pen = spec.wheelRadius - distance
        w.x += nx * pen
        w.y += ny * pen
        return true
    }

    private fun roofHitsGround(): Boolean =
        rearRoof.y < terrainHeight(rearRoof.x) + 0.05f || frontRoof.y < terrainHeight(frontRoof.x) + 0.05f

    private fun spawnCans() {
        while (nextCanX < carX + 250f) {
            fuelCans += nextCanX
            nextCanX += CAN_SPACING
        }
        // Coins come in little arcs that follow the ground.
        while (nextCoinX < carX + 250f) {
            for (i in 0 until COINS_PER_GROUP) {
                val x = nextCoinX + i * 1.5f
                val lift = 1.3f + 0.5f * sin(i / (COINS_PER_GROUP - 1f) * PI.toFloat())
                coins += P(x, terrainHeight(x) + lift)
            }
            nextCoinX += COIN_SPACING
        }
    }

    companion object {
        private const val SAVE_VERSION = 2
        const val START_X = 0f
        private const val WALL_X = -6f
        private const val STEP = 1f / 240f
        private const val MAX_STEPS = 12
        private const val ITERATIONS = 6
        private const val GRAVITY = 9.8f
        private const val AIR_DAMPING = 0.9995f
        private const val TRACTION = 14f
        private const val BRAKE_ACCEL = 14f
        private const val REVERSE_SPEED = 4f
        private const val ROLLING_RESISTANCE = 0.9997f
        private const val FIRST_CAN = 140f
        private const val CAN_SPACING = 160f
        private const val FIRST_COIN = 20f
        private const val COIN_SPACING = 30f
        private const val COINS_PER_GROUP = 5
        private const val COIN_REACH = 0.9f

        /** Coins are worth more the further out they are. */
        fun coinValue(x: Float) = 1 + (x / 400f).toInt()

        /** Ground height at [x]: flat start, then hills that grow with distance. */
        fun terrainHeight(x: Float): Float {
            val t = ((x - 12f) / 40f).coerceIn(0f, 1f)
            val ramp = t * t * (3f - 2f * t)
            val amp = min(4.5f, 1.2f + max(0f, x) / 300f)
            return ramp * amp * (sin(x * 0.09f) + 0.6f * sin(x * 0.23f + 1.3f) + 0.25f * sin(x * 0.61f + 0.7f))
        }

        fun terrainSlope(x: Float): Float = (terrainHeight(x + 0.02f) - terrainHeight(x - 0.02f)) / 0.04f

        private fun dist(a: Particle, b: Particle): Float {
            val dx = b.x - a.x
            val dy = b.y - a.y
            return sqrt(dx * dx + dy * dy)
        }
    }
}
