package com.thomasgleiforst.androidgame.hillrider

import com.thomasgleiforst.androidgame.common.SaveReader
import com.thomasgleiforst.androidgame.common.SaveWriter

/** A point in metres. */
data class P(val x: Float, val y: Float)

/** What a part does once the car is built. */
enum class Role { FRAME, SEAT, ENGINE, TANK, GYRO, SPRING, WHEEL, TREAD, HINGE, GEARBOX, CONTROL, CHAINS, BRAKES }

/**
 * Everything you can put on the build grid. Each part fills one [CELL]-sized square; wheels
 * are centred on their square and may be bigger than it.
 *
 * Only ever append to this list: saved cars refer to parts by position.
 */
enum class Part(
    val title: String,
    val price: Int,
    /** Build points it uses up; the car's total must fit the garage's build limit. */
    val cost: Int,
    /** kg */
    val mass: Float,
    val role: Role,
    val color: Long,
    val blurb: String,
    /** Wheels and treads: radius in metres. */
    val radius: Float = 0f,
    /** Wheels and treads: how hard the tyre can push before it slips. */
    val grip: Float = 1f,
    /** Wheels and treads: multiplies the engines' top speed. */
    val gearing: Float = 1f,
    /** Engines: driving force in newtons. */
    val force: Float = 0f,
    /** Engines: top speed in m/s. */
    val topSpeed: Float = 0f,
    /** Engines: fuel used per second of throttle, in tank units. */
    val burn: Float = 0f,
    /** Can be turned in 90° steps. */
    val turns: Boolean = false,
    /** Wheels: smooth racing rubber that loses grip in mud and snow (see [HillMap.slickGrip]). */
    val slick: Boolean = false,
) {
    BLOCK("Block", 0, 3, 40f, Role.FRAME, 0xFFE53935, "Sturdy body panel"),
    SEAT("Driver", 0, 0, 70f, Role.SEAT, 0xFF5C6BC0, "Exactly one. Crash if their head hits the ground"),
    ENGINE("Engine", 0, 8, 80f, Role.ENGINE, 0xFF607D8B, "Drives every wheel", force = 3000f, topSpeed = 17f, burn = 1f),
    TANK("Fuel tank", 0, 4, 30f, Role.TANK, 0xFFFFA000, "More driving between cans"),
    SMALL_WHEEL("Small wheel", 0, 3, 15f, Role.WHEEL, 0xFF263238, "Light and cheap", radius = 0.35f, gearing = 0.9f),
    WEDGE("Wedge", 30, 2, 25f, Role.FRAME, 0xFFE53935, "Slope for noses and tails. Tap to turn", turns = true),
    STRUT("Strut", 60, 1, 8f, Role.FRAME, 0xFFB0BEC5, "Very light link for reaching out"),
    SPRING("Spring", 100, 3, 10f, Role.SPRING, 0xFF9CCC65, "Put between the body and a wheel for suspension"),
    BIG_WHEEL("Big wheel", 150, 5, 25f, Role.WHEEL, 0xFF263238, "Rolls over bumps", radius = 0.55f),
    GYRO("Gyro", 200, 6, 20f, Role.GYRO, 0xFF26C6DA, "Tilt faster in the air"),
    OFFROAD_WHEEL("Off-road wheel", 300, 7, 32f, Role.WHEEL, 0xFF4E342E, "Grips steep hills", radius = 0.6f, grip = 1.45f, gearing = 0.95f),
    TURBO("Turbo engine", 500, 14, 110f, Role.ENGINE, 0xFF8E24AA, "Fast and thirsty", force = 4300f, topSpeed = 26f, burn = 1.7f),
    TREAD("Tank tread", 650, 3, 22f, Role.TREAD, 0xFF37474F, "Lay in a row. Huge grip, slow", radius = 0.27f, grip = 1.7f, gearing = 0.7f),
    MONSTER_WHEEL("Monster wheel", 1000, 12, 60f, Role.WHEEL, 0xFF212121, "Enormous", radius = 0.95f, grip = 1.2f, gearing = 1.05f),
    FLEX("Flex joint", 250, 4, 12f, Role.HINGE, 0xFFFFB74D, "Links left and right so the car can bend. Tap to set how stiff", turns = true),
    REVERSE_GEAR("Reverse gear", 120, 3, 15f, Role.GEARBOX, 0xFF00897B, "Stronger, faster reversing. Up to 3 help"),
    THROTTLE("Throttle", 80, 2, 6f, Role.CONTROL, 0xFFFDD835, "Adds a power slider: ease off to save fuel"),
    /** Not placed on its own: put on a wheel, which then has [Placed.chained] set. */
    SNOW_CHAINS("Snow chains", 400, 2, 0f, Role.CHAINS, 0xFF90A4AE, "Drop on a wheel to fit. Some grip on ice, less drag in snow and mud, a bit slower"),
    DISC_BRAKES("Disc brakes", 150, 2, 10f, Role.BRAKES, 0xFFEF6C00, "Stop much shorter, even downhill. Up to 2 help"),
    TRACK_TIRE("Track tire", 450, 6, 20f, Role.WHEEL, 0xFF212121, "Sticky racing slick. Fast and grippy on dry ground, slides in mud and snow", radius = 0.5f, grip = 1.3f, gearing = 1.25f, slick = true);

    val isWheel get() = role == Role.WHEEL
    val rolls get() = role == Role.WHEEL || role == Role.TREAD

    companion object {
        /** Grid square size in metres. */
        const val CELL = 0.5f
    }
}

/** A part on the build grid. Column 0 is the back of the car, row 0 the bottom. */
data class Placed(val col: Int, val row: Int, val part: Part, val turn: Int = 0) {
    /** A wheel with snow chains on (kept in its [turn], which wheels don't otherwise use). */
    val chained get() = part.isWheel && turn == 1

    /** Centre in metres from the grid's bottom-left corner. */
    val center get() = P((col + 0.5f) * Part.CELL, (row + 0.5f) * Part.CELL)

    /** Wedge corners in metres relative to [center]; the wedge leaves out corner [turn]. */
    fun wedgeCorners(): List<P> {
        val h = Part.CELL / 2f
        val corners = listOf(P(-h, -h), P(h, -h), P(h, h), P(-h, h))
        return corners.filterIndexed { i, _ -> i != turn % 4 }
    }
}

/** A car as built in the garage: which part sits in which grid square. */
data class Design(val parts: List<Placed>) {

    private val byCell = parts.associateBy { it.col to it.row }

    fun at(col: Int, row: Int): Placed? = byCell[col to row]

    /**
     * Returns a copy with [placed] put down, replacing what was there. Only one driver.
     * Snow chains only go on a wheel, and putting them on a chained wheel takes them off.
     */
    fun with(placed: Placed): Design {
        if (placed.part == Part.SNOW_CHAINS) {
            val wheel = at(placed.col, placed.row)?.takeIf { it.part.isWheel } ?: return this
            return with(wheel.copy(turn = if (wheel.chained) 0 else 1))
        }
        val rest = parts.filter {
            !(it.col == placed.col && it.row == placed.row) && !(placed.part == Part.SEAT && it.part == Part.SEAT)
        }
        return Design(sorted(rest + placed))
    }

    /** Build points used. */
    val cost get() = parts.sumOf { it.part.cost + if (it.chained) Part.SNOW_CHAINS.cost else 0 }

    fun without(col: Int, row: Int) = Design(parts.filter { it.col != col || it.row != row })

    fun turned(col: Int, row: Int): Design {
        val p = at(col, row) ?: return this
        if (!p.part.turns) return this
        return with(p.copy(turn = (p.turn + 1) % 4))
    }

    /** Parts that aren't joined to the driver, directly or through other parts. */
    fun loose(): Set<Placed> {
        val seat = parts.firstOrNull { it.part == Part.SEAT } ?: return parts.toSet()
        val seen = mutableSetOf(seat)
        val queue = ArrayDeque(listOf(seat))
        while (queue.isNotEmpty()) {
            val p = queue.removeFirst()
            for ((dc, dr) in NEIGHBOURS) {
                val n = at(p.col + dc, p.row + dr) ?: continue
                if (n in seen || !joins(p, n)) continue
                seen += n
                queue += n
            }
        }
        return parts.toSet() - seen
    }

    /** Why this car can't be driven yet, in words for the player. Empty when it's ready. */
    fun problems(): List<String> = buildList {
        if (parts.none { it.part == Part.SEAT }) add("Place the driver")
        if (parts.none { it.part.role == Role.ENGINE }) add("Add an engine")
        if (parts.none { it.part.rolls }) add("Add wheels or treads")
        val loose = loose()
        if (parts.any { it.part == Part.SEAT } && loose.isNotEmpty()) {
            add(if (loose.size == 1) "1 part isn't attached" else "${loose.size} parts aren't attached")
        }
    }

    fun save(out: SaveWriter) {
        out.int(parts.size)
        parts.forEach { out.int(it.col).int(it.row).int(it.part.ordinal).int(it.turn) }
    }

    /** Packs each part into one int, for storage that only holds ints. */
    fun encode(): List<Int> = parts.map { it.col or (it.row shl 5) or (it.part.ordinal shl 10) or (it.turn shl 16) }

    companion object {
        val NEIGHBOURS = listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)

        /**
         * Wheels hang off what they touch; two wheels side by side aren't joined. A flex joint
         * only links what's to its left and right, and doesn't hold wheels.
         */
        fun joins(a: Placed, b: Placed): Boolean {
            if (a.part.isWheel && b.part.isWheel) return false
            if (a.part == Part.FLEX || b.part == Part.FLEX) return a.row == b.row && !a.part.isWheel && !b.part.isWheel
            return true
        }

        private fun sorted(list: List<Placed>) = list.sortedWith(compareBy({ it.row }, { it.col }))

        fun of(parts: List<Placed>) = Design(sorted(parts.filter { it.part != Part.SNOW_CHAINS }))

        fun load(input: SaveReader) = of(List(input.int()) {
            Placed(input.int(), input.int(), Part.entries[input.int()], input.int())
        })

        fun decode(codes: List<Int>) = of(codes.mapNotNull { c ->
            val part = Part.entries.getOrNull((c shr 10) and 63) ?: return@mapNotNull null
            Placed(c and 31, (c shr 5) and 31, part, (c shr 16) and 3)
        })

        /** The car everyone starts with. */
        val STARTER = of(
            listOf(
                Placed(0, 0, Part.SMALL_WHEEL),
                Placed(5, 0, Part.SMALL_WHEEL),
                Placed(0, 1, Part.BLOCK),
                Placed(1, 1, Part.TANK),
                Placed(2, 1, Part.BLOCK),
                Placed(3, 1, Part.ENGINE),
                Placed(4, 1, Part.BLOCK),
                Placed(5, 1, Part.BLOCK),
                Placed(2, 2, Part.SEAT),
            )
        )
    }
}

/**
 * A [Design] turned into what the physics needs. Parts bolted together form a rigid
 * [Segment]; flex joints split the car into several segments, pinned together at each joint
 * with a springy bend ([Hinge]). Wheels hung from springs move on their own.
 *
 * Contact and hub positions are in metres relative to their segment's centre of mass, at rest.
 */
class Blueprint(val design: Design) {

    /** Flex joint settings, picked by tapping the joint (stored in its turn). */
    enum class Flex(val title: String, val hertz: Float, val strength: Int) {
        SOFT("Soft", 0.6f, 2), MEDIUM("Medium", 1.2f, 3), STIFF("Stiff", 2.4f, 4), FLOPPY("Floppy", 0.25f, 1),
    }

    /** A point of a rigid segment that can touch the ground. */
    class Contact(val at: P, val radius: Float, val placed: Placed)

    /** One rigid piece of the car. [com] is its centre of mass in grid metres. */
    class Segment(val mass: Float, val inertia: Float, val com: P, val body: List<Contact>)

    /**
     * A wheel or tread square on segment [seg]. [axis] (unit, pointing from the wheel to its
     * spring) is set for sprung wheels, which move on their own; others are bolted on.
     */
    class Hub(val placed: Placed, val seg: Int, val rest: P, val axis: P?) {
        val part get() = placed.part
        val radius get() = part.radius
        val sprung get() = axis != null
        val chained get() = placed.chained
    }

    /** A flex joint pinning segments [a] and [b] together; pins in each one's own frame. */
    class Hinge(val placed: Placed, val a: Int, val b: Int, val pinA: P, val pinB: P, val stiffness: Float, val damping: Float)

    val segments: List<Segment>
    val hubs: List<Hub>
    val hinges: List<Hinge>
    /** The segment the driver sits in. */
    val seatSegment: Int
    /** Mass of the rigid segments (sprung wheels not included) and of everything. */
    val mass: Float
    val totalMass: Float
    /** Moment of inertia of the whole car about its centre of mass, as built. */
    val inertia: Float
    val engineForce: Float
    val topSpeed: Float
    /** Seconds of driving with one standard engine. */
    val fuelCapacity: Float
    /** Tank units per second at full throttle. */
    val burnRate: Float
    /** N·m available to tilt the car in the air. */
    val airTorque: Float
    /** True if the car has a throttle, so the driver can turn the power down. */
    val hasThrottle: Boolean
    /** Brake force per kg of car (m/s²) and how much harder tyres can bite while braking. */
    val brakeDecel: Float
    val brakeGrip: Float
    /** Force (N) and top speed (m/s) going backwards. */
    val reverseForce: Float
    val reverseSpeed: Float
    /** Spring stiffness (N/m) and damping (N·s/m) for sprung wheels. */
    val springK: Float
    val springDamping: Float
    /** Width of the whole car in metres, wheels included. */
    val span: Float
    val seat: Placed?

    init {
        val attached = (design.parts - design.loose()).toSet()
        seat = attached.firstOrNull { it.part == Part.SEAT }

        // Which wheels hang on springs: those touching nothing but springs.
        val axes = mutableMapOf<Placed, P>()
        for (w in attached.filter { it.part.isWheel }) {
            val around = Design.NEIGHBOURS.mapNotNull { (dc, dr) -> design.at(w.col + dc, w.row + dr)?.let { (dc to dr) to it } }
                .filter { it.second in attached && Design.joins(w, it.second) }
            if (around.isNotEmpty() && around.all { it.second.part == Part.SPRING }) {
                // Prefer a spring above the wheel.
                val (d, _) = around.maxBy { it.first.second }
                axes[w] = P(d.first.toFloat(), d.second.toFloat())
            }
        }

        // Split the bolted-together parts into segments, cutting at flex joints.
        val rigid = attached.filter { it !in axes }
        val segOf = mutableMapOf<Placed, Int>()
        var count = 0
        for (start in rigid) {
            if (start in segOf || start.part == Part.FLEX) continue
            segOf[start] = count
            val queue = ArrayDeque(listOf(start))
            while (queue.isNotEmpty()) {
                val p = queue.removeFirst()
                for ((dc, dr) in Design.NEIGHBOURS) {
                    val n = design.at(p.col + dc, p.row + dr) ?: continue
                    if (n !in attached || n in axes || n in segOf || n.part == Part.FLEX || !Design.joins(p, n)) continue
                    segOf[n] = count
                    queue += n
                }
            }
            count++
        }
        // Each flex joint rides on the segment to its left (or right, if nothing's left).
        val flexes = rigid.filter { it.part == Part.FLEX }
        val sides = flexes.associateWith { f ->
            val l = design.at(f.col - 1, f.row)?.takeIf { it in segOf && Design.joins(f, it) }?.let { segOf[it] }
            val r = design.at(f.col + 1, f.row)?.takeIf { it in segOf && Design.joins(f, it) }?.let { segOf[it] }
            l to r
        }
        for (f in flexes) {
            val (l, r) = sides.getValue(f)
            segOf[f] = l ?: r ?: count++
        }
        if (count == 0) count = 1

        val members = List(count) { i -> rigid.filter { segOf[it] == i } }
        val coms = members.map { list ->
            var m = 0f; var mx = 0f; var my = 0f
            for (p in list) {
                val c = massCentre(p)
                m += p.part.mass; mx += p.part.mass * c.x; my += p.part.mass * c.y
            }
            if (m <= 0f) P(0f, 0f) to 1f else P(mx / m, my / m) to m
        }
        segments = members.mapIndexed { i, list ->
            val (com, m) = coms[i]
            Segment(m, maxOf(inertiaAbout(list, com), 1f), com, list.filter { !it.part.rolls }.map { p ->
                val c = massCentre(p)
                Contact(P(c.x - com.x, c.y - com.y), contactRadius(p.part), p)
            })
        }
        seatSegment = seat?.let { segOf[it] } ?: 0

        hubs = attached.filter { it.part.rolls }.map { p ->
            val axis = axes[p]
            val seg = if (axis != null) {
                segOf[design.at(p.col + axis.x.toInt(), p.row + axis.y.toInt())] ?: 0
            } else {
                segOf[p] ?: 0
            }
            val com = segments[seg].com
            Hub(p, seg, P(p.center.x - com.x, p.center.y - com.y), axis)
        }

        mass = segments.sumOf { it.mass.toDouble() }.toFloat()
        totalMass = mass + axes.keys.sumOf { it.part.mass.toDouble() }.toFloat()
        val allCom = P(
            segments.sumOf { (it.com.x * it.mass).toDouble() }.toFloat() / mass,
            segments.sumOf { (it.com.y * it.mass).toDouble() }.toFloat() / mass,
        )
        inertia = maxOf(inertiaAbout(rigid, allCom), 1f)

        hinges = flexes.mapNotNull { f ->
            val (l, r) = sides.getValue(f)
            if (l == null || r == null || l == r) return@mapNotNull null
            val a = segments[l]
            val b = segments[r]
            val pinA = P(f.center.x - a.com.x, f.center.y - a.com.y)
            val pinB = P(f.center.x - b.com.x, f.center.y - b.com.y)
            // Each side's inertia about the pin, combined, sets how springy the bend is.
            val ia = a.inertia + a.mass * (pinA.x * pinA.x + pinA.y * pinA.y)
            val ib = b.inertia + b.mass * (pinB.x * pinB.x + pinB.y * pinB.y)
            val reduced = ia * ib / (ia + ib)
            val rate = flexRate(f)
            val k = reduced * rate * rate
            Hinge(f, l, r, pinA, pinB, k, 2f * 0.5f * kotlin.math.sqrt(k * reduced))
        }

        val engines = attached.filter { it.part.role == Role.ENGINE }
        engineForce = engines.sumOf { it.part.force.toDouble() }.toFloat()
        topSpeed = (engines.maxOfOrNull { it.part.topSpeed } ?: 0f) + 1.5f * (engines.size - 1).coerceIn(0, 4)
        burnRate = engines.sumOf { it.part.burn.toDouble() }.toFloat()
        fuelCapacity = 8f + 20f * attached.count { it.part == Part.TANK }
        airTorque = 800f + 1400f * attached.count { it.part == Part.GYRO }
        hasThrottle = attached.any { it.part == Part.THROTTLE }
        val gears = attached.count { it.part == Part.REVERSE_GEAR }.coerceAtMost(MAX_REVERSE_GEARS)
        reverseForce = engineForce * (BASE_REVERSE + REVERSE_PER_GEAR * gears)
        reverseSpeed = 5f + 2.5f * gears
        val brakes = attached.count { it.part == Part.DISC_BRAKES }.coerceAtMost(MAX_BRAKES)
        brakeDecel = BASE_BRAKE + BRAKE_PER_PART * brakes
        brakeGrip = 1f + BRAKE_GRIP_PER_PART * brakes

        val wheelCount = maxOf(1, hubs.size)
        val supported = totalMass / wheelCount
        springK = supported * 160f // about 2 Hz
        springDamping = 2f * 0.45f * kotlin.math.sqrt(springK * supported)

        var minX = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        for (p in attached) {
            val r = if (p.part.rolls) p.part.radius else Part.CELL / 2f
            minX = minOf(minX, p.center.x - r); maxX = maxOf(maxX, p.center.x + r)
        }
        span = if (attached.isEmpty()) 1f else maxX - minX
    }

    companion object {
        /** How far a sprung wheel can push up into its spring, and drop below rest. */
        const val TRAVEL = 0.3f
        const val DROOP = 0.12f
        /** How far a flex joint bends either way, in radians, and its springiness (rad/s). */
        const val BEND_LIMIT = 0.6f

        fun flex(p: Placed) = Flex.entries[p.turn % Flex.entries.size]

        /** How quickly a flex joint springs back, in rad/s. */
        fun flexRate(p: Placed) = 2f * kotlin.math.PI.toFloat() * flex(p).hertz

        fun massCentre(p: Placed): P {
            if (p.part != Part.WEDGE) return p.center
            val cs = p.wedgeCorners()
            return P(p.center.x + cs.sumOf { it.x.toDouble() }.toFloat() / 3f, p.center.y + cs.sumOf { it.y.toDouble() }.toFloat() / 3f)
        }

        private fun inertiaAbout(parts: List<Placed>, c: P): Float {
            var i = 0f
            for (p in parts) {
                val m = massCentre(p)
                val dx = m.x - c.x
                val dy = m.y - c.y
                val own = if (p.part.rolls) p.part.radius * p.part.radius / 2f else Part.CELL * Part.CELL / 6f
                i += p.part.mass * (dx * dx + dy * dy + own)
            }
            return i
        }

        /** Reverse pulls this share of the engines' force, plus more per reverse gear. */
        const val BASE_REVERSE = 0.6f
        const val REVERSE_PER_GEAR = 0.25f
        const val MAX_REVERSE_GEARS = 3
        /** Braking force per kg without disc brakes, and what each set adds. */
        const val BASE_BRAKE = 12f
        const val BRAKE_PER_PART = 8f
        /** Each set of disc brakes lets the tyres hold this much more while stopping. */
        const val BRAKE_GRIP_PER_PART = 0.3f
        const val MAX_BRAKES = 2
        /** A chained wheel's top speed, as a share of a bare one's. */
        const val CHAINS_SPEED = 0.85f

        fun contactRadius(part: Part) = when (part) {
            Part.WEDGE -> 0.17f
            Part.STRUT -> 0.2f
            Part.SPRING -> 0.18f
            Part.FLEX -> 0.2f
            else -> 0.27f
        }
    }
}
