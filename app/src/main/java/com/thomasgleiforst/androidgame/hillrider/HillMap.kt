package com.thomasgleiforst.androidgame.hillrider

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * The maps you can drive. Each one is unlocked by reaching [UNLOCK_DISTANCE] on the map
 * before it, and has its own part unlocks and build limit in the [Garage].
 * Slopes stay under 60° everywhere, which the ground contact code relies on.
 */
enum class HillMap(
    val title: String,
    val blurb: String,
    /** How much grip tyres and treads get, compared with dry grass. */
    val grip: Float = 1f,
    /** How much the body slides when it scrapes along. */
    val scrape: Float = 1f,
    /** Mud dragging at the wheels, as a share of how hard they press on the ground. */
    val drag: Float = 0f,
    /** Coins are worth this many times more here. */
    val reward: Int = 1,
    /** How hard things fall, in m/s². */
    val gravity: Float = EARTH_GRAVITY,
    /** Fuel cans are this many times further apart than usual. */
    val fuelSpacing: Float = 1f,
    val sky: Long,
    val horizon: Long,
    val ground: Long,
    val top: Long,
) {
    MEADOW(
        "Meadow", "Rolling green hills",
        sky = 0xFF4FC3F7, horizon = 0xFFB3E5FC, ground = 0xFF8D6E63, top = 0xFF7CB342,
    ),
    /** Deep snow that bogs you down, broken up by sheets of slick blue ice. */
    ICE(
        "Snow & ice", "Deep snow bogs you down. Blue ice has almost no grip",
        grip = 0.85f, scrape = 0.6f, drag = 0.28f, reward = 2,
        sky = 0xFF5C6B7A, horizon = 0xFFDDE6EE, ground = 0xFF3E5566, top = 0xFFFFFFFF,
    ),
    /** Rain-soaked dirt track broken up by bogs of deep, sticky mud. */
    MUD(
        "Mud", "Pouring rain. Bogs of deep mud suck your wheels down",
        grip = 0.8f, drag = 0.06f, reward = 2,
        sky = 0xFF4A5560, horizon = 0xFF9AA5A8, ground = 0xFF3B2A22, top = 0xFF5D4A36,
    ),
    POTHOLES(
        "Potholes", "Broken city roads. Holes swallow small wheels",
        reward = 3,
        sky = 0xFF1F2A44, horizon = 0xFF6A7BA2, ground = 0xFF616161, top = 0xFF424242,
    ),
    RAMPS(
        "Ramps", "Canyon jumps. Come up short and you fall",
        reward = 3,
        sky = 0xFFE8743B, horizon = 0xFFFFD59A, ground = 0xFF8A3A1C, top = 0xFFC4682F,
    ),
    // Newer maps go after the first five so saved enum positions keep their meaning.
    /** Low gravity over grey dust pitted with craters. */
    MOON(
        "Moon", "Low gravity and big craters. Long floaty jumps, easy to flip",
        grip = 0.85f, scrape = 0.8f, reward = 2, gravity = 3.2f,
        sky = 0xFF03050C, horizon = 0xFF1A2033, ground = 0xFF55585E, top = 0xFFA7A9AD,
    ),
    /** Dark tunnels with a rocky roof you can hit. */
    CAVE(
        "Cave", "Dark tunnels. Fly too high and you hit your head on the roof",
        reward = 3,
        sky = 0xFF0E0A08, horizon = 0xFF2A201A, ground = 0xFF3A2E26, top = 0xFF7A6A5B,
    ),
    /** Big drops, chain lifts that haul you up, and airtime humps. */
    COASTER(
        "Roller coaster", "Slick steel track, steep hills and loops. Fuel is scarce",
        grip = 0.6f, scrape = 0.7f, reward = 3, fuelSpacing = 2f,
        sky = 0xFF4A2C7A, horizon = 0xFFFF9E80, ground = 0xFF2A1F3D, top = 0xFFE53935,
    ),
    /** A combination map: stretches of Meadow, Mud, Snow & ice and Potholes in turn. */
    ROAD_TRIP(
        "Road trip", "Meadow, mud, snow and city streets, one after another",
        reward = 2,
        sky = 0xFF4FC3F7, horizon = 0xFFB3E5FC, ground = 0xFF8D6E63, top = 0xFF7CB342,
    ),
    /** A combination map of the hardest ground: everything but the canyon jumps. */
    GAUNTLET(
        "Gauntlet", "Mud, ice, moon, caves, potholes and coasters, all mixed up",
        reward = 4,
        sky = 0xFF4FC3F7, horizon = 0xFFB3E5FC, ground = 0xFF8D6E63, top = 0xFF7CB342,
    );

    /** The maps a combination map is made of, or empty for an ordinary map. */
    val sections: List<HillMap> get() = when (this) {
        ROAD_TRIP -> listOf(MEADOW, MUD, ICE, POTHOLES)
        GAUNTLET -> listOf(MUD, ICE, MOON, CAVE, POTHOLES, COASTER)
        else -> emptyList()
    }

    /** True for a combination map, made of sections of other maps. */
    val mixed: Boolean get() = this == ROAD_TRIP || this == GAUNTLET

    /** Length of each section on a combination map. */
    val sectionLength: Float get() = when (this) {
        ROAD_TRIP -> 150f
        GAUNTLET -> 240f
        else -> Float.POSITIVE_INFINITY
    }

    private fun sectionIndex(x: Float) = floor(x / sectionLength).toInt().coerceAtLeast(0)

    /** Which map section [i] of this combination map is. */
    private fun sectionMap(i: Int): HillMap =
        Terrain.section(this, i, sections, if (this == ROAD_TRIP) sections else null)

    /** One stretch of a map: [map]'s ground from [from] to [to]. */
    class Zone(val map: HillMap, val from: Float, val to: Float)

    /** The stretches of ground between [from] and [to], in order. An ordinary map is one. */
    fun zones(from: Float, to: Float): List<Zone> {
        if (!mixed) return listOf(Zone(this, 0f, Float.POSITIVE_INFINITY))
        val len = sectionLength
        return (sectionIndex(from)..sectionIndex(to)).map { Zone(sectionMap(it), it * len, (it + 1) * len) }
    }

    /** The map whose look (sky, weather) belongs at [x]: on a combination map, its section there. */
    fun sceneryAt(x: Float): HillMap = if (mixed) sectionMap(sectionIndex(x)) else this

    /**
     * [f] of the map at [x], given the stretch it runs from and to. On a combination map the
     * value blends from one section into the next over [BLEND] metres around each change.
     */
    private inline fun blend(x: Float, f: (HillMap, Float, Float) -> Float): Float {
        if (!mixed) return f(this, 0f, Float.POSITIVE_INFINITY)
        val len = sectionLength
        val i = sectionIndex(x)
        val from = i * len
        val here = f(sectionMap(i), from, from + len)
        val u = x - from
        return when {
            u < BLEND / 2f && i > 0 -> mix(f(sectionMap(i - 1), from - len, from), here, smooth(0.5f + u / BLEND))
            u > len - BLEND / 2f -> mix(here, f(sectionMap(i + 1), from + len, from + 2 * len), smooth((u - len + BLEND / 2f) / BLEND))
            else -> here
        }
    }

    /** How hard things fall at [x]. */
    fun gravityAt(x: Float): Float = blend(x) { m, _, _ -> m.gravity }

    /** Height of the cave roof at [x], or infinity where there's open sky. */
    fun ceiling(x: Float): Float {
        if (this == CAVE) return height(x) + Terrain.clearance(x, 0f, Float.POSITIVE_INFINITY)
        if (!mixed) return Float.POSITIVE_INFINITY
        val i = sectionIndex(x)
        if (sectionMap(i) != CAVE) return Float.POSITIVE_INFINITY
        return height(x) + Terrain.clearance(x, i * sectionLength, (i + 1) * sectionLength)
    }

    fun ceilingSlope(x: Float): Float {
        val s = (ceiling(x + 0.02f) - ceiling(x - 0.02f)) / 0.04f
        return if (s.isFinite()) s else 0f
    }

    /** The roller coaster loop whose stretch of track [x] is on, if any. */
    internal fun loopAt(x: Float): Terrain.Loop? {
        if (this == COASTER) return Terrain.loop(x, 0f, Float.POSITIVE_INFINITY, ::height)
        if (!mixed) return null
        val i = sectionIndex(x)
        return if (sectionMap(i) == COASTER) Terrain.loop(x, i * sectionLength, (i + 1) * sectionLength, ::height) else null
    }

    /** Roller coaster loops between [from] and [to], for drawing. */
    internal fun loops(from: Float, to: Float): List<Terrain.Loop> = zones(from, to).filter { it.map == COASTER }.flatMap {
        Terrain.loops(from, to, it.from, it.to, ::height)
    }

    /** True on a roller coaster's chain lift, which hauls cars up the climb. */
    fun liftAt(x: Float): Boolean {
        if (this == COASTER) return Terrain.lift(x, 0f, Float.POSITIVE_INFINITY)
        if (!mixed) return false
        val i = sectionIndex(x)
        return sectionMap(i) == COASTER && Terrain.lift(x, i * sectionLength, (i + 1) * sectionLength)
    }

    /** The map reaching [UNLOCK_DISTANCE] here unlocks, if any. */
    val next: HillMap? get() = ORDER.getOrNull(rank + 1)

    /** The map reaching [UNLOCK_DISTANCE] on unlocks this one, if any. */
    val previous: HillMap? get() = ORDER.getOrNull(rank - 1)

    /** Place in the order maps unlock in. (The enum's own order is kept for saves.) */
    val rank: Int get() = ORDER.indexOf(this)

    /** Ground height at [x]. */
    fun height(x: Float): Float = blend(x) { m, from, to -> m.baseHeight(x, from, to) }

    /** This map's own ground height at [x], on a stretch of it from [from] to [to]. */
    private fun baseHeight(x: Float, from: Float, to: Float): Float = when (this) {
        MEADOW, ICE -> hills(x)
        MUD -> hills(x) * 0.9f
        POTHOLES -> hills(x) * 0.6f - pothole(x)
        RAMPS -> hills(x) * 0.4f * calm(x) + if (gap(x)) -CANYON_DEPTH else smoothRamp(x)
        MOON -> hills(x) * 0.5f - Terrain.crater(x)
        CAVE -> hills(x) * 0.7f
        COASTER -> hills(x) * 0.1f + Terrain.coaster(x, from, to)
        // Combination maps blend their sections and never get here.
        ROAD_TRIP, GAUNTLET -> hills(x)
    }

    /**
     * True over a canyon on [RAMPS]: there's no ground here, only a long drop between the
     * ramp's lip and the far rim.
     */
    fun gap(x: Float): Boolean = this == RAMPS && canyonAt(x) != null

    /** The near and far edges of the canyon at [x], or null if there's ground. */
    fun canyonAt(x: Float): Pair<Float, Float>? {
        if (this != RAMPS) return null
        val r = rampAt(x) ?: return null
        return if (x > r.lip && x < r.far) r.lip to r.far else null
    }

    /** The canyons that start or end between [from] and [to], near edge first. */
    fun canyons(from: Float, to: Float): List<Pair<Float, Float>> =
        if (this != RAMPS) emptyList() else rampsBetween(from, to).map { it.lip to it.far }

    /**
     * Where the ground would be at [x] if canyons were bridged straight across from rim to
     * rim: for coins over a jump and the camera.
     */
    fun surface(x: Float): Float {
        val c = canyonAt(x) ?: return height(x)
        val a = height(c.first)
        val b = height(c.second)
        return a + (b - a) * (x - c.first) / (c.second - c.first)
    }

    fun slope(x: Float): Float = when {
        // At a canyon's edge, measure on the solid side only: across the edge the "slope" is
        // the sheer drop, which used to fling cars off the lip.
        this == RAMPS && !gap(x) && gap(x + 0.02f) -> (height(x) - height(x - 0.04f)) / 0.04f
        this == RAMPS && !gap(x) && gap(x - 0.02f) -> (height(x + 0.04f) - height(x)) / 0.04f
        else -> (height(x + 0.02f) - height(x - 0.02f)) / 0.04f
    }

    /** True on a sheet of ice: on [ICE], stretches of the hills alternate with deep snow. */
    fun icy(x: Float): Boolean = icyPatch(floor(x / ICE_PATCH).toInt())

    /** Whether ice patch [k] (from k × [ICE_PATCH] to the next) is ice rather than snow. */
    fun icyPatch(k: Int): Boolean = this == ICE && specialPatch(k)

    /** On [MUD], whether stretch k (from k × [patchLength] to the next) is a bog of deep mud. */
    fun boggyPatch(k: Int): Boolean = this == MUD && specialPatch(k)

    /** Length of each stretch on maps whose ground comes in patches (ice, bogs), else 0. */
    val patchLength: Float get() = when (this) {
        ICE -> ICE_PATCH
        MUD -> BOG_PATCH
        else -> 0f
    }

    /**
     * Whether stretch [k] has this map's special ground: ice on [ICE], a bog on [MUD]. On a
     * section of a combination map from [from] to [to], only patches well inside it count.
     */
    fun specialPatch(k: Int, from: Float = 0f, to: Float = Float.POSITIVE_INFINITY): Boolean = when (this) {
        ICE -> k * ICE_PATCH >= 25f && noise(k * 3 + 1) < 0.5f
        MUD -> k * BOG_PATCH >= 25f && noise(k * 5 + 2) < 0.45f
        else -> false
    } && k * patchLength >= from + PATCH_MARGIN && (k + 1) * patchLength <= to - PATCH_MARGIN

    /**
     * How much of this map's special ground (ice, bog) is at [x], from 0 to 1. It changes over
     * a short stretch at each edge, so wheels don't lurch as grip and drag jump.
     */
    fun special(x: Float, from: Float = 0f, to: Float = Float.POSITIVE_INFINITY): Float {
        val len = patchLength
        if (len == 0f) return 0f
        val k = floor(x / len).toInt()
        val here = if (specialPatch(k, from, to)) 1f else 0f
        val u = x - k * len
        return when {
            u < EDGE / 2f -> mix(if (specialPatch(k - 1, from, to)) 1f else 0f, here, 0.5f + u / EDGE)
            u > len - EDGE / 2f -> mix(here, if (specialPatch(k + 1, from, to)) 1f else 0f, (u - len + EDGE / 2f) / EDGE)
            else -> here
        }
    }

    /** How icy the ground is at [x], from 0 (snow) to 1 (ice). */
    fun iciness(x: Float): Float = blend(x) { m, from, to -> if (m == ICE) m.special(x, from, to) else 0f }

    /** How deep in a bog [x] is, from 0 (track) to 1 (deep mud). */
    fun bogginess(x: Float): Float = blend(x) { m, from, to -> if (m == MUD) m.special(x, from, to) else 0f }

    /** Tyre grip at [x]; snow [chains] bite a little into ice and bogs. */
    fun gripAt(x: Float, chains: Boolean = false) = blend(x) { m, from, to ->
        when (m) {
            ICE -> mix(m.grip, if (chains) CHAINS_ICE_GRIP else ICE_GRIP, m.special(x, from, to))
            MUD -> mix(m.grip, if (chains) CHAINS_BOG_GRIP else BOG_GRIP, m.special(x, from, to))
            else -> m.grip
        }
    }
    /** Mud and deep snow drag at [x]; [chains] cut through some of it. */
    fun dragAt(x: Float, chains: Boolean = false) = blend(x) { m, from, to ->
        when (m) {
            ICE -> mix(m.drag, 0f, m.special(x, from, to))
            MUD -> mix(m.drag, BOG_DRAG, m.special(x, from, to))
            else -> m.drag
        }
    } * (if (chains) CHAINS_DRAG else 1f)
    fun scrapeAt(x: Float) = blend(x) { m, from, to ->
        when (m) {
            ICE -> mix(m.scrape, ICE_SCRAPE, m.special(x, from, to))
            MUD -> mix(m.scrape, BOG_SCRAPE, m.special(x, from, to))
            else -> m.scrape
        }
    }
    /** How well [part] grips at [x]: racing slicks slide about in mud and snow. */
    fun slickGrip(part: Part, x: Float = 0f) = if (!part.slick) 1f else blend(x) { m, _, _ ->
        when (m) {
            MUD -> 0.7f
            ICE -> 0.65f
            else -> 1f
        }
    }

    /** The colour of the ground's surface at [x]. */
    fun topAt(x: Float): Long = if (icy(x)) ICE_COLOUR else top

    companion object {
        /** Distance on a map that unlocks the next one. */
        const val UNLOCK_DISTANCE = 1000

        /** The order maps unlock in, easiest first. */
        val ORDER: List<HillMap> by lazy { listOf(MEADOW, MUD, MOON, ICE, ROAD_TRIP, CAVE, POTHOLES, COASTER, RAMPS, GAUNTLET) }

        /** The unlock order before the newer maps came: saves count their progress along it. */
        val OLD_ORDER: List<HillMap> by lazy { listOf(MEADOW, MUD, ICE, POTHOLES, RAMPS) }

        const val EARTH_GRAVITY = 9.8f
        /** Metres over which one section of a combination map blends into the next. */
        private const val BLEND = 30f
        /** Ice and bogs on a combination map keep this far from the ends of their section. */
        private const val PATCH_MARGIN = 10f
        private fun smooth(t: Float): Float {
            val u = t.coerceIn(0f, 1f)
            return u * u * (3f - 2f * u)
        }

        /** Flat start, then hills that grow with distance. */
        fun hills(x: Float): Float {
            val t = ((x - 12f) / 40f).coerceIn(0f, 1f)
            val ramp = t * t * (3f - 2f * t)
            val amp = min(4.5f, 1.2f + max(0f, x) / 300f)
            return ramp * amp * (sin(x * 0.09f) + 0.6f * sin(x * 0.23f + 1.3f) + 0.25f * sin(x * 0.61f + 0.7f))
        }

        /** A repeatable pseudo-random number in [0, 1) for [k]. */
        private fun noise(k: Int): Float {
            val v = sin(k * 12.9898f) * 43758.547f
            return v - floor(v)
        }

        /** Length of each stretch of snow or ice on the snow map. */
        const val ICE_PATCH = 22f
        /** Length of the change from snow to ice. */
        private const val EDGE = 1.5f
        private const val ICE_GRIP = 0.18f
        private const val ICE_SCRAPE = 0.12f
        private const val CHAINS_ICE_GRIP = 0.4f
        /** Length of each stretch of track or bog on the mud map. */
        const val BOG_PATCH = 16f
        private const val BOG_GRIP = 0.6f
        private const val CHAINS_BOG_GRIP = 0.7f
        private const val BOG_DRAG = 0.35f
        /** A body dragging through a bog sticks rather than slides. */
        private const val BOG_SCRAPE = 1.8f
        const val BOG_COLOUR = 0xFF2E1F17
        private const val CHAINS_DRAG = 0.75f
        const val ICE_COLOUR = 0xFF4FC3F7

        private fun mix(a: Float, b: Float, t: Float) = a + (b - a) * t.coerceIn(0f, 1f)
        /** A pothole from [start], [width] metres across and [depth] deep. */
        private class Hole(val start: Float, val width: Float, val depth: Float)

        /** Holes in order along the road, made as far as they've been needed. */
        private val holes = ArrayList<Hole>()

        private fun holeAt(x: Float): Hole? = synchronized(holes) {
            while (holes.isEmpty() || holes.last().start < x) {
                val i = holes.size
                val prev = holes.lastOrNull()
                val from = prev?.let { it.start + it.width } ?: 50f
                // Holes come closer together and grow wider and deeper further out, until
                // they can swallow even a long tank tread.
                val ramp = (from / 2500f).coerceIn(0f, 1f)
                val gap = 3f + noise(i * 4 + 1) * (22f - 17f * ramp)
                val start = from + gap
                val width = 1.3f + noise(i * 4 + 2) * 1.4f + min(5f, start / 400f) * noise(i * 4 + 3)
                // Never steeper than the hills can take and still stay under 60°.
                val depth = min(width * 0.22f, 0.35f + start / 1000f + noise(i * 4 + 4) * 0.4f)
                holes += Hole(start, width, depth)
            }
            // The last hole starting at or before x.
            var lo = 0
            var hi = holes.size - 1
            if (holes[0].start > x) return null
            while (lo < hi) {
                val mid = (lo + hi + 1) / 2
                if (holes[mid].start <= x) lo = mid else hi = mid - 1
            }
            holes[lo]
        }

        /** How deep the pothole at [x] is (0 away from holes). */
        private fun pothole(x: Float): Float {
            val h = holeAt(x) ?: return 0f
            val u = (x - h.start) / h.width
            if (u <= 0f || u >= 1f) return 0f
            return h.depth * (1f - cos(2f * PI.toFloat() * u)) / 2f
        }

        /** Ramps are this far apart at first. */
        const val RAMP_SPACING = 60f
        /** From here on, ramps come in runs packed close together, longer further out. */
        const val CHAINS_FROM = 360f
        /** Flat road from one landing to the next kicker inside a run. */
        private const val RUN_UP = 7f
        /** Canyons inside a run are this much narrower, so they can be taken back to back. */
        private const val CHAIN_WIDTH = 0.8f

        /**
         * One jump: a kicker from [start] up to its lip at [lip], a canyon to [far], then a
         * landing slope back down to the road.
         */
        class Ramp(val start: Float, val height: Float, val width: Float, val follow: Int) {
            val lip get() = start + KICKER
            val far get() = lip + width
            /** Where the landing slope meets the road again. */
            val end get() = far + LANDING
        }

        /** Ramps in order along the road, made as far as they've been needed. */
        private val ramps = ArrayList<Ramp>()

        /**
         * Lays out ramps up to [x]. Every [RAMP_SPACING] at first. Past [CHAINS_FROM] each
         * ordinary ramp is followed by a run of more ([Ramp.follow] of them), packed so tight
         * that you either clear them all back to back or stop, back up the last landing and
         * floor it again.
         */
        private fun rampsUpTo(x: Float) {
            while (ramps.isEmpty() || ramps.last().start <= x + RAMP_SPACING) {
                val prev = ramps.lastOrNull()
                val tight = prev != null && prev.follow > 0
                val start = when {
                    prev == null -> RAMP_SPACING
                    tight -> prev!!.end + RUN_UP - min(2f, prev.start / 1000f)
                    else -> prev!!.start + RAMP_SPACING
                }
                val follow = when {
                    tight -> prev!!.follow - 1
                    start >= CHAINS_FROM -> runLength(start)
                    else -> 0
                }
                val width = canyonWidth(start) * if (tight) CHAIN_WIDTH else 1f
                ramps += Ramp(start, min(2.4f, 1.0f + start / 900f), width, follow)
            }
        }

        /**
         * How wide an ordinary canyon starting at [start] is. They widen steadily, so how far
         * you get depends on how fast your car is: the starter car runs out of speed around
         * 450 m, an extra engine helps a little, and reaching 1000 m takes track tires or a turbo.
         */
        fun canyonWidth(start: Float) = min(MAX_WIDTH, 3f + start / 33f)

        /** The widest a canyon gets. Kicker, canyon and landing still fit inside [RAMP_SPACING]. */
        private const val MAX_WIDTH = 34f

        /**
         * How much of the hills are left at [x], from 0 to 1. The road flattens out on the way
         * into each kicker and over the jump, so a car arrives with its wheels down and every
         * launch comes down to speed rather than a lucky bump.
         */
        private fun calm(x: Float): Float = synchronized(ramps) {
            val i = rampIndexAt(x)
            val r = ramps.getOrNull(i)
            val next = ramps[i + 1]
            if (r != null && x <= r.end) return 0f
            val after = if (r == null) 1f else ((x - r.end) / CALM).coerceIn(0f, 1f)
            val before = ((next.start - FLAT - x) / CALM).coerceIn(0f, 1f)
            val t = min(after, before)
            t * t * (3f - 2f * t)
        }

        /** Length of road over which the hills fade out before a kicker and back in after a landing. */
        private const val CALM = 16f
        /** Dead flat road before each kicker. */
        private const val FLAT = 10f

        /** How many ramps follow the ordinary one at [start] back to back: 1, then 2, up to 4. */
        private fun runLength(start: Float) = (1 + ((start - CHAINS_FROM) / 200f).toInt()).coerceAtMost(4)

        /** The ramp whose stretch of road [x] is on: the last one starting at or before it. */
        private fun rampAt(x: Float): Ramp? = synchronized(ramps) { ramps.getOrNull(rampIndexAt(x)) }

        /** Index of [rampAt]'s ramp, or -1 before the first. Ramps are laid out a bit past [x]. */
        private fun rampIndexAt(x: Float): Int = synchronized(ramps) {
            rampsUpTo(x)
            if (ramps[0].start > x) return -1
            var lo = 0
            var hi = ramps.size - 1
            while (lo < hi) {
                val mid = (lo + hi + 1) / 2
                if (ramps[mid].start <= x) lo = mid else hi = mid - 1
            }
            lo
        }

        private fun rampsBetween(from: Float, to: Float): List<Ramp> = synchronized(ramps) {
            rampsUpTo(to)
            ramps.filter { it.far > from && it.lip < to }
        }

        /**
         * [ramp] with its sharp lip and corners rounded off over about a metre. A wheel rolling
         * over a sharp edge used to get kicked into a wild spin.
         */
        private fun smoothRamp(x: Float): Float {
            var sum = 0f
            for (j in -4..4) sum += ramp(x + j * 0.15f)
            return sum / 9f
        }

        /** How deep the canyons are, far enough down that falling in ends the run. */
        const val CANYON_DEPTH = 40f
        /** Length of each ramp's kicker, up to its lip. */
        private const val KICKER = 6f

        /**
         * A kicker up to a lip, then (over the canyon) the lip's height held level, then a
         * landing slope from a lower far rim back down to the road.
         */
        private fun ramp(x: Float): Float {
            val r = rampAt(x) ?: return 0f
            val u = x - r.start
            val h = r.height
            val far = KICKER + r.width
            return when {
                u < KICKER -> h * (u / KICKER) * (u / KICKER)
                // Over the canyon, carry each rim's height out to the middle so rounding the
                // edges never blends in a step.
                u < far -> if (u < (KICKER + far) / 2f) h else h * 0.6f
                else -> {
                    // Land on a slope that runs away downhill, so a good jump lands smoothly.
                    val v = (u - far) / LANDING
                    if (v >= 1f) 0f else h * 0.6f * (1f + cos(PI.toFloat() * v)) / 2f
                }
            }
        }

        private const val LANDING = 8f
    }
}
