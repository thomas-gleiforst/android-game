package com.thomasgleiforst.androidgame.hillrider

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.min

/**
 * Ground features for the newer maps: moon craters, roller coaster hills, cave roofs, and the
 * order of sections on the combination maps. Every shape is smooth (no corners) and stays
 * under 60° when added to the hills it sits on.
 */
internal object Terrain {
    /** A repeatable pseudo-random number in [0, 1) for [k]. */
    fun noise(k: Int): Float {
        val v = kotlin.math.sin(k * 12.9898f) * 43758.547f
        return v - floor(v)
    }

    // ---- Moon craters --------------------------------------------------------------------

    /** A crater: a bowl from [start], [width] across and [depth] deep, with a raised rim each side. */
    private class Crater(val start: Float, val width: Float, val depth: Float) {
        val rim get() = width * RIM_WIDTH
        val end get() = start + width + rim
    }

    private const val RIM_WIDTH = 0.3f
    private const val RIM_HEIGHT = 0.3f
    private val craters = ArrayList<Crater>()

    private fun craterAt(x: Float): Crater? = synchronized(craters) {
        while (craters.isEmpty() || craters.last().start < x + 20f) {
            val i = craters.size
            val prev = craters.lastOrNull()
            val near = prev?.end ?: 40f
            // Craters grow wider and deeper further out, and come closer together.
            val ramp = (near / 2000f).coerceIn(0f, 1f)
            val width = 4f + noise(i * 5 + 1) * 6f + min(9f, near / 200f) * noise(i * 5 + 2)
            val gap = 4f + noise(i * 5 + 3) * (30f - 18f * ramp)
            val start = near + gap + width * RIM_WIDTH
            // Bowl and rim both stay under about 30° on their own.
            val depth = min(width * 0.18f, 0.5f + near / 600f + noise(i * 5 + 4) * 0.8f)
            craters += Crater(start, width, depth)
        }
        // The last crater whose near rim starts at or before x.
        if (craters[0].start - craters[0].rim > x) return null
        var lo = 0
        var hi = craters.size - 1
        while (lo < hi) {
            val mid = (lo + hi + 1) / 2
            if (craters[mid].start - craters[mid].rim <= x) lo = mid else hi = mid - 1
        }
        craters[lo]
    }

    /** How far the ground at [x] is pushed down by craters (negative on their rims). */
    fun crater(x: Float): Float {
        val c = craterAt(x) ?: return 0f
        val rimH = c.depth * RIM_HEIGHT
        val tau = 2f * PI.toFloat()
        return when {
            x < c.start -> -rimH * (1f - cos(tau * (x - c.start + c.rim) / c.rim)) / 2f
            x < c.start + c.width -> c.depth * (1f - cos(tau * (x - c.start) / c.width)) / 2f
            x < c.end -> -rimH * (1f - cos(tau * (x - c.start - c.width) / c.rim)) / 2f
            else -> 0f
        }
    }

    // ---- Roller coaster ------------------------------------------------------------------

    /** Each coaster element: a chain lift, a big drop, two airtime humps and a short flat. */
    const val ELEMENT = 90f
    private const val CLIMB = 32f
    private const val DROP = 22f
    private const val HUMP = 13f
    /** Flat track before the first element. */
    private const val LEAD_IN = 30f

    /** Where the coaster element holding [x] starts, for track from [from] to [to], or NaN. */
    private fun elementStart(x: Float, from: Float, to: Float): Float {
        val s = from + LEAD_IN
        if (x < s) return Float.NaN
        val e = s + floor((x - s) / ELEMENT) * ELEMENT
        // Only whole elements: leave the end of a section flat.
        return if (e + ELEMENT > to - 10f) Float.NaN else e
    }

    /** Peak height of the element starting at [e]: taller further out. */
    private fun peak(e: Float) = min(15f, 5f + e / 110f) * (0.85f + 0.15f * noise((e / ELEMENT).toInt() * 3 + 7))

    /** Height of the airtime humps after the drop. */
    private fun hump(e: Float) = min(1.5f, 0.5f + e / 1000f)

    /** Coaster track height at [x], on track from [from] to [to]. */
    fun coaster(x: Float, from: Float, to: Float): Float {
        val e = elementStart(x, from, to)
        if (e.isNaN()) return 0f
        val v = x - e
        val pi = PI.toFloat()
        val h = peak(e)
        return when {
            v < CLIMB -> h * (1f - cos(pi * v / CLIMB)) / 2f
            v < CLIMB + DROP -> h * (1f + cos(pi * (v - CLIMB) / DROP)) / 2f
            v < CLIMB + DROP + 2 * HUMP -> hump(e) * (1f - cos(2f * pi * (v - CLIMB - DROP) / HUMP)) / 2f
            else -> 0f
        }
    }

    /** True on a chain lift: the climb up to each coaster peak. */
    fun lift(x: Float, from: Float, to: Float): Boolean {
        val e = elementStart(x, from, to)
        if (e.isNaN()) return false
        val v = x - e
        return v > 2f && v < CLIMB - 3f
    }

    // ---- Cave roof -----------------------------------------------------------------------

    /**
     * How high the cave roof is above the ground at [x], in a cave from [from] to [to]. It
     * opens up at each end into a cave mouth, and hangs lower in stalactites further in.
     */
    fun clearance(x: Float, from: Float, to: Float): Float {
        val base = 6.2f - min(1.2f, x / 800f) + 0.4f * kotlin.math.sin(x * 0.031f + 0.4f)
        val mouth = (MOUTH - (x - from)).coerceAtLeast(0f) + (MOUTH - (to - x)).coerceAtLeast(0f)
        return base + mouth * 0.6f - stalactite(x)
    }

    private const val MOUTH = 20f
    private const val STALACTITE_SPACING = 30f

    /** How far a stalactite hangs down from the roof at [x]. */
    private fun stalactite(x: Float): Float {
        val k = floor(x / STALACTITE_SPACING).toInt()
        if (noise(k * 7 + 3) < 0.35f) return 0f
        val width = 9f + noise(k * 7 + 4) * 3f
        val start = k * STALACTITE_SPACING + noise(k * 7 + 5) * (STALACTITE_SPACING - width)
        if (start < 40f) return 0f
        val u = (x - start) / width
        if (u <= 0f || u >= 1f) return 0f
        val depth = (0.6f + min(0.6f, x / 1000f)) * (0.5f + 0.5f * noise(k * 7 + 6))
        return depth * (1f - cos(2f * PI.toFloat() * u)) / 2f
    }

    // ---- Combination maps ----------------------------------------------------------------

    private val sectionOrders = HashMap<HillMap, ArrayList<HillMap>>()

    /**
     * Which map section [i] of combination map [map] is. Sections come in rounds that each
     * use every map once in a shuffled order, never the same map twice in a row. [first], if
     * given, is the first round's order.
     */
    fun section(map: HillMap, i: Int, maps: List<HillMap>, first: List<HillMap>?): HillMap = synchronized(sectionOrders) {
        val order = sectionOrders.getOrPut(map) { ArrayList() }
        var round = order.size / maps.size
        while (order.size <= i) {
            val next = if (round == 0 && first != null) first.toMutableList() else {
                val bag = maps.toMutableList()
                // Fisher-Yates with repeatable noise.
                for (j in bag.size - 1 downTo 1) {
                    val k = (noise(map.ordinal * 1000 + round * 31 + j) * (j + 1)).toInt().coerceAtMost(j)
                    val t = bag[j]; bag[j] = bag[k]; bag[k] = t
                }
                if (order.isNotEmpty() && bag[0] == order.last()) {
                    val t = bag[0]; bag[0] = bag[1]; bag[1] = t
                }
                bag
            }
            order += next
            round++
        }
        order[i]
    }
}
