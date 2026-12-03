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
    MUD(
        "Mud", "Thick mud drags at your wheels",
        grip = 0.7f, drag = 0.3f, reward = 2,
        sky = 0xFF8D9DA6, horizon = 0xFFCFD8DC, ground = 0xFF4E342E, top = 0xFF6D4C41,
    ),
    POTHOLES(
        "Potholes", "Holes that swallow small wheels",
        reward = 3,
        sky = 0xFFFFB74D, horizon = 0xFFFFE0B2, ground = 0xFF616161, top = 0xFF424242,
    ),
    RAMPS(
        "Ramps", "Big jumps. Land on your wheels",
        reward = 3,
        sky = 0xFF7E57C2, horizon = 0xFFF8BBD0, ground = 0xFF5D4037, top = 0xFF9CCC65,
    );

    /** The map reaching [UNLOCK_DISTANCE] here unlocks, if any. */
    val next: HillMap? get() = entries.getOrNull(ordinal + 1)

    /** Ground height at [x]. */
    fun height(x: Float): Float = when (this) {
        MEADOW, ICE -> hills(x)
        MUD -> hills(x) * 0.8f
        POTHOLES -> hills(x) * 0.5f - pothole(x)
        RAMPS -> hills(x) * 0.4f + ramp(x)
    }

    fun slope(x: Float): Float = (height(x + 0.02f) - height(x - 0.02f)) / 0.04f

    /** True on a sheet of ice: on [ICE], stretches of the hills alternate with deep snow. */
    fun icy(x: Float): Boolean = icyPatch(floor(x / ICE_PATCH).toInt())

    /** Whether ice patch [k] (from k × [ICE_PATCH] to the next) is ice rather than snow. */
    fun icyPatch(k: Int): Boolean = this == ICE && k * ICE_PATCH >= 25f && noise(k * 3 + 1) < 0.5f

    /**
     * How icy the ground is at [x], from 0 (snow) to 1 (ice). It changes over a short stretch
     * at each edge, so wheels don't lurch as grip and drag jump.
     */
    fun iciness(x: Float): Float {
        if (this != ICE) return 0f
        val k = floor(x / ICE_PATCH).toInt()
        val here = if (icyPatch(k)) 1f else 0f
        val u = x - k * ICE_PATCH
        return when {
            u < EDGE / 2f -> mix(if (icyPatch(k - 1)) 1f else 0f, here, 0.5f + u / EDGE)
            u > ICE_PATCH - EDGE / 2f -> mix(here, if (icyPatch(k + 1)) 1f else 0f, (u - ICE_PATCH + EDGE / 2f) / EDGE)
            else -> here
        }
    }

    /** Tyre grip at [x]; snow [chains] bite a little into ice. */
    fun gripAt(x: Float, chains: Boolean = false) = mix(grip, if (chains) CHAINS_ICE_GRIP else ICE_GRIP, iciness(x))
    /** Mud and deep snow drag at [x]; [chains] cut through some of it. */
    fun dragAt(x: Float, chains: Boolean = false) = mix(drag, 0f, iciness(x)) * (if (chains) CHAINS_DRAG else 1f)
    fun scrapeAt(x: Float) = mix(scrape, ICE_SCRAPE, iciness(x))
    /** The colour of the ground's surface at [x]. */
    fun topAt(x: Float): Long = if (icy(x)) ICE_COLOUR else top

    companion object {
        /** Distance on a map that unlocks the next one. */
        const val UNLOCK_DISTANCE = 1000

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
