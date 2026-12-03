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
        "Ramps", "Big jumps. Land on your wheels",
        reward = 3,
        sky = 0xFF7E57C2, horizon = 0xFFF8BBD0, ground = 0xFF5D4037, top = 0xFF9CCC65,
    );

    /** The map reaching [UNLOCK_DISTANCE] here unlocks, if any. */
    val next: HillMap? get() = ORDER.getOrNull(rank + 1)

    /** The map reaching [UNLOCK_DISTANCE] on unlocks this one, if any. */
    val previous: HillMap? get() = ORDER.getOrNull(rank - 1)

    /** Place in the order maps unlock in. (The enum's own order is kept for saves.) */
    val rank: Int get() = ORDER.indexOf(this)

    /** Ground height at [x]. */
    fun height(x: Float): Float = when (this) {
        MEADOW, ICE -> hills(x)
        MUD -> hills(x) * 0.9f
        POTHOLES -> hills(x) * 0.5f - pothole(x)
        RAMPS -> hills(x) * 0.4f + ramp(x)
    }

    fun slope(x: Float): Float = (height(x + 0.02f) - height(x - 0.02f)) / 0.04f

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

    /** Whether stretch [k] has this map's special ground: ice on [ICE], a bog on [MUD]. */
    fun specialPatch(k: Int): Boolean = when (this) {
        ICE -> k * ICE_PATCH >= 25f && noise(k * 3 + 1) < 0.5f
        MUD -> k * BOG_PATCH >= 25f && noise(k * 5 + 2) < 0.45f
        else -> false
    }

    /**
     * How much of this map's special ground (ice, bog) is at [x], from 0 to 1. It changes over
     * a short stretch at each edge, so wheels don't lurch as grip and drag jump.
     */
    fun special(x: Float): Float {
        val len = patchLength
        if (len == 0f) return 0f
        val k = floor(x / len).toInt()
        val here = if (specialPatch(k)) 1f else 0f
        val u = x - k * len
        return when {
            u < EDGE / 2f -> mix(if (specialPatch(k - 1)) 1f else 0f, here, 0.5f + u / EDGE)
            u > len - EDGE / 2f -> mix(here, if (specialPatch(k + 1)) 1f else 0f, (u - len + EDGE / 2f) / EDGE)
            else -> here
        }
    }

    /** How icy the ground is at [x], from 0 (snow) to 1 (ice). */
    fun iciness(x: Float): Float = if (this == ICE) special(x) else 0f

    /** How deep in a bog [x] is, from 0 (track) to 1 (deep mud). */
    fun bogginess(x: Float): Float = if (this == MUD) special(x) else 0f

    /** Tyre grip at [x]; snow [chains] bite a little into ice and bogs. */
    fun gripAt(x: Float, chains: Boolean = false) = when (this) {
        ICE -> mix(grip, if (chains) CHAINS_ICE_GRIP else ICE_GRIP, special(x))
        MUD -> mix(grip, if (chains) CHAINS_BOG_GRIP else BOG_GRIP, special(x))
        else -> grip
    }
    /** Mud and deep snow drag at [x]; [chains] cut through some of it. */
    fun dragAt(x: Float, chains: Boolean = false) = when (this) {
        ICE -> mix(drag, 0f, special(x))
        MUD -> mix(drag, BOG_DRAG, special(x))
        else -> drag
    } * (if (chains) CHAINS_DRAG else 1f)
    fun scrapeAt(x: Float) = when (this) {
        ICE -> mix(scrape, ICE_SCRAPE, special(x))
        MUD -> mix(scrape, BOG_SCRAPE, special(x))
        else -> scrape
    }
    /** The colour of the ground's surface at [x]. */
    fun topAt(x: Float): Long = if (icy(x)) ICE_COLOUR else top

    companion object {
        /** Distance on a map that unlocks the next one. */
        const val UNLOCK_DISTANCE = 1000

        /** The order maps unlock in, easiest first. */
        val ORDER: List<HillMap> by lazy { listOf(MEADOW, MUD, ICE, POTHOLES, RAMPS) }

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
        private const val HOLE_SPACING = 18f

        /** How deep the pothole at [x] is (0 away from holes). */
        private fun pothole(x: Float): Float {
            val k = floor(x / HOLE_SPACING).toInt()
            if (k < 3) return 0f
            val width = 1.3f + noise(k) * 1.4f
            val centre = k * HOLE_SPACING + HOLE_SPACING / 2f + (noise(k + 7) - 0.5f) * (HOLE_SPACING - width - 2f)
            val u = (x - centre) / width + 0.5f
            if (u <= 0f || u >= 1f) return 0f
            // Deeper further out, but gentle enough to stay under 60° on top of the hills.
            val depth = min(width * 0.27f, 0.35f + x / 2500f + noise(k + 3) * 0.3f)
            return depth * (1f - cos(2f * PI.toFloat() * u)) / 2f
        }

        private const val RAMP_SPACING = 60f

        /** A kicker ramp, a steep drop, then a dip to land in. */
        private fun ramp(x: Float): Float {
            val k = floor(x / RAMP_SPACING).toInt()
            if (k < 1) return 0f
            val u = x - k * RAMP_SPACING
            val h = min(2.6f, 1.3f + x / 900f)
            return when {
                u < 6f -> h * (u / 6f) * (u / 6f)
                u < 6f + h -> h - (u - 6f)
                else -> {
                    val start = 6f + h
                    val w = 8f
                    val v = (u - start) / w
                    if (v >= 1f) 0f else -0.9f * (1f - cos(2f * PI.toFloat() * v)) / 2f
                }
            }
        }
    }
}
