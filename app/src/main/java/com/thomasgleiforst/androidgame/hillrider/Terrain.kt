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

    /**
     * The coaster is a run of elements, each [ELEMENT] long. Most are rolling hills you drive
     * over yourself. Lift elements have a chain up a climb too steep to drive, a sharp drop,
     * and (further out) a loop at the bottom that you need speed to get round.
     */
    const val ELEMENT = 100f
    /** Flat track before the first element. */
    private const val LEAD_IN = 30f
    /** Steepest slope of a lift hill's climb (about 56°): more than engines can manage. */
    private const val LIFT_SLOPE = 1.5f
    /** A drop is this many times longer than it is high. */
    private const val DROP_STRETCH = 1.4f
    /** Flat track before a loop's lowest point, and after it. */
    private const val LOOP_RUN_IN = 8f
    private const val LOOP_RUN_OUT = 6f
    /** Length of each airtime hump after a drop. */
    private const val AIRTIME = 16f
    /** Loops start this far along the coaster. */
    const val LOOPS_FROM = 250f

    /** A loop: a circle of track of radius [r] round ([cx], [cy]), entered at its bottom. */
    class Loop(val cx: Float, val cy: Float, val r: Float)

    /** Where the element holding [x] starts, for track from [from] to [to], or NaN. */
    private fun elementStart(x: Float, from: Float, to: Float): Float {
        val s = from + LEAD_IN
        if (x < s) return Float.NaN
        val e = s + floor((x - s) / ELEMENT) * ELEMENT
        // Only whole elements: leave the end of a section flat.
        return if (e + ELEMENT > to - 10f) Float.NaN else e
    }

    /** Whether the element starting at [e] (on track from [from]) is a lift hill. */
    private fun isLift(e: Float, from: Float): Boolean {
        val i = ((e - from - LEAD_IN) / ELEMENT + 0.5f).toInt()
        return i % 2 == 1 || (i >= 2 && noise(i * 13 + (e / 7f).toInt()) < 0.3f)
    }

    /** Height of the lift hill starting at [e]: taller further out. */
    private fun liftHeight(e: Float) = min(16f, 9f + e / 150f) * (0.9f + 0.1f * noise((e / ELEMENT).toInt() * 3 + 7))
    private fun climbLength(h: Float) = h * PI.toFloat() / (2f * LIFT_SLOPE)
    /** Loops grow with the drop before them, so it always takes the gas as well to get round. */
    private fun loopRadius(e: Float) = 0.4f * liftHeight(e)

    /** Where the flat run after a lift hill's drop starts, measured from the element's start. */
    private fun runStart(e: Float): Float {
        val h = liftHeight(e)
        return climbLength(h) + DROP_STRETCH * h
    }

    /** The loop in the lift element starting at [e], measured from the element start, or NaN. */
    private fun loopOffset(e: Float): Float = if (e < LOOPS_FROM) Float.NaN else runStart(e) + LOOP_RUN_IN + loopRadius(e)

    /** Length of each steep hill you drive over yourself. */
    private const val HILL = 24f
    /** Length of each quick bump in a rattle. */
    private const val BUMP = 7f

    /**
     * Quick bumps one after another over [len] metres, at [u] metres in: tall enough to throw
     * a car that hits them fast, so you have to ride them carefully.
     */
    private fun rattle(u: Float, len: Float, e: Float): Float {
        val n = (len / BUMP).toInt()
        if (n <= 0 || u >= n * BUMP) return 0f
        val k = (u / BUMP).toInt()
        val h = min(1.1f, 0.7f + e / 2000f) * (0.7f + 0.3f * noise((e / ELEMENT).toInt() * 11 + k))
        return hump(u - k * BUMP, BUMP, h)
    }

    /** One smooth hump of height [h] over [len] metres, at [u] metres in. */
    private fun hump(u: Float, len: Float, h: Float) =
        if (u <= 0f || u >= len) 0f else h * (1f - cos(2f * PI.toFloat() * u / len)) / 2f

    /** Coaster track height at [x], on track from [from] to [to]. */
    fun coaster(x: Float, from: Float, to: Float): Float {
        val e = elementStart(x, from, to)
        if (e.isNaN()) return 0f
        val v = x - e
        val pi = PI.toFloat()
        if (!isLift(e, from)) {
            // Three steep hills to drive over, steep from the start. Take a crest too fast
            // and you fly off it. Then a rattle of quick bumps to the end.
            if (v >= 3 * HILL) return rattle(v - 3 * HILL, ELEMENT - 3 * HILL - 1f, e)
            val k = (v / HILL).toInt()
            val h = min(6.5f, 4.5f + e / 500f) * (0.75f + 0.25f * noise((e / ELEMENT).toInt() * 5 + k))
            return hump(v - k * HILL - 1f, HILL - 2f, h)
        }
        val h = liftHeight(e)
        val climb = climbLength(h)
        val drop = DROP_STRETCH * h
        return when {
            v < climb -> h * (1f - cos(pi * v / climb)) / 2f
            v < climb + drop -> h * (1f + cos(pi * (v - climb) / drop)) / 2f
            else -> {
                // Flat through the loop (if any), then airtime humps that throw you up if you
                // come off the drop flat out.
                val loop = loopOffset(e)
                val after = if (loop.isNaN()) climb + drop + 10f else loop + loopRadius(e) + LOOP_RUN_OUT
                if (v < after + AIRTIME) hump(v - after, AIRTIME, min(3f, 2f + e / 1500f))
                else rattle(v - after - AIRTIME, ELEMENT - after - AIRTIME - 1f, e)
            }
        }
    }

    /** True on a chain lift: the climb up a lift hill. */
    fun lift(x: Float, from: Float, to: Float): Boolean {
        val e = elementStart(x, from, to)
        if (e.isNaN() || !isLift(e, from)) return false
        val v = x - e
        return v > 1f && v < climbLength(liftHeight(e)) - 1f
    }

    /** The loop whose stretch of track [x] is on, for track from [from] to [to], or null. */
    fun loop(x: Float, from: Float, to: Float, height: (Float) -> Float): Loop? {
        val e = elementStart(x, from, to)
        if (e.isNaN() || !isLift(e, from)) return null
        val off = loopOffset(e)
        if (off.isNaN()) return null
        val r = loopRadius(e)
        val cx = e + off
        if (kotlin.math.abs(x - cx) > r + 2f) return null
        return Loop(cx, height(cx) + r, r)
    }

    /** Every loop with its centre between [a] and [b], on track from [from] to [to]. */
    fun loops(a: Float, b: Float, from: Float, to: Float, height: (Float) -> Float): List<Loop> {
        val out = ArrayList<Loop>()
        var e = from + LEAD_IN + floor((kotlin.math.max(a, from) - from - LEAD_IN) / ELEMENT).coerceAtLeast(0f) * ELEMENT
        while (e < b && e + ELEMENT <= to - 10f) {
            if (isLift(e, from)) loop(e + loopOffset(e).let { if (it.isNaN()) -1e9f else it }, from, to, height)?.let {
                if (it.cx + it.r >= a && it.cx - it.r <= b) out += it
            }
            e += ELEMENT
        }
        return out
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
