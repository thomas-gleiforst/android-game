package com.thomasgleiforst.androidgame.hillrider

import com.thomasgleiforst.androidgame.common.SavableGame
import com.thomasgleiforst.androidgame.common.SaveReader
import com.thomasgleiforst.androidgame.common.SaveWriter
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The car you built, driving over endless hills.
 *
 * World units are metres, y points up. The car is one rigid body (every part bolted
 * together) plus any wheels hung from springs, which move on their own and are held to the
 * body by a suspension joint. Physics is position-based with small substeps: integrate,
 * push things out of the ground and pull joints together, then work out velocities and
 * apply tyre grip, engine drive, brakes and scraping friction.
 *
 * Mass, centre of mass, grip, engine power and fuel all come from the [Blueprint] of the
 * car's [Design], so every part you place changes how it drives. The driver's head
 * touching the ground is a crash.
 */
class HillRiderState : SavableGame {

    enum class End { NONE, CRASHED, OUT_OF_FUEL, STUCK }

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

    /** The car in use for this run. */
    var design = Design.STARTER
        private set
    /** The car to use from the next [reset] on (e.g. after a garage visit). */
    var nextDesign = Design.STARTER
    var car = Blueprint(design)
        private set

    // The rigid body: centre of mass, angle (radians, anticlockwise) and their velocities.
    var x = 0f
        private set
    var y = 0f
        private set
    var angle = 0f
        private set
    private var vx = 0f
    private var vy = 0f
    private var spin = 0f
    private var startX = 0f

    // Sprung wheels' own positions and velocities (unused for bolted-on hubs).
    private var hx = FloatArray(0)
    private var hy = FloatArray(0)
    private var hvx = FloatArray(0)
    private var hvy = FloatArray(0)
    /** Each hub's rotation in radians, for drawing. */
    var hubSpin = FloatArray(0)
        private set

    var groundedWheels = 0
        private set
    private var touching = false
    /** Set once the driver's head has touched the ground. */
    private var headHit = false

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
    private var stuckTime = 0f
    private var stalledTime = 0f
    private var furthestX = 0f

    /** True while gas is held but the car isn't getting anywhere, before the run ends. */
    val stalling get() = stalledTime > 1.5f

    val carX get() = x
    val carY get() = y
    val distance get() = max(0, (x - startX).toInt())

    init {
        reset()
    }

    override fun reset() {
        paused = false
        design = nextDesign
        car = Blueprint(design)
        placeCar()
        fuel = 1f
        end = End.NONE
        timeSinceEnd = 0f
        accumulator = 0f
        stoppedTime = 0f
        stuckTime = 0f
        stalledTime = 0f
        furthestX = x
        gas = false
        brake = false
        fuelCans.clear()
        nextCanX = FIRST_CAN
        coins.clear()
        nextCoinX = FIRST_COIN
        coinsThisRun = 0
        spawnPickups()
    }

    /** Puts the car at rest on the flat start, its back end at [START_X]. */
    private fun placeCar() {
        var left = 0f
        var bottom = 0f
        for (c in car.body) {
            left = min(left, c.at.x - c.radius); bottom = min(bottom, c.at.y - c.radius)
        }
        for (h in car.hubs) {
            left = min(left, h.rest.x - h.radius); bottom = min(bottom, h.rest.y - h.radius)
        }
        x = START_X - left
        y = terrainHeight(x) - bottom + 0.02f
        angle = 0f
        vx = 0f; vy = 0f; spin = 0f
        startX = x
        val n = car.hubs.size
        hx = FloatArray(n); hy = FloatArray(n); hvx = FloatArray(n); hvy = FloatArray(n)
        hubSpin = FloatArray(n)
        car.hubs.forEachIndexed { i, h ->
            hx[i] = worldX(h.rest); hy[i] = worldY(h.rest)
        }
        groundedWheels = 0
        touching = false
        headHit = false
    }

    /** Where hub [i] is now. */
    fun hubX(i: Int) = if (car.hubs[i].sprung) hx[i] else worldX(car.hubs[i].rest)
    fun hubY(i: Int) = if (car.hubs[i].sprung) hy[i] else worldY(car.hubs[i].rest)

    fun worldX(p: P) = x + cos(angle) * p.x - sin(angle) * p.y
    fun worldY(p: P) = y + sin(angle) * p.x + cos(angle) * p.y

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

        if (gas && fuel > 0f && car.burnRate > 0f) {
            fuel = max(0f, fuel - dt * car.burnRate / car.fuelCapacity)
        }

        pickUp()
        spawnPickups()

        val upsideDown = cos(angle) < -0.3f
        val beached = touching && groundedWheels == 0
        if (headHit) {
            end = End.CRASHED
        } else if ((upsideDown || beached) && abs(vx) < 1f) {
            stuckTime += dt
            if (stuckTime > 3f) end = End.STUCK
        } else {
            stuckTime = 0f
        }
        if (end != End.NONE) return

        if (fuel <= 0f) {
            // Out of fuel: end once the car stops making progress (it may rock in a valley).
            if (x > furthestX + 0.5f) {
                furthestX = x
                stoppedTime = 0f
            } else {
                stoppedTime += dt
                if (stoppedTime > 3f) end = End.OUT_OF_FUEL
            }
        } else if (x > furthestX + 0.5f) {
            furthestX = x
            stalledTime = 0f
        } else if (gas && hypot(vx, vy) < 1f) {
            // Flooring it and going nowhere (too steep, too heavy, or wedged).
            stalledTime += dt
            if (stalledTime > STALL_LIMIT) end = End.STUCK
        }

        // Spin the wheels for drawing.
        val fx = cos(angle)
        val fy = sin(angle)
        car.hubs.forEachIndexed { i, h ->
            val (ux, uy) = hubVelocity(i)
            hubSpin[i] -= (ux * fx + uy * fy) * dt / h.radius
        }
    }


    private fun hubVelocity(i: Int): Pair<Float, Float> {
        val h = car.hubs[i]
        if (h.sprung) return hvx[i] to hvy[i]
        val rx = worldX(h.rest) - x
        val ry = worldY(h.rest) - y
        return (vx - spin * ry) to (vy + spin * rx)
    }

    private fun pickUp() {
        val reach = car.span / 2f + 1f
        val coinIterator = coins.iterator()
        while (coinIterator.hasNext()) {
            val c = coinIterator.next()
            if (abs(c.x - x) > reach) continue
            val hit = car.body.any { hypot(worldX(it.at) - c.x, worldY(it.at) - c.y) < COIN_REACH } ||
                car.hubs.indices.any { hypot(hubX(it) - c.x, hubY(it) - c.y) < COIN_REACH + car.hubs[it].radius * 0.5f }
            if (hit) {
                coinsThisRun += coinValue(c.x)
                coinIterator.remove()
            }
        }
        val iterator = fuelCans.iterator()
        while (iterator.hasNext()) {
            if (abs(iterator.next() - x) < car.span / 2f + 0.6f) {
                fuel = 1f
                iterator.remove()
            }
        }
    }

    override fun save(out: SaveWriter) {
        out.int(SAVE_VERSION)
        nextDesign.save(out)
        design.save(out)
        out.float(x).float(y).float(angle).float(vx).float(vy).float(spin).float(startX)
        for (i in car.hubs.indices) out.float(hx[i]).float(hy[i]).float(hvx[i]).float(hvy[i])
        out.float(fuel).float(nextCanX).float(stoppedTime).float(stuckTime).float(stalledTime).float(furthestX)
        out.int(fuelCans.size)
        fuelCans.forEach { out.float(it) }
        out.int(coinsThisRun).float(nextCoinX).int(coins.size)
        coins.forEach { out.float(it.x).float(it.y) }
    }

    override fun load(input: SaveReader) {
        check(input.int() == SAVE_VERSION)
        val savedNext = Design.load(input)
        nextDesign = Design.load(input)
        reset()
        nextDesign = savedNext
        x = input.float(); y = input.float(); angle = input.float()
        vx = input.float(); vy = input.float(); spin = input.float(); startX = input.float()
        for (i in car.hubs.indices) {
            hx[i] = input.float(); hy[i] = input.float(); hvx[i] = input.float(); hvy[i] = input.float()
        }
        fuel = input.float(); nextCanX = input.float(); stoppedTime = input.float()
        stuckTime = input.float(); stalledTime = input.float(); furthestX = input.float()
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

    // ---- Physics -------------------------------------------------------------------------

    /** Ground normal of the last [penetration] call. */
    private var nX = 0f
    private var nY = 1f

    /** How far a circle at (px, py) is inside the ground or the start wall; sets [nX], [nY]. */
    private fun penetration(px: Float, py: Float, r: Float): Float {
        var pen = -1f
        val ground = terrainHeight(px)
        // Slopes never pass 60°, so further than 2r above the ground can't touch.
        if (py - ground < 2f * r) {
            val s = terrainSlope(px)
            val len = sqrt(1f + s * s)
            nX = -s / len
            nY = 1f / len
            pen = r - (py - ground) * nY
        }
        val wall = WALL_X + r - px
        if (wall > pen) {
            pen = wall; nX = 1f; nY = 0f
        }
        return pen
    }

    private fun invMassAt(rx: Float, ry: Float, nx: Float, ny: Float): Float {
        val c = rx * ny - ry * nx
        return 1f / car.mass + c * c / car.inertia
    }

    /** Moves the body so the point at offset (rx, ry) shifts by [lambda] / mass along n. */
    private fun shiftBody(rx: Float, ry: Float, nx: Float, ny: Float, lambda: Float) {
        x += nx * lambda / car.mass
        y += ny * lambda / car.mass
        angle += (rx * ny - ry * nx) * lambda / car.inertia
    }

    private fun pushBody(rx: Float, ry: Float, nx: Float, ny: Float, impulse: Float) {
        vx += nx * impulse / car.mass
        vy += ny * impulse / car.mass
        spin += (rx * ny - ry * nx) * impulse / car.inertia
    }

    private class Touch(val hub: Int, val body: Int, val nx: Float, val ny: Float, val lambda: Float)

    private val touches = ArrayList<Touch>()

    private fun step(controls: Boolean) {
        val h = STEP
        val driving = controls && gas && fuel > 0f && car.engineForce > 0f
        val braking = controls && brake
        val hubs = car.hubs

        // Integrate.
        val px = x
        val py = y
        val pa = angle
        vy -= GRAVITY * h
        if (!touching && (driving || braking)) {
            // Mid-air control: gas tips the nose up, brake tips it down.
            spin += (if (driving) 1f else -1f) * car.airTorque / car.inertia * h
            spin = spin.coerceIn(-MAX_SPIN, MAX_SPIN)
        }
        x += vx * h; y += vy * h; angle += spin * h
        val phx = FloatArray(hubs.size)
        val phy = FloatArray(hubs.size)
        for (i in hubs.indices) {
            if (!hubs[i].sprung) continue
            hvy[i] -= GRAVITY * h
            phx[i] = hx[i]; phy[i] = hy[i]
            hx[i] += hvx[i] * h; hy[i] += hvy[i] * h
        }

        // Suspension joints: each sprung wheel slides along its spring's axis only.
        for (i in hubs.indices) {
            val hub = hubs[i]
            val axis = hub.axis ?: continue
            val m = hub.part.mass
            val c = cos(angle)
            val s = sin(angle)
            val ux = c * axis.x - s * axis.y
            val uy = s * axis.x + c * axis.y
            // Sideways: rigid.
            joint(i, hub.rest, -uy, ux, 0f, m, h)
            // Along the axis: limits, then the spring.
            val along = (hx[i] - worldX(hub.rest)) * ux + (hy[i] - worldY(hub.rest)) * uy
            if (along > Blueprint.TRAVEL) joint(i, hub.rest, ux, uy, along - Blueprint.TRAVEL, m, h, offset = true)
            else if (along < -Blueprint.DROOP) joint(i, hub.rest, ux, uy, along + Blueprint.DROOP, m, h, offset = true)
            joint(i, hub.rest, ux, uy, 1f / car.springK, m, h)
        }

        // Ground contacts.
        touches.clear()
        car.body.forEachIndexed { b, contact ->
            val wx = worldX(contact.at)
            val wy = worldY(contact.at)
            val pen = penetration(wx, wy, contact.radius)
            if (pen > 0f) {
                val lambda = pen / invMassAt(wx - x, wy - y, nX, nY)
                shiftBody(wx - x, wy - y, nX, nY, lambda)
                touches += Touch(-1, b, nX, nY, lambda)
                if (contact.placed.part == Part.SEAT) headHit = true
            }
        }
        for (i in hubs.indices) {
            val hub = hubs[i]
            if (hub.sprung) {
                val pen = penetration(hx[i], hy[i], hub.radius)
                if (pen > 0f) {
                    hx[i] += nX * pen; hy[i] += nY * pen
                    touches += Touch(i, -1, nX, nY, pen * hub.part.mass)
                }
            } else {
                val wx = worldX(hub.rest)
                val wy = worldY(hub.rest)
                val pen = penetration(wx, wy, hub.radius)
                if (pen > 0f) {
                    val lambda = pen / invMassAt(wx - x, wy - y, nX, nY)
                    shiftBody(wx - x, wy - y, nX, nY, lambda)
                    touches += Touch(i, -1, nX, nY, lambda)
                }
            }
        }

        // Velocities from how far things moved.
        vx = (x - px) / h; vy = (y - py) / h; spin = (angle - pa) / h
        for (i in hubs.indices) {
            if (!hubs[i].sprung) continue
            hvx[i] = (hx[i] - phx[i]) / h; hvy[i] = (hy[i] - phy[i]) / h
        }

        // Spring damping.
        for (i in hubs.indices) {
            val hub = hubs[i]
            val axis = hub.axis ?: continue
            val c = cos(angle)
            val s = sin(angle)
            val ux = c * axis.x - s * axis.y
            val uy = s * axis.x + c * axis.y
            val rx = worldX(hub.rest) - x
            val ry = worldY(hub.rest) - y
            val rel = (hvx[i] - (vx - spin * ry)) * ux + (hvy[i] - (vy + spin * rx)) * uy
            val w = 1f / hub.part.mass + invMassAt(rx, ry, ux, uy)
            val j = -rel * min(1f / w, car.springDamping * h)
            hvx[i] += ux * j / hub.part.mass; hvy[i] += uy * j / hub.part.mass
            pushBody(rx, ry, ux, uy, -j)
        }

        // Grip, drive, brakes and scraping.
        var rolling = 0
        for (t in touches) if (t.hub >= 0) rolling++
        groundedWheels = rolling
        touching = touches.isNotEmpty()
        for (t in touches) {
            val nx = t.nx
            val ny = t.ny
            val tx = ny
            val ty = -nx
            val sprung = t.hub >= 0 && hubs[t.hub].sprung
            val local = if (t.hub >= 0) hubs[t.hub].rest else car.body[t.body].at
            val rx = worldX(local) - x
            val ry = worldY(local) - y

            fun velocity(): Pair<Float, Float> =
                if (sprung) hvx[t.hub] to hvy[t.hub] else (vx - spin * ry) to (vy + spin * rx)

            fun push(dx: Float, dy: Float, j: Float) {
                if (sprung) {
                    val m = hubs[t.hub].part.mass
                    hvx[t.hub] += dx * j / m; hvy[t.hub] += dy * j / m
                } else {
                    pushBody(rx, ry, dx, dy, j)
                }
            }

            fun invMass(dx: Float, dy: Float) = if (sprung) 1f / hubs[t.hub].part.mass else invMassAt(rx, ry, dx, dy)

            // No sinking in.
            var (ux, uy) = velocity()
            val vn = ux * nx + uy * ny
            // Cancel all normal velocity, including what pushing out of the ground added, so
            // resting wheels stay in contact instead of hopping every other substep.
            val stop = -vn / invMass(nx, ny)
            push(nx, ny, stop)
            velocity().let { ux = it.first; uy = it.second }
            val vt = ux * tx + uy * ty
            val wt = invMass(tx, ty)
            // Friction can only push as hard as the ground pushes back: what pushed the
            // point out of the ground plus what stopped it sinking in.
            val normal = max(0f, t.lambda / h + stop)

            if (t.hub < 0) {
                val cap = SCRAPE * normal
                push(tx, ty, (-vt / wt).coerceIn(-cap, cap))
                continue
            }
            val part = hubs[t.hub].part
            val grip = part.grip * normal
            val share = h / rolling
            val j = when {
                driving -> {
                    val top = car.topSpeed * part.gearing
                    if (vt < top) minOf(car.engineForce * share, grip, (top - vt) / wt) else 0f
                }
                braking && vt > 0.05f -> -minOf(BRAKE * car.totalMass * share, grip, vt / wt)
                braking && fuel > 0f && car.engineForce > 0f ->
                    if (vt > -REVERSE_SPEED) -minOf(car.engineForce * 0.4f * share, grip, (vt + REVERSE_SPEED) / wt) else 0f
                braking -> (-vt / wt).coerceIn(-grip, grip)
                else -> -vt * ROLLING / wt
            }
            push(tx, ty, j)
        }
    }

    /**
     * Pulls sprung hub [i] towards its rest point along (nx, ny). With [offset], [value] is
     * how far past a limit it is (solved rigidly); otherwise [value] is the compliance (0 =
     * rigid, else 1/stiffness) and the target is the rest point.
     */
    private fun joint(
        i: Int, rest: P, nx: Float, ny: Float, value: Float, m: Float, h: Float, offset: Boolean = false,
    ) {
        val tx = worldX(rest)
        val ty = worldY(rest)
        val rx = tx - x
        val ry = ty - y
        val error: Float
        val compliance: Float
        if (offset) {
            error = value; compliance = 0f
        } else {
            error = (hx[i] - tx) * nx + (hy[i] - ty) * ny; compliance = value
        }
        val w = 1f / m + invMassAt(rx, ry, nx, ny)
        val lambda = -error / (w + compliance / (h * h))
        hx[i] += nx * lambda / m; hy[i] += ny * lambda / m
        shiftBody(rx, ry, nx, ny, -lambda)
    }

    private fun spawnPickups() {
        while (nextCanX < x + 250f) {
            fuelCans += nextCanX
            nextCanX += CAN_SPACING
        }
        // Coins come in little arcs that follow the ground.
        while (nextCoinX < x + 250f) {
            for (i in 0 until COINS_PER_GROUP) {
                val cx = nextCoinX + i * 1.5f
                val lift = 1.3f + 0.5f * sin(i / (COINS_PER_GROUP - 1f) * PI.toFloat())
                coins += P(cx, terrainHeight(cx) + lift)
            }
            nextCoinX += COIN_SPACING
        }
    }

    companion object {
        private const val SAVE_VERSION = 4
        private const val STALL_LIMIT = 6f
        const val START_X = 0f
        private const val WALL_X = -6f
        private const val STEP = 1f / 480f
        private const val MAX_STEPS = 24
        private const val GRAVITY = 9.8f
        private const val MAX_SPIN = 7f
        private const val BRAKE = 12f
        private const val SCRAPE = 0.6f
        private const val REVERSE_SPEED = 4f
        private const val ROLLING = 0.00015f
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
    }
}
