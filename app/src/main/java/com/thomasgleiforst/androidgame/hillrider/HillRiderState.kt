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
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The car you built, driving over endless hills.
 *
 * World units are metres, y points up. The car is one or more rigid segments (parts bolted
 * together; flex joints split the car into segments pinned together on a springy bend)
 * plus any wheels hung from springs, which move on their own and are held to their segment
 * by a suspension joint. Physics is position-based with small substeps: integrate,
 * push things out of the ground and pull joints together, then work out velocities and
 * apply tyre grip, engine drive, brakes and scraping friction.
 *
 * Mass, centre of mass, grip, engine power and fuel all come from the [Blueprint] of the
 * car's [Design], so every part you place changes how it drives. The driver's head
 * touching the ground is a crash.
 */
class HillRiderState : SavableGame {

    enum class End { NONE, CRASHED, OUT_OF_FUEL, STUCK, FELL }

    var gas = false
    var brake = false

    /**
     * Engine power, from [MIN_THROTTLE] to 1, set with a throttle part's slider. Less power
     * burns less fuel. Without a throttle the engines always run flat out.
     */
    var throttle = 1f
        set(value) { field = value.coerceIn(MIN_THROTTLE, 1f) }
    /** The power the engines actually give this run. */
    val power get() = if (car.hasThrottle) throttle else 1f

    /** 0..1 */
    var fuel = 1f
        internal set
    var end = End.NONE
        private set
    override val isGameOver get() = end != End.NONE
    override var paused = false
    override val hasProgress get() = maxX - dropX >= 1f || fuel < 1f
    var timeSinceEnd = 0f
        private set

    /** The car in use for this run. */
    var design = Design.STARTER
        private set
    /** The car to use from the next [reset] on (e.g. after a garage visit). */
    var nextDesign = Design.STARTER
    /** The garage slot this run's car came from, for that car's best distance. */
    var slot = 0
        private set
    var nextSlot = 0
    /** The map this run is on, and the one to use from the next [reset]. */
    var map = HillMap.MEADOW
        private set
    var nextMap = HillMap.MEADOW
    /**
     * The checkpoint (metres from the map's start, a multiple of [CHECKPOINT]) this run started
     * from. Above 0 it's a practice run for trying out a build: it doesn't count for bests or
     * unlocking maps.
     */
    var checkpoint = 0
        private set
    var nextCheckpoint = 0
        set(value) { field = (value / CHECKPOINT * CHECKPOINT).coerceAtLeast(0) }
    val practice get() = checkpoint > 0
    /** Where the car was dropped at the start of this run. */
    private var dropX = 0f
    var car = Blueprint(design)
        private set

    // Each rigid segment: centre of mass, angle (radians, anticlockwise) and velocities.
    // Positions are doubles: far out, a float can't hold the tiny moves of a slow car, so it
    // would freeze in place however hard you pressed.
    private var bx = DoubleArray(1)
    private var by = DoubleArray(1)
    private var ba = FloatArray(1)
    private var bvx = FloatArray(1)
    private var bvy = FloatArray(1)
    private var bw = FloatArray(1)
    private var startX = 0f

    /** Centre of mass of the rigid segments. */
    val x: Float get() = average(bx).toFloat()
    val y: Float get() = average(by).toFloat()
    /** The driver's segment's angle. */
    val angle: Float get() = ba[car.seatSegment]
    private val vx: Float get() = average(bvx)
    private val vy: Float get() = average(bvy)

    private fun average(values: FloatArray): Float {
        var sum = 0f
        car.segments.forEachIndexed { i, seg -> sum += values[i] * seg.mass }
        return sum / car.mass
    }

    private fun average(values: DoubleArray): Double {
        var sum = 0.0
        car.segments.forEachIndexed { i, seg -> sum += values[i] * seg.mass }
        return sum / car.mass
    }

    fun segmentX(i: Int) = bx[i].toFloat()
    fun segmentY(i: Int) = by[i].toFloat()
    fun segmentAngle(i: Int) = ba[i]

    // Sprung wheels' own positions and velocities (unused for bolted-on hubs).
    private var hx = DoubleArray(0)
    private var hy = DoubleArray(0)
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

    /** The roller coaster loop the car is riding round, if any. */
    private var loop: Terrain.Loop? = null
    /** How far round [loop] the car has gone, in radians (a full loop is 2π). */
    private var loopTurn = 0f
    private var loopAngle = 0f
    /** Where the last loop the car got all the way round was, so it isn't ridden again. */
    private var loopDone = Float.NEGATIVE_INFINITY

    /** True while the car is riding round a roller coaster loop. */
    val inLoop get() = loop != null

    val fuelCans = mutableListOf<Float>()
    private var nextCanX = FIRST_CAN

    /** Coins still on the road ahead. Each coin can only be picked up once per map, ever. */
    val coins = mutableListOf<Coin>()
    private var nextCoinX = FIRST_COIN
    var coinsThisRun = 0
        private set
    /** Ids of the coins picked up this run, to mark as taken for good when the run pays out. */
    val pickedCoins = mutableListOf<Int>()
    /**
     * Whether coin [Int] on [HillMap] was picked up on an earlier run, so it isn't put out again.
     * Set by the garage, which keeps track of taken coins.
     */
    var coinTaken: (HillMap, Int) -> Boolean = { _, _ -> false }

    /** Metres driven this run, from wherever the car was dropped (a checkpoint, on practice runs). */
    val metresDriven get() = max(0, (maxX - dropX).toInt())
    /** Paid on every run, however often a map is driven: [BONUS_METRES] metres earn one coin. */
    val runBonus get() = metresDriven / BONUS_METRES * map.reward
    /** Coins collected plus the run bonus. */
    val runEarnings get() = coinsThisRun + runBonus

    private var accumulator = 0f
    private var stoppedTime = 0f
    private var stuckTime = 0f
    private var stalledTime = 0f
    private var furthestX = 0f
    /** The furthest the car has got this run; rolling back doesn't lower the score. */
    private var maxX = 0f

    /** True while gas is held but the car isn't getting anywhere, before the run ends. */
    val stalling get() = stalledTime > 1.5f

    /** How long neither pedal has been held this run. */
    private var idleTime = 0f
    private var givingUp = false

    /** True once the player has been off both pedals for a moment mid-run. */
    val idle get() = idleTime > IDLE_HINT && hasProgress && !isGameOver

    /** Ends the run as stuck at the next update (so the end is handled like any other). */
    fun giveUp() {
        if (!isGameOver) givingUp = true
    }

    val carX get() = x
    val carY get() = y
    val distance get() = max(0, (maxX - startX).toInt())

    init {
        reset()
    }

    override fun reset() {
        paused = false
        design = nextDesign
        slot = nextSlot
        map = nextMap
        checkpoint = nextCheckpoint
        car = Blueprint(design)
        levelFlexJoints()
        placeCar()
        if (checkpoint > 0) dropAt(checkpointSpot(map, checkpoint))
        dropX = x
        fuel = 1f
        end = End.NONE
        timeSinceEnd = 0f
        accumulator = 0f
        stoppedTime = 0f
        stuckTime = 0f
        stalledTime = 0f
        idleTime = 0f
        givingUp = false
        furthestX = x
        maxX = x
        gas = false
        brake = false
        fuelCans.clear()
        nextCanX = FIRST_CAN
        while (nextCanX < x) nextCanX += CAN_SPACING * map.sceneryAt(nextCanX).fuelSpacing
        coins.clear()
        nextCoinX = FIRST_COIN
        while (nextCoinX < x) nextCoinX += COIN_SPACING
        coinsThisRun = 0
        pickedCoins.clear()
        spawnPickups()
    }

    /**
     * A steady torque on each flex joint that holds up the car's own weight, so the car sits
     * straight at rest. Without it the joints would always sag one way and only ever bend
     * further that way. Anything beyond the car's resting weight (a section hanging over a
     * crest, a bump) still bends the joint freely.
     */
    private var bendTorque = FloatArray(0)
    /** Multiplies flex joint stiffness; only raised while measuring [bendTorque]. */
    private var stiffen = 1f

    /** Lets the car settle on the flat start with stiff joints and measures the weight they hold. */
    private fun levelFlexJoints() {
        bendTorque = FloatArray(car.hinges.size)
        if (car.hinges.isEmpty()) return
        stiffen = 200f
        placeCar()
        repeat(SETTLE_STEPS) { step(controls = false) }
        car.hinges.forEachIndexed { i, hinge ->
            // At rest the stiff spring's torque balances the weight; pre-load that instead.
            bendTorque[i] = -hinge.stiffness * stiffen * bend(i)
        }
        stiffen = 1f
        // Then trim out what's left with the real stiffness.
        repeat(2) {
            placeCar()
            repeat(SETTLE_STEPS) { step(controls = false) }
            car.hinges.forEachIndexed { i, hinge -> bendTorque[i] -= hinge.stiffness * bend(i) }
        }
    }

    /** Puts the car at rest on the flat start, its back end at [START_X]. */
    private fun placeCar() {
        // Work in grid metres, then shift the whole car into place.
        var left = Float.MAX_VALUE
        var bottom = Float.MAX_VALUE
        car.segments.forEach { seg ->
            for (c in seg.body) {
                left = min(left, seg.com.x + c.at.x - c.radius); bottom = min(bottom, seg.com.y + c.at.y - c.radius)
            }
        }
        for (h in car.hubs) {
            left = min(left, h.placed.center.x - h.radius); bottom = min(bottom, h.placed.center.y - h.radius)
        }
        if (left == Float.MAX_VALUE) { left = 0f; bottom = 0f }
        val gx = START_X - left
        val gy = map.height(START_X) - bottom + 0.02f
        val n = car.segments.size
        bx = DoubleArray(n) { (gx + car.segments[it].com.x).toDouble() }
        by = DoubleArray(n) { (gy + car.segments[it].com.y).toDouble() }
        ba = FloatArray(n); bvx = FloatArray(n); bvy = FloatArray(n); bw = FloatArray(n)
        startX = x
        val m = car.hubs.size
        hx = DoubleArray(m); hy = DoubleArray(m); hvx = FloatArray(m); hvy = FloatArray(m)
        hubSpin = FloatArray(m)
        car.hubs.forEachIndexed { i, h ->
            hx[i] = (gx + h.placed.center.x).toDouble(); hy[i] = (gy + h.placed.center.y).toDouble()
        }
        groundedWheels = 0
        touching = false
        headHit = false
        loop = null
        loopDone = Float.NEGATIVE_INFINITY
    }

    /** Moves the car straight up or down so its centre is at height [newY], for tests. */
    internal fun dropOnto(newY: Float) {
        val dy = (newY - y).toDouble()
        for (b in by.indices) by[b] += dy
        for (i in hy.indices) hy[i] += dy
    }

    /** Lifts the whole car to stand at [newX] at rest, for tests. */
    internal fun placeAt(newX: Float) = dropAt(newX, tilt = false)

    /** Moves the car, at rest and level, to just above the ground at [newX]. */
    private fun dropAt(newX: Float, tilt: Boolean = true) {
        val dx = (newX - x).toDouble()
        val dy = (map.height(newX) - map.height(x)).toDouble()
        for (b in bx.indices) { bx[b] += dx; by[b] += dy + 0.05; bvx[b] = 0f; bvy[b] = 0f; bw[b] = 0f }
        for (i in hx.indices) { hx[i] += dx; hy[i] += dy + 0.05; hvx[i] = 0f; hvy[i] = 0f }
        if (tilt) {
            // Lean the car to sit along the slope, then lift it so nothing starts in the ground.
            val a = kotlin.math.atan(map.slope(newX))
            val cx = x.toDouble()
            val cy = average(by)
            val c = cos(a).toDouble()
            val sn = sin(a).toDouble()
            fun turn(px: Double, py: Double) = Pair(cx + (px - cx) * c - (py - cy) * sn, cy + (px - cx) * sn + (py - cy) * c)
            for (b in bx.indices) { val (nx, ny) = turn(bx[b], by[b]); bx[b] = nx; by[b] = ny; ba[b] += a }
            for (i in hx.indices) { val (nx, ny) = turn(hx[i], hy[i]); hx[i] = nx; hy[i] = ny }
            var sink = 0.0
            car.segments.forEachIndexed { b, seg ->
                for (k in seg.body) {
                    val px = wx(b, k.at); val py = wy(b, k.at)
                    sink = max(sink, map.height(px.toFloat()) + k.radius - py)
                }
            }
            car.hubs.forEachIndexed { i, h ->
                val px = if (h.sprung) hx[i] else wx(h.seg, h.rest)
                val py = if (h.sprung) hy[i] else wy(h.seg, h.rest)
                sink = max(sink, map.height(px.toFloat()) + h.radius - py)
            }
            for (b in by.indices) by[b] += sink + 0.03
            for (i in hy.indices) hy[i] += sink + 0.03
        }
        furthestX = x
    }

    /** Where hub [i] is now. */
    fun hubX(i: Int) = (if (car.hubs[i].sprung) hx[i] else wx(car.hubs[i].seg, car.hubs[i].rest)).toFloat()
    fun hubY(i: Int) = (if (car.hubs[i].sprung) hy[i] else wy(car.hubs[i].seg, car.hubs[i].rest)).toFloat()

    /** Where hub [i] would sit with its spring at rest. */
    fun hubRestX(i: Int) = restX(i).toFloat()
    fun hubRestY(i: Int) = restY(i).toFloat()
    private fun restX(i: Int) = wx(car.hubs[i].seg, car.hubs[i].rest)
    private fun restY(i: Int) = wy(car.hubs[i].seg, car.hubs[i].rest)

    /** A point [p] in segment [b]'s frame, in the world. */
    fun worldX(b: Int, p: P) = wx(b, p).toFloat()
    fun worldY(b: Int, p: P) = wy(b, p).toFloat()
    private fun wx(b: Int, p: P) = bx[b] + (cos(ba[b]) * p.x - sin(ba[b]) * p.y)
    private fun wy(b: Int, p: P) = by[b] + (sin(ba[b]) * p.x + cos(ba[b]) * p.y)
    /** Where point [p] of segment [b] is relative to the segment's centre. */
    private fun armX(b: Int, p: P) = cos(ba[b]) * p.x - sin(ba[b]) * p.y
    private fun armY(b: Int, p: P) = sin(ba[b]) * p.x + cos(ba[b]) * p.y

    /** How far flex joint [i] is bent, in radians. */
    fun bend(i: Int) = car.hinges[i].let { ba[it.b] - ba[it.a] }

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
        idleTime = if (gas || brake) 0f else idleTime + dt
        if (givingUp) {
            givingUp = false
            end = End.STUCK
            return
        }
        maxX = max(maxX, x)

        if (gas && fuel > 0f && car.burnRate > 0f) {
            fuel = max(0f, fuel - dt * car.burnRate * power / car.fuelCapacity)
        }

        pickUp()
        spawnPickups()

        // Dropped into a canyon, well below its rims: there's no climbing out.
        val canyon = map.canyonAt(x)
        val edge = canyon ?: map.canyonAt(x + car.span / 2f) ?: map.canyonAt(x - car.span / 2f)
        val belowRim = edge != null && y < max(map.height(edge.first - 0.01f), map.height(edge.second + 0.01f))
        if (canyon != null && y < min(map.height(canyon.first - 0.01f), map.height(canyon.second + 0.01f)) - 2.5f ||
            map == HillMap.RAMPS && y < map.surface(x) - 6f ||
            // Nosing into a canyon wall on the way down counts as the fall.
            headHit && belowRim
        ) {
            end = End.FELL
            return
        }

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

        // Spin the wheels for drawing: they roll along the ground under them, so a car on its
        // roof (monster tyres poking above it) still turns them the right way for where it's going.
        car.hubs.forEachIndexed { i, h ->
            val (ux, uy) = hubVelocity(i)
            val k = map.slope(hubX(i))
            hubSpin[i] -= (ux + uy * k) / sqrt(1f + k * k) * dt / h.radius
        }
    }


    private fun hubVelocity(i: Int): Pair<Float, Float> {
        val h = car.hubs[i]
        if (h.sprung) return hvx[i] to hvy[i]
        val b = h.seg
        val rx = armX(b, h.rest)
        val ry = armY(b, h.rest)
        return (bvx[b] - bw[b] * ry) to (bvy[b] + bw[b] * rx)
    }

    private fun pickUp() {
        val reach = car.span / 2f + 1f
        val coinIterator = coins.iterator()
        while (coinIterator.hasNext()) {
            val c = coinIterator.next()
            if (abs(c.x - x) > reach) continue
            val hit = car.segments.indices.any { b ->
                car.segments[b].body.any { hypot(worldX(b, it.at) - c.x, worldY(b, it.at) - c.y) < COIN_REACH }
            } ||
                car.hubs.indices.any { hypot(hubX(it) - c.x, hubY(it) - c.y) < COIN_REACH + car.hubs[it].radius * 0.5f }
            if (hit) {
                coinsThisRun += coinValue(c.x) * map.reward
                pickedCoins += c.id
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
        out.int(nextSlot).int(slot).int(nextMap.ordinal).int(map.ordinal).int(nextCheckpoint).int(checkpoint)
        nextDesign.save(out)
        design.save(out)
        for (b in car.segments.indices) out.float(bx[b].toFloat()).float(by[b].toFloat()).float(ba[b]).float(bvx[b]).float(bvy[b]).float(bw[b])
        out.float(startX)
        for (i in car.hubs.indices) out.float(hx[i].toFloat()).float(hy[i].toFloat()).float(hvx[i]).float(hvy[i])
        out.float(fuel).float(nextCanX).float(stoppedTime).float(stuckTime).float(stalledTime).float(furthestX).float(maxX)
        out.int(fuelCans.size)
        fuelCans.forEach { out.float(it) }
        out.int(coinsThisRun).float(nextCoinX).int(coins.size)
        coins.forEach { out.float(it.x).float(it.y).int(it.id) }
        out.int(pickedCoins.size)
        pickedCoins.forEach { out.int(it) }
    }

    override fun load(input: SaveReader) {
        check(input.int() == SAVE_VERSION)
        val savedNextSlot = input.int()
        nextSlot = input.int()
        val savedNextMap = HillMap.entries[input.int()]
        nextMap = HillMap.entries[input.int()]
        val savedNextCheckpoint = input.int()
        nextCheckpoint = input.int()
        val savedNext = Design.load(input)
        nextDesign = Design.load(input)
        reset()
        nextDesign = savedNext
        nextSlot = savedNextSlot
        nextMap = savedNextMap
        nextCheckpoint = savedNextCheckpoint
        for (b in car.segments.indices) {
            bx[b] = input.float().toDouble(); by[b] = input.float().toDouble(); ba[b] = input.float()
            bvx[b] = input.float(); bvy[b] = input.float(); bw[b] = input.float()
        }
        startX = input.float()
        for (i in car.hubs.indices) {
            hx[i] = input.float().toDouble(); hy[i] = input.float().toDouble(); hvx[i] = input.float(); hvy[i] = input.float()
        }
        fuel = input.float(); nextCanX = input.float(); stoppedTime = input.float()
        stuckTime = input.float(); stalledTime = input.float(); furthestX = input.float(); maxX = input.float()
        fuelCans.clear()
        repeat(input.int()) { fuelCans += input.float() }
        coinsThisRun = input.int()
        nextCoinX = input.float()
        coins.clear()
        repeat(input.int()) { coins += Coin(input.float(), input.float(), input.int()) }
        pickedCoins.clear()
        repeat(input.int()) { pickedCoins += input.int() }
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
    /** Whether the last [penetration] call hit a cave roof. */
    private var nRoof = false

    /** How far a circle at (px, py) is inside the ground or the start wall; sets [nX], [nY]. */
    private fun penetration(wx: Double, wy: Double, r: Float): Float {
        val px = wx.toFloat()
        val py = wy.toFloat()
        var pen = -1f
        nRoof = false
        val canyon = map.canyonAt(px)
        if (canyon != null) {
            // Over a canyon: only its sheer walls (and, far below, its floor) to hit. Each wall
            // is a line from its rim straight down; push away from the nearest point on it, so
            // a wheel rolls smoothly round the rim's edge rather than being shoved.
            for (edge in listOf(canyon.first, canyon.second)) {
                val rim = map.height(edge + if (edge == canyon.first) -0.01f else 0.01f)
                val dx = px - edge
                val dy = py - min(py, rim)
                val d = sqrt(dx * dx + dy * dy)
                if (d < 1e-4f || r - d <= pen) continue
                pen = r - d; nX = dx / d; nY = dy / d
            }
        }
        val ground = map.height(px)
        // Slopes never pass 60°, so further than 2r above the ground can't touch.
        if (py - ground < 2f * r && (canyon == null || ground + r - py > pen)) {
            val s = map.slope(px)
            val len = sqrt(1f + s * s)
            nX = -s / len
            nY = 1f / len
            pen = r - (py - ground) * nY
        }
        // A cave roof: pushes down and away, the same way the ground pushes up.
        val roof = map.ceiling(px)
        if (roof - py < 2f * r) {
            val s = map.ceilingSlope(px)
            val len = sqrt(1f + s * s)
            val under = r - (roof - py) / len
            if (under > pen) {
                pen = under; nX = s / len; nY = -1f / len; nRoof = true
            }
        }
        loop?.let { l ->
            // Inside a loop the track is the circle, pushing in towards its centre. Its lower
            // quarter on the side you came in (or, once past halfway, the side you leave by)
            // is open, as on a real coaster where the track goes in and out side by side.
            val dx = l.cx - px
            val dy = l.cy - py
            val open = dy > 0f && (if (loopTurn < PI.toFloat()) dx > 0f else dx < 0f)
            val d = sqrt(dx * dx + dy * dy)
            if (!open && d > l.r - 2f * r && d > 1e-4f) {
                val into = r + d - l.r
                if (into > pen) {
                    pen = into; nX = dx / d; nY = dy / d; nRoof = false
                }
            }
        }
        val wall = WALL_X + r - px
        if (wall > pen) {
            pen = wall; nX = 1f; nY = 0f
        }
        return pen
    }

    private fun invMassAt(b: Int, rx: Float, ry: Float, nx: Float, ny: Float): Float {
        val seg = car.segments[b]
        val c = rx * ny - ry * nx
        return 1f / seg.mass + c * c / seg.inertia
    }

    /** Moves segment [b] so its point at offset (rx, ry) shifts by [lambda] / mass along n. */
    private fun shiftBody(b: Int, rx: Float, ry: Float, nx: Float, ny: Float, lambda: Float) {
        val seg = car.segments[b]
        bx[b] += nx * lambda / seg.mass
        by[b] += ny * lambda / seg.mass
        ba[b] += (rx * ny - ry * nx) * lambda / seg.inertia
    }

    private fun pushBody(b: Int, rx: Float, ry: Float, nx: Float, ny: Float, impulse: Float) {
        val seg = car.segments[b]
        bvx[b] += nx * impulse / seg.mass
        bvy[b] += ny * impulse / seg.mass
        bw[b] += (rx * ny - ry * nx) * impulse / seg.inertia
    }

    /** A contact with the ground at world x [at]. */
    private class Touch(val hub: Int, val seg: Int, val contact: Int, val nx: Float, val ny: Float, val lambda: Float, val at: Float, val roof: Boolean)

    private val touches = ArrayList<Touch>()

    /** Notices the car starting round a coaster loop, follows it round, and lets go after. */
    private fun followLoop() {
        val cx = x
        val cy = y
        val l = loop
        if (l == null) {
            val ahead = map.loopAt(cx) ?: return
            // Take hold as the front of the car reaches the loop.
            if (ahead.cx <= loopDone || cx < ahead.cx - car.span / 2f - 0.5f || cx > ahead.cx + ahead.r) return
            loop = ahead
            loopTurn = 0f
            loopAngle = kotlin.math.atan2(cy - ahead.cy, cx - ahead.cx)
            return
        }
        val a = kotlin.math.atan2(cy - l.cy, cx - l.cx)
        var d = a - loopAngle
        if (d > PI) d -= 2f * PI.toFloat() else if (d < -PI) d += 2f * PI.toFloat()
        loopTurn += d
        loopAngle = a
        when {
            // All the way round and out the bottom: back to the ordinary track.
            loopTurn > 2f * PI.toFloat() - 0.4f && cx >= l.cx - 0.5f -> {
                loopDone = l.cx
                loop = null
            }
            // Rolled back out the way it came in.
            loopTurn < -0.5f || cx < l.cx - l.r - 2f -> loop = null
        }
    }

    private fun step(controls: Boolean) {
        val h = STEP
        val driving = controls && gas && fuel > 0f && car.engineForce > 0f
        val braking = controls && brake
        val hubs = car.hubs
        val segs = car.segments
        val n = segs.size

        // Integrate.
        val px = bx.copyOf()
        val py = by.copyOf()
        val pa = ba.copyOf()
        if (!touching && (driving || braking)) {
            // Mid-air control: gas tips the nose up, brake tips it down, turning the whole
            // car about its centre of mass.
            val cx = average(bx)
            val cy = average(by)
            val dw = (if (driving) 1f else -1f) * car.airTorque / car.inertia * h
            for (b in 0 until n) {
                if (abs(bw[b] + dw) > MAX_SPIN && abs(bw[b] + dw) > abs(bw[b])) continue
                bw[b] += dw
                bvx[b] -= dw * (by[b] - cy).toFloat()
                bvy[b] += dw * (bx[b] - cx).toFloat()
            }
        }
        car.hinges.forEachIndexed { i, hinge ->
            bw[hinge.a] -= bendTorque[i] / segs[hinge.a].inertia * h
            bw[hinge.b] += bendTorque[i] / segs[hinge.b].inertia * h
        }
        val gravity = map.gravityAt(x)
        followLoop()
        for (b in 0 until n) {
            bvy[b] -= gravity * h
            bx[b] += bvx[b] * h; by[b] += bvy[b] * h; ba[b] += bw[b] * h
        }
        val phx = DoubleArray(hubs.size)
        val phy = DoubleArray(hubs.size)
        for (i in hubs.indices) {
            if (!hubs[i].sprung) continue
            hvy[i] -= gravity * h
            phx[i] = hx[i]; phy[i] = hy[i]
            hx[i] += hvx[i] * h; hy[i] += hvy[i] * h
        }

        // Flex joints: pinned together, with a springy, limited bend.
        for (hinge in car.hinges) {
            val a = hinge.a
            val b = hinge.b
            for (axis in 0..1) {
                val nx = if (axis == 0) 1f else 0f
                val ny = 1f - nx
                val arx = armX(a, hinge.pinA); val ary = armY(a, hinge.pinA)
                val qrx = armX(b, hinge.pinB); val qry = armY(b, hinge.pinB)
                val error = ((bx[b] + qrx - bx[a] - arx) * nx + (by[b] + qry - by[a] - ary) * ny).toFloat()
                val w = invMassAt(a, arx, ary, nx, ny) + invMassAt(b, qrx, qry, nx, ny)
                val lambda = -error / w
                shiftBody(b, qrx, qry, nx, ny, lambda)
                shiftBody(a, arx, ary, nx, ny, -lambda)
            }
            val w = 1f / segs[a].inertia + 1f / segs[b].inertia
            val bent = ba[b] - ba[a]
            if (bent > Blueprint.BEND_LIMIT) turnApart(hinge, -(bent - Blueprint.BEND_LIMIT) / w)
            else if (bent < -Blueprint.BEND_LIMIT) turnApart(hinge, -(bent + Blueprint.BEND_LIMIT) / w)
            turnApart(hinge, -(ba[b] - ba[a]) / (w + 1f / (hinge.stiffness * stiffen * h * h)))
        }

        // Suspension joints: each sprung wheel slides along its spring's axis only.
        for (i in hubs.indices) {
            val hub = hubs[i]
            val axis = hub.axis ?: continue
            val m = hub.part.mass
            val c = cos(ba[hub.seg])
            val s = sin(ba[hub.seg])
            val ux = c * axis.x - s * axis.y
            val uy = s * axis.x + c * axis.y
            // Sideways: rigid.
            joint(i, -uy, ux, 0f, m, h)
            // Along the axis: limits, then the spring.
            val along = ((hx[i] - restX(i)) * ux + (hy[i] - restY(i)) * uy).toFloat()
            if (along > Blueprint.TRAVEL) joint(i, ux, uy, along - Blueprint.TRAVEL, m, h, offset = true)
            else if (along < -Blueprint.DROOP) joint(i, ux, uy, along + Blueprint.DROOP, m, h, offset = true)
            joint(i, ux, uy, 1f / car.springK, m, h)
        }

        // Ground contacts.
        touches.clear()
        for (b in 0 until n) {
            segs[b].body.forEachIndexed { k, contact ->
                val rx = armX(b, contact.at)
                val ry = armY(b, contact.at)
                val pen = penetration(bx[b] + rx, by[b] + ry, contact.radius)
                if (pen > 0f) {
                    val lambda = pen / invMassAt(b, rx, ry, nX, nY)
                    shiftBody(b, rx, ry, nX, nY, lambda)
                    touches += Touch(-1, b, k, nX, nY, lambda, (bx[b] + rx).toFloat(), nRoof)
                    if (contact.placed.part == Part.SEAT) headHit = true
                }
            }
        }
        for (i in hubs.indices) {
            val hub = hubs[i]
            if (hub.sprung) {
                val pen = penetration(hx[i], hy[i], hub.radius)
                if (pen > 0f) {
                    hx[i] += nX * pen; hy[i] += nY * pen
                    touches += Touch(i, hub.seg, -1, nX, nY, pen * hub.part.mass, hx[i].toFloat(), nRoof)
                }
            } else {
                val b = hub.seg
                val rx = armX(b, hub.rest)
                val ry = armY(b, hub.rest)
                val pen = penetration(bx[b] + rx, by[b] + ry, hub.radius)
                if (pen > 0f) {
                    val lambda = pen / invMassAt(b, rx, ry, nX, nY)
                    shiftBody(b, rx, ry, nX, nY, lambda)
                    touches += Touch(i, b, -1, nX, nY, lambda, (bx[b] + rx).toFloat(), nRoof)
                }
            }
        }

        // Velocities from how far things moved.
        for (b in 0 until n) {
            bvx[b] = ((bx[b] - px[b]) / h).toFloat(); bvy[b] = ((by[b] - py[b]) / h).toFloat(); bw[b] = (ba[b] - pa[b]) / h
        }
        for (i in hubs.indices) {
            if (!hubs[i].sprung) continue
            hvx[i] = ((hx[i] - phx[i]) / h).toFloat(); hvy[i] = ((hy[i] - phy[i]) / h).toFloat()
        }

        // Flex joint damping.
        for (hinge in car.hinges) {
            val w = 1f / segs[hinge.a].inertia + 1f / segs[hinge.b].inertia
            val rel = bw[hinge.b] - bw[hinge.a]
            val j = -rel * min(1f / w, hinge.damping * h)
            bw[hinge.a] -= j / segs[hinge.a].inertia
            bw[hinge.b] += j / segs[hinge.b].inertia
        }

        // Spring damping.
        for (i in hubs.indices) {
            val hub = hubs[i]
            val axis = hub.axis ?: continue
            val b = hub.seg
            val c = cos(ba[b])
            val s = sin(ba[b])
            val ux = c * axis.x - s * axis.y
            val uy = s * axis.x + c * axis.y
            val rx = armX(b, hub.rest)
            val ry = armY(b, hub.rest)
            val rel = (hvx[i] - (bvx[b] - bw[b] * ry)) * ux + (hvy[i] - (bvy[b] + bw[b] * rx)) * uy
            val w = 1f / hub.part.mass + invMassAt(b, rx, ry, ux, uy)
            val j = -rel * min(1f / w, car.springDamping * h)
            hvx[i] += ux * j / hub.part.mass; hvy[i] += uy * j / hub.part.mass
            pushBody(b, rx, ry, ux, uy, -j)
        }

        // Grip, drive, brakes and scraping.
        var rolling = 0
        for (t in touches) if (t.hub >= 0 && !t.roof) rolling++
        groundedWheels = rolling
        touching = touches.isNotEmpty()
        for (t in touches) {
            val nx = t.nx
            val ny = t.ny
            val tx = ny
            val ty = -nx
            val b = t.seg
            val sprung = t.hub >= 0 && hubs[t.hub].sprung
            val local = if (t.hub >= 0) hubs[t.hub].rest else segs[b].body[t.contact].at
            val rx = armX(b, local)
            val ry = armY(b, local)

            fun velocity(): Pair<Float, Float> =
                if (sprung) hvx[t.hub] to hvy[t.hub] else (bvx[b] - bw[b] * ry) to (bvy[b] + bw[b] * rx)

            fun push(dx: Float, dy: Float, j: Float) {
                if (sprung) {
                    val m = hubs[t.hub].part.mass
                    hvx[t.hub] += dx * j / m; hvy[t.hub] += dy * j / m
                } else {
                    pushBody(b, rx, ry, dx, dy, j)
                }
            }

            fun invMass(dx: Float, dy: Float) = if (sprung) 1f / hubs[t.hub].part.mass else invMassAt(b, rx, ry, dx, dy)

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

            // Bodies scrape along, and so do wheels rubbing on a cave roof.
            if (t.hub < 0 || t.roof) {
                val cap = SCRAPE * map.scrapeAt(t.at) * normal
                push(tx, ty, (-vt / wt).coerceIn(-cap, cap))
                continue
            }
            val part = hubs[t.hub].part
            val grip = part.grip * map.gripAt(t.at, hubs[t.hub].chained) * map.slickGrip(part, t.at) * normal
            val share = h / rolling
            val j = when {
                driving -> {
                    val top = car.topSpeed * part.gearing * (if (hubs[t.hub].chained) Blueprint.CHAINS_SPEED else 1f)
                    if (vt < top) minOf(car.engineForce * power * share, grip, (top - vt) / wt) else 0f
                }
                braking && vt > 0.05f -> -minOf(Blueprint.BASE_BRAKE * car.totalMass * share, grip, vt / wt)
                braking && fuel > 0f && car.engineForce > 0f ->
                    if (vt > -car.reverseSpeed) -minOf(car.reverseForce * share, grip, (vt + car.reverseSpeed) / wt) else 0f
                braking -> (-vt / wt).coerceIn(-grip, grip)
                else -> -vt * ROLLING / wt
            }
            push(tx, ty, j)
            if (map.liftAt(t.at)) {
                // A roller coaster's chain lift hooks the car and hauls it up at its own pace,
                // whatever the tyres: slower cars get pulled, faster ones get held back, so
                // nobody flies off the top of the climb.
                val pull = (if (vt < LIFT_SPEED) LIFT_PULL else LIFT_HOLD) * car.totalMass * share
                push(tx, ty, ((LIFT_SPEED - vt) / wt).coerceIn(-pull, pull))
            }
            if (braking && vt > 0.05f && car.brakeGrip > 1f) {
                // Disc brakes stop harder still. Their extra pull goes through the body's
                // centre of mass, so the car doesn't tip up onto its nose and flip.
                val seg = segs[b]
                val v = bvx[b] * tx + bvy[b] * ty
                val extra = minOf((car.brakeDecel - Blueprint.BASE_BRAKE) * car.totalMass * share, (car.brakeGrip - 1f) * grip, v * seg.mass)
                if (extra > 0f) pushBody(b, 0f, 0f, tx, ty, -extra)
            }
            val drag = map.dragAt(t.at, hubs[t.hub].chained)
            if (drag > 0f) {
                // Mud and deep snow: wheels plough through, losing speed the harder they press down.
                val v = velocity().let { it.first * tx + it.second * ty }
                push(tx, ty, (-v / wt).coerceIn(-drag * normal, drag * normal))
            }
        }
    }

    /** Turns flex joint [hinge]'s two sides against each other by [lambda] (angular). */
    private fun turnApart(hinge: Blueprint.Hinge, lambda: Float) {
        ba[hinge.a] -= lambda / car.segments[hinge.a].inertia
        ba[hinge.b] += lambda / car.segments[hinge.b].inertia
    }

    /**
     * Pulls sprung hub [i] towards its rest point along (nx, ny). With [offset], [value] is
     * how far past a limit it is (solved rigidly); otherwise [value] is the compliance (0 =
     * rigid, else 1/stiffness) and the target is the rest point.
     */
    private fun joint(i: Int, nx: Float, ny: Float, value: Float, m: Float, h: Float, offset: Boolean = false) {
        val b = car.hubs[i].seg
        val rx = armX(b, car.hubs[i].rest)
        val ry = armY(b, car.hubs[i].rest)
        val tx = bx[b] + rx
        val ty = by[b] + ry
        val error: Float
        val compliance: Float
        if (offset) {
            error = value; compliance = 0f
        } else {
            error = ((hx[i] - tx) * nx + (hy[i] - ty) * ny).toFloat(); compliance = value
        }
        val w = 1f / m + invMassAt(b, rx, ry, nx, ny)
        val lambda = -error / (w + compliance / (h * h))
        hx[i] += nx * lambda / m; hy[i] += ny * lambda / m
        shiftBody(b, rx, ry, nx, ny, -lambda)
    }

    private fun spawnPickups() {
        while (nextCanX < x + 250f) {
            // Never over a canyon: put it on the far side.
            fuelCans += map.canyonAt(nextCanX)?.let { it.second + 3f } ?: nextCanX
            nextCanX += CAN_SPACING * map.sceneryAt(nextCanX).fuelSpacing
        }
        // Coins come in little arcs that follow the ground.
        while (nextCoinX < x + 250f) {
            val group = ((nextCoinX - FIRST_COIN) / COIN_SPACING).roundToInt()
            for (i in 0 until COINS_PER_GROUP) {
                val id = group * COINS_PER_GROUP + i
                if (coinTaken(map, id)) continue
                val cx = nextCoinX + i * 1.5f
                val lift = 1.3f + 0.5f * sin(i / (COINS_PER_GROUP - 1f) * PI.toFloat())
                coins += Coin(cx, map.surface(cx) + lift, id)
            }
            nextCoinX += COIN_SPACING
        }
    }

    /** A coin on the road. [id] counts coins from the map's start, so taken ones stay taken. */
    data class Coin(val x: Float, val y: Float, val id: Int)

    companion object {
        private const val SAVE_VERSION = 10
        /** Practice runs can start every this many metres. */
        const val CHECKPOINT = 50

        /**
         * Where to drop a car for the checkpoint at [metres]: the flattest spot up to 25 m before
         * it, so the car lands steady. If that whole stretch is over or beside a canyon (they get
         * up to 34 m wide), it looks up to 45 m back instead.
         */
        fun checkpointSpot(map: HillMap, metres: Int): Float {
            val at = START_X + metres
            // Flat matters most; among flat enough spots, the nearest wins.
            fun score(x: Float) =
                (-12..12).maxOf { if (map.gap(x + it * 0.25f)) 99f else abs(map.slope(x + it * 0.25f)) } + (at - x) * 0.01f
            val near = (0..100).map { at - it * 0.25f }.minBy(::score)
            return if (score(near) < 99f) near else (101..180).map { at - it * 0.25f }.minBy(::score)
        }
        private const val STALL_LIMIT = 6f
        private const val SETTLE_STEPS = 720
        const val START_X = 0f
        private const val WALL_X = -6f
        private const val STEP = 1f / 480f
        private const val MAX_STEPS = 24
        /** Seconds off the pedals before offering to end the run. */
        private const val IDLE_HINT = 3f
        /** The lowest power a throttle can be turned down to. */
        const val MIN_THROTTLE = 0.2f
        /** How fast a roller coaster's chain lift hauls cars up, in m/s. */
        const val LIFT_SPEED = 3f
        /** How hard the chain lift can pull, in m/s² of the whole car. */
        private const val LIFT_PULL = 14f
        /** How hard the chain lift slows a car that hits it too fast, in m/s². */
        private const val LIFT_HOLD = 40f
        private const val MAX_SPIN = 7f
        private const val SCRAPE = 0.6f
        private const val ROLLING = 0.00015f
        private const val FIRST_CAN = 140f
        private const val CAN_SPACING = 160f
        private const val FIRST_COIN = 20f
        private const val COIN_SPACING = 30f
        const val COINS_PER_GROUP = 5
        /** Metres per coin of the run bonus. */
        const val BONUS_METRES = 5
        private const val COIN_REACH = 0.9f

        /** Coins are worth more the further out they are. */
        fun coinValue(x: Float) = 1 + (x / 400f).toInt()

        /** Ground height at [x] on [map]. */
        fun terrainHeight(x: Float, map: HillMap = HillMap.MEADOW) = map.height(x)
    }
}
