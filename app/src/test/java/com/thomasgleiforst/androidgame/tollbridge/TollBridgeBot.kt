package com.thomasgleiforst.androidgame.tollbridge

import com.thomasgleiforst.androidgame.tollbridge.TollBridgeState.Phase
import java.util.stream.Collectors
import kotlin.random.Random

/**
 * Builds textbook trusses, strengthens what gets close to its limit, and stops when the next
 * vehicle looks too heavy or three extra have crossed. It judges weights a little wrong, like a person would.
 */
class TollBridgeBot(private val s: TollBridgeState, seed: Int) {
    private val eye = Random(seed)
    val log = mutableListOf<String>()

    private fun deck(g: Gorge) = (0 until g.gap).map { Piece(Spot(it, 0), Spot(it + 1, 0), Material.ROAD) }

    /** A truss [h] cells above (or below) the road between [from] and [to], leaning to the middle. */
    private fun truss(g: Gorge, h: Int, below: Boolean, cliff: Boolean): List<Piece> {
        val y = if (below) -h else h
        val n = g.gap
        val out = mutableListOf<Piece>()
        fun add(ax: Int, ay: Int, bx: Int, by: Int) { out += Piece(Spot(ax, ay), Spot(bx, by), Material.WOOD) }
        for (row in 1..h) {
            val lo = if (below) -row else row
            val inner = lo + if (below) 1 else -1
            val a = if (cliff) 0 else row
            val b = n - a
            if (b < a) break
            for (x in a until b) add(x, lo, x + 1, lo)
            for (x in a..b) if (!(cliff && (x == 0 || x == n))) add(x, inner, x, lo)
            // Diagonals, mirrored about the middle.
            for (x in 0 until n) {
                val left = x < n / 2
                if (x in a - 1..b) {
                    if (left && x + 1 <= b) add(x, inner, x + 1, lo) else if (!left && x >= a) add(x + 1, inner, x, lo)
                }
            }
        }
        return out.filter { p -> !g.inLane(p.a, p.b) && p.a.x in 0..n && p.b.x in 0..n && y != 0 }
    }

    private fun cables(g: Gorge): List<Piece> = (1..4).filter { it < g.gap && it % 2 == 1 }.flatMap {
        listOf(Piece(Spot(0, 2), Spot(it, 0), Material.CABLE), Piece(Spot(g.gap, 2), Spot(g.gap - it, 0), Material.CABLE))
    }

    private fun fan(g: Gorge): List<Piece> {
        val i = g.island ?: return emptyList()
        val out = mutableListOf<Piece>()
        for (y in i.y until -1) out += Piece(Spot(i.x, y), Spot(i.x, y + 1), Material.STEEL)
        for (dx in -1..1) out += Piece(Spot(i.x, -1), Spot(i.x + dx, 0), Material.STEEL)
        return out
    }

    private fun designs(g: Gorge): List<List<Piece>> {
        val trusses = listOf(1, 2).flatMap { h -> listOf(truss(g, h, false, false), truss(g, h, true, g.cliff >= h)) }
        val extras = buildList {
            add(emptyList())
            if (g.posts) add(cables(g))
            if (g.island != null) add(fan(g))
        }
        return (trusses + listOf(emptyList())).flatMap { t -> extras.map { e -> tidy(deck(g) + t + e) } }
    }

    private fun tidy(all: List<Piece>): List<Piece> = all.fold(mutableListOf()) { out, p -> if (out.none { it.joins(p.a, p.b) }) out += p; out }

    /** Strengthens [start] until it holds [tonnes] with some to spare, or returns null. */
    fun strengthen(start: List<Piece>, tonnes: Float, budget: Int): List<Piece>? {
        var now = start
        repeat(12) {
            val run = Crossing(s.gorge, now, tonnes)
            val ok = run.finish(stopAtBreak = true) == Crossing.Result.CROSSED
            if (ok && run.peak < 0.9f) return now.takeIf { it.sumOf { p -> p.cost } <= budget }
            var changed = false
            now = run.struts.map {
                val p = it.piece
                val stronger = when (p.material) { Material.WOOD -> Material.STEEL; Material.ROAD -> Material.HIGHWAY; else -> null }
                if (stronger != null && it.peak > 0.7f) { changed = true; p.copy(stronger) } else p
            }
            if (!changed) return null
        }
        return null
    }

    private fun worth(ps: List<Piece>) = ps.sumOf { it.cost }

    private fun build(ps: List<Piece>) {
        s.mirror = false
        s.clear()
        // Pieces need a joint to start from, so keep going round until all are in.
        val left = ps.toMutableList()
        while (left.isNotEmpty()) {
            val p = left.firstOrNull { s.isJoint(it.a) || s.isJoint(it.b) } ?: break
            check(s.lay(p.a, p.b, p.material) == null) { "can't lay ${p.a} ${p.b} ${p.material}" }
            left -= p
        }
    }

    private fun money() = s.cash + worth(s.pieces)

    /** Cheapest design for [tonnes], or null. */
    fun best(tonnes: Float, budget: Int = money()) = designs(s.gorge).parallelStream().map { listOfNotNull(strengthen(it, tonnes, budget)) }.collect(Collectors.toList()).flatten().minByOrNull(::worth)

    fun play(maxLevel: Int = 60): Int {
        while (s.phase != Phase.OVER && s.level <= maxLevel) {
            val guess = 0.85f + eye.nextFloat() * 0.3f
            val before = money()
            val crossedBefore = s.crossed
            if (s.crossed < s.need || (s.lives > 1 && s.crossed < s.need + 3)) {
                val plan = best(s.nextWeight * guess)
                if (plan == null && s.canMoveOn) { done(); continue }
                plan?.let(::build)
                if (!s.roadDone) build(deck(s.gorge))
            } else { done(); continue }
            s.send()
            while (s.phase == Phase.CROSSING) s.update(0.05f)
            if (s.crossed == crossedBefore) {
                log += "L${s.level} gap ${s.gorge.gap} failed at ${s.nextWeight} t, money $before"
                if (s.canMoveOn) done()
            }
        }
        return s.score
    }

    private fun done() {
        log += "L${s.level} ${s.gorge.gap}c${s.gorge.cliff}${if (s.gorge.posts) "P" else ""}${if (s.gorge.island != null) "I" else ""}${if (s.gorge.hasLane) "L" else ""}: ${s.crossed} over, bridge ${worth(s.pieces)}, cash ${s.cash}, lives ${s.lives}, score ${s.score}"
        s.moveOn()
    }
}
