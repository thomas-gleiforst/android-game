package com.thomasgleiforst.androidgame.shortcut

import com.thomasgleiforst.androidgame.shortcut.ShortcutState.Companion.CELLS
import com.thomasgleiforst.androidgame.shortcut.ShortcutState.Companion.length
import com.thomasgleiforst.androidgame.shortcut.ShortcutState.Companion.neighbour
import com.thomasgleiforst.androidgame.shortcut.ShortcutState.Perk

/**
 * Paves one road every [think] seconds, for the home where it saves the most time for its price,
 * and puts roundabouts on the busiest junctions. It never takes a road up or plans ahead.
 */
class ShortcutBot(private val s: ShortcutState, private val think: Float = 2f) {
    private val busy = IntArray(CELLS)

    fun play(maxSeconds: Float = 2_400f, each: () -> Unit = {}): Int {
        var t = 0f
        var wait = think
        while (!s.isGameOver && t < maxSeconds) {
            if (s.offers.isNotEmpty()) s.choose(s.offers.minBy(::rank))
            s.update(DT)
            t += DT
            wait -= DT
            if (wait <= 0f) { act(); wait = think }
            each()
        }
        return s.score
    }

    private fun rank(perk: Perk) = when (perk) {
        Perk.HEART -> if (s.hearts <= 2) 0 else 3
        Perk.ASPHALT -> 1
        Perk.CALM -> 2
        Perk.ROUNDABOUTS -> 4
        Perk.TYRES -> 5
        Perk.GEAR -> 6
    }

    private fun act() {
        for (c in s.cars) if (c.to >= 0) busy[c.to]++
        if (s.kits > 0 || s.asphalt > 45) (0 until CELLS).filter { s.isJunction(it) && !s.hasRoundabout(it) }.maxByOrNull { busy[it] }?.let(s::toggleRoundabout)
        val homes = s.buildings.filter { !it.isPlace && s.tripTime(it) > s.patience * 0.3f }
        val best = homes.mapNotNull { h -> plan(h)?.let { h to it } }
            .maxByOrNull { (h, p) -> (s.tripTime(h) - p.seconds) / (p.price + 2f) } ?: return
        val (home, plan) = best
        if (s.tripTime(home) - plan.seconds < 1f || plan.price > s.asphalt) return
        plan.cells.zipWithNext { a, b -> s.pave(a, b) }
    }

    private class Plan(val cells: List<Int>, val price: Int, val seconds: Float)

    /** The best mix of short and cheap from [home] to one of its places. */
    private fun plan(home: ShortcutState.Building): Plan? {
        val cost = FloatArray(CELLS) { Float.MAX_VALUE }
        val from = IntArray(CELLS) { -1 }
        val done = BooleanArray(CELLS)
        cost[home.cell] = 0f
        while (true) {
            val c = (0 until CELLS).filter { !done[it] && cost[it] < Float.MAX_VALUE }.minByOrNull { cost[it] } ?: return null
            done[c] = true
            val b = s.buildingAt(c)
            if (b != null && b.isPlace && b.color == home.color) {
                val cells = generateSequence(c) { from[it].takeIf { p -> p >= 0 } }.toList().reversed()
                val price = cells.sumOf { s.price(it) }
                return Plan(cells, price, cells.zipWithNext { x, y -> length(ShortcutState.direction(x, y)) }.sum() / ShortcutState.ROAD_SPEED)
            }
            if (b != null && c != home.cell) continue
            for (d in 0 until 8) {
                val n = neighbour(c, d)
                if (n < 0 || done[n]) continue
                if (d % 2 == 1 && !s.linked(c, d)) {
                    val side = neighbour(c, d - 1)
                    if (s.linked(side, ShortcutState.direction(side, neighbour(c, (d + 1) % 8)))) continue
                }
                val joins = if (!s.linked(c, d) && s.hasRoad(n)) 0.6f else 0f
                val total = cost[c] + length(d) / ShortcutState.ROAD_SPEED + s.price(n) * 0.35f + joins
                if (total < cost[n]) { cost[n] = total; from[n] = c }
            }
        }
    }

    private companion object { const val DT = 1f / 20f }
}
