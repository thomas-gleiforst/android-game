package com.thomasgleiforst.androidgame.tollbridge

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * What bridges are made of. [cost] and [mass] (tonnes) are per cell of length, [strength] is the
 * push in tonnes that snaps a piece, and [reach] the longest single piece in cells.
 */
enum class Material(val title: String, val cost: Int, val strength: Float, val mass: Float, val reach: Float) {
    ROAD("Road", 100, 10f, 0.12f, 1.5f),
    HIGHWAY("Highway", 200, 40f, 0.20f, 1.5f),
    WOOD("Wood", 50, 12f, 0.06f, 1.5f),
    STEEL("Steel", 140, 40f, 0.14f, 2.3f),
    /** Only pulls: it goes slack when pushed. */
    CABLE("Cable", 70, 30f, 0.03f, 4.6f);

    /** Whether vehicles can drive on it. */
    val isRoad get() = this == ROAD || this == HIGHWAY

    /** The share of [strength] it has when pulled. Roads crack easily, so they can't just hang across a gorge. */
    val pull get() = if (isRoad) 0.3f else 1f
}

/** A joint's place on the building grid: cells right of the left bank and above the road. */
data class Spot(val x: Int, val y: Int)

/** One piece between two joints. [peak] is the most strain it took in the last crossing, 1 being its limit. */
class Piece(val a: Spot, val b: Spot, val material: Material, var peak: Float = 0f) {
    val length = hypot((b.x - a.x).toFloat(), (b.y - a.y).toFloat())
    val cost = costOf(material, length)

    fun joins(p: Spot, q: Spot) = (a == p && b == q) || (a == q && b == p)
    fun copy(material: Material = this.material, peak: Float = this.peak) = Piece(a, b, material, peak)

    companion object {
        /** Rounded to whole fives, so the prices read well. */
        fun costOf(material: Material, length: Float) = (material.cost * length / 5f + 0.5f).toInt() * 5
    }
}

/** Vehicles by weight. Sizes are in cells; [axles] are the wheels' places from the middle. */
enum class Vehicle(val title: String, val upTo: Float, val length: Float, val height: Float, val wheel: Float, val speed: Float, val axles: List<Float>) {
    CAR("Car", 2.6f, 1.15f, 0.42f, 0.14f, 2.6f, listOf(-0.36f, 0.36f)),
    VAN("Ice cream van", 5.5f, 1.35f, 0.68f, 0.15f, 2.4f, listOf(-0.42f, 0.42f)),
    BUS("Bus", 11f, 2.3f, 0.8f, 0.17f, 2.2f, listOf(-0.7f, 0.75f)),
    ELEPHANT("Elephant transport", 22f, 2.5f, 0.85f, 0.18f, 2.0f, listOf(-0.95f, -0.5f, 0.85f)),
    TANKER("Tanker", 45f, 3.2f, 0.85f, 0.18f, 2.0f, listOf(-1.25f, -0.8f, 0.45f, 1.2f)),
    DUMPER("Giant dump truck", 90f, 2.9f, 1.3f, 0.34f, 1.8f, listOf(-0.95f, -0.15f, 0.95f)),
    ROCKET("Rocket transporter", Float.MAX_VALUE, 4.4f, 1.0f, 0.2f, 1.6f, listOf(-1.8f, -1.1f, -0.4f, 0.4f, 1.1f, 1.8f));

    companion object {
        fun of(tonnes: Float) = entries.first { tonnes <= it.upTo }
    }
}

/**
 * One vehicle driving over one bridge. The bridge is springs between joints, and the vehicle a
 * rigid body on wheels that push down on the road. Everything moves in small fixed steps, so the
 * same bridge and weight always give the same result. Lengths are in cells, y is up, masses in tonnes.
 */
class Crossing(val gorge: Gorge, pieces: List<Piece>, val tonnes: Float) {
    enum class Result { DRIVING, CROSSED, FELL, STUCK }

    /** A piece while it's under load. */
    inner class Strut(val piece: Piece, val a: Int, val b: Int) {
        private val cap = piece.material.strength * G
        private val stiff = cap / (STRETCH * piece.length)
        private val damp = 0.25f * sqrt(stiff * 0.3f)
        /** The push (below 0) or pull as a share of what the piece can take. */
        var strain = 0f
            private set
        var peak = 0f
            private set
        /** Seconds into the crossing when it snapped, or below 0. */
        var brokeAt = -1f
        val broken get() = brokeAt >= 0f

        fun pull() {
            val dx = x[b] - x[a]
            val dy = y[b] - y[a]
            val now = max(hypot(dx, dy), 0.01f)
            val stretch = now - piece.length
            val slack = piece.material == Material.CABLE && stretch <= 0f
            // Smoothed a little, so the jolt of a wheel crossing a joint doesn't snap anything by itself.
            val load = if (slack) 0f else stiff * stretch / if (stretch > 0f) cap * piece.material.pull else cap
            strain += (load - strain) * (STEP / 0.04f)
            peak = max(peak, abs(strain))
            if (abs(strain) > 1f) {
                brokeAt = time
                breaks++
                return
            }
            if (slack) return
            val nx = dx / now
            val ny = dy / now
            val force = stiff * stretch + damp * ((vx[b] - vx[a]) * nx + (vy[b] - vy[a]) * ny)
            push(a, force * nx, force * ny)
            push(b, -force * nx, -force * ny)
        }
    }

    private val spots: List<Spot>
    val struts: List<Strut>
    private val roads: List<Strut>

    // Joints.
    val x: FloatArray
    val y: FloatArray
    private val vx: FloatArray
    private val vy: FloatArray
    private val fx: FloatArray
    private val fy: FloatArray
    private val mass: FloatArray
    private val fixed: BooleanArray

    // The vehicle: where its middle is, how it's turned, and how that changes.
    val vehicle = Vehicle.of(tonnes)
    var carX = -vehicle.length / 2f - 1.3f
        private set
    var carY = vehicle.height / 2f + vehicle.wheel
        private set
    var carAngle = 0f
        private set
    private var carVx = vehicle.speed
    private var carVy = 0f
    private var carSpin = 0f
    private val inertia = tonnes * (vehicle.length * vehicle.length + vehicle.height * vehicle.height) / 12f
    private var carFx = 0f
    private var carFy = 0f
    private var carTurn = 0f

    var time = 0f
        private set
    var breaks = 0
        private set
    var result = Result.DRIVING
        private set
    private var furthest = carX
    private var furthestAt = 0f
    private var spare = 0f

    init {
        val anchors = gorge.anchors
        spots = (pieces.flatMap { listOf(it.a, it.b) } + Spot(0, 0) + Spot(gorge.gap, 0)).distinct()
        val index = spots.withIndex().associate { (i, s) -> s to i }
        struts = pieces.map { Strut(it, index.getValue(it.a), index.getValue(it.b)) }
        roads = struts.filter { it.piece.material.isRoad }
        x = FloatArray(spots.size) { spots[it].x.toFloat() }
        y = FloatArray(spots.size) { spots[it].y.toFloat() }
        vx = FloatArray(spots.size); vy = FloatArray(spots.size)
        fx = FloatArray(spots.size); fy = FloatArray(spots.size)
        // A joint weighs a little itself, which also keeps the springs steady.
        mass = FloatArray(spots.size) { 0.1f }
        for (s in struts) {
            val half = s.piece.material.mass * s.piece.length / 2f
            mass[s.a] += half
            mass[s.b] += half
        }
        fixed = BooleanArray(spots.size) { spots[it] in anchors }
    }

    /** The joint at [spot], or -1. */
    fun joint(spot: Spot) = spots.indexOf(spot)

    val peak get() = struts.maxOfOrNull { it.peak } ?: 0f

    fun advance(dt: Float) {
        spare += dt
        while (spare >= STEP) {
            step()
            spare -= STEP
        }
    }

    /** Runs until the vehicle is over or has failed, or until a piece snaps if [stopAtBreak]. */
    fun finish(stopAtBreak: Boolean = false): Result {
        while (result == Result.DRIVING && !(stopAtBreak && breaks > 0)) step()
        return result
    }

    private fun push(i: Int, px: Float, py: Float) {
        fx[i] += px
        fy[i] += py
    }

    private fun step() {
        time += STEP
        // The bridge takes up its own weight gently at the start.
        val g = G * min(1f, time / 0.5f)
        for (i in x.indices) { fx[i] = 0f; fy[i] = -mass[i] * g }
        for (s in struts) if (!s.broken) s.pull()

        carFx = 0f; carFy = -tonnes * G; carTurn = 0f
        val c = cos(carAngle)
        val s = sin(carAngle)
        val down = -vehicle.height / 2f
        for (ox in vehicle.axles) touch(ox * c - down * s, ox * s + down * c, vehicle.wheel, drives = true)
        // The corners of the body, for when it tips over.
        for (k in 0 until 4) {
            val ox = if (k < 2) -vehicle.length / 2f else vehicle.length / 2f
            val oy = if (k % 2 == 0) down else -down
            touch(ox * c - oy * s, ox * s + oy * c, 0.05f, drives = false)
        }

        for (i in x.indices) if (!fixed[i]) {
            val drag = 1f - (if (y[i] < WATER) 4f else 0.6f) * STEP
            vx[i] = (vx[i] + fx[i] / mass[i] * STEP) * drag
            vy[i] = (vy[i] + fy[i] / mass[i] * STEP) * drag
            x[i] += vx[i] * STEP
            y[i] += vy[i] * STEP
        }
        val drag = 1f - (if (carY < WATER) 4f else 0f) * STEP
        carVx = (carVx + carFx / tonnes * STEP) * drag
        carVy = (carVy + carFy / tonnes * STEP) * drag
        carSpin = (carSpin + carTurn / inertia * STEP) * (1f - 1.5f * STEP)
        carX += carVx * STEP
        carY += carVy * STEP
        carAngle += carSpin * STEP

        if (result != Result.DRIVING) return
        if (carX > furthest + 0.25f) { furthest = carX; furthestAt = time }
        when {
            carX > gorge.gap + vehicle.length / 2f + 0.2f -> result = Result.CROSSED
            carY < WATER -> result = Result.FELL
            time - furthestAt > 4f -> result = Result.STUCK
        }
    }

    // What the last call to near() found.
    private var depth = 0f
    private var along = 0f
    private var nx = 0f
    private var ny = 0f

    /** How deep a circle sinks into the line from a to b, if deeper than [depth]. */
    private fun near(px: Float, py: Float, r: Float, ax: Float, ay: Float, bx: Float, by: Float): Boolean {
        val dx = bx - ax
        val dy = by - ay
        val t = (((px - ax) * dx + (py - ay) * dy) / max(dx * dx + dy * dy, 1e-4f)).coerceIn(0f, 1f)
        val ox = px - ax - t * dx
        val oy = py - ay - t * dy
        val d = hypot(ox, oy)
        if (r - d <= depth || d < 1e-4f) return false
        depth = r - d; along = t; nx = ox / d; ny = oy / d
        return true
    }

    /** Pushes the vehicle off whatever the circle at [rx], [ry] from its middle touches, and the bridge the other way. */
    private fun touch(rx: Float, ry: Float, r: Float, drives: Boolean) {
        val px = carX + rx
        val py = carY + ry
        depth = 0f
        var on: Strut? = null
        // The ground on both banks, and the cliffs below it.
        val edge = gorge.gap.toFloat()
        var hit = near(px, py, r, -FAR, 0f, 0f, 0f) or near(px, py, r, edge, 0f, edge + FAR, 0f) or
            near(px, py, r, 0f, 0f, 0f, -FAR) or near(px, py, r, edge, 0f, edge, -FAR)
        for (road in roads) if (!road.broken && near(px, py, r, x[road.a], y[road.a], x[road.b], y[road.b])) {
            on = road
            hit = true
        }
        if (!hit) return
        val share = tonnes / vehicle.axles.size
        val t = along
        var velX = carVx - carSpin * ry
        var velY = carVy + carSpin * rx
        if (on != null) {
            velX -= vx[on.a] * (1f - t) + vx[on.b] * t
            velY -= vy[on.a] * (1f - t) + vy[on.b] * t
        }
        val stiff = share * G / SINK
        val normal = stiff * depth - sqrt(stiff * share) * (velX * nx + velY * ny)
        if (normal <= 0f) return
        // Along the road, to the right when it's flat.
        val tx = ny
        val ty = -nx
        val slide = velX * tx + velY * ty
        val grip = if (drives) 0.9f else 0.3f
        val wanted = if (drives) vehicle.speed - slide else -slide
        val drive = (wanted * share * 6f).coerceIn(-grip * normal, grip * normal)
        val forceX = normal * nx + drive * tx
        val forceY = normal * ny + drive * ty
        carFx += forceX
        carFy += forceY
        carTurn += rx * forceY - ry * forceX
        if (on != null) {
            push(on.a, -forceX * (1f - t), -forceY * (1f - t))
            push(on.b, -forceX * t, -forceY * t)
        }
    }

    companion object {
        /** A cell is about 3 metres. */
        const val G = 3.3f
        const val STEP = 1f / 720f
        /** How far a piece stretches, as a share of its length, before it snaps. */
        private const val STRETCH = 0.012f
        /** How far tyres squash under the vehicle's weight. */
        const val SINK = 0.04f
        const val WATER = -3.7f
        private const val FAR = 30f
    }
}
