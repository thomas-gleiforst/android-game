package com.thomasgleiforst.androidgame.underline

import com.thomasgleiforst.androidgame.common.SavableGame
import com.thomasgleiforst.androidgame.common.SaveReader
import com.thomasgleiforst.androidgame.common.SaveWriter
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.random.Random

/**
 * Plan a metro by night, then watch it work by day. At night you see exactly who will travel
 * tomorrow, and can lay or lift any track for free as long as the total fits what you own. By
 * day the trains run on their own, and the only thing to steer is a little spare power that makes
 * one line run double speed. People still travelling at closing time are angry, and too many end the run.
 * After each day you pick one of three upgrades.
 *
 * Distances are in grid steps: stations sit on whole numbers, [COLS] across and [ROWS] down.
 */
class UnderlineState(private val random: Random = Random.Default) : SavableGame {

    /** What a station is for. People don't want one station, just any station of the right kind. */
    enum class Kind(val plural: String) { HOME("homes"), OFFICE("offices"), SHOP("shops"), PARK("parks") }

    enum class Phase { PLAN, RUSH, REWARD }

    /** What sort of day it is: which kinds people leave from and head for, in [Kind] order. */
    enum class Theme(val title: String, val from: List<Int>, val to: List<Int>) {
        ORDINARY("Ordinary day", listOf(3, 2, 2, 2), listOf(3, 3, 2, 2)),
        WORK("Work day", listOf(6, 1, 1, 1), listOf(1, 7, 1, 1)),
        MARKET("Market day", listOf(4, 2, 1, 2), listOf(1, 1, 7, 1)),
        SUNNY("Sunny day", listOf(4, 2, 2, 1), listOf(1, 1, 1, 7)),
        HOLIDAY("Everyone heads home", listOf(1, 3, 3, 3), listOf(8, 1, 1, 1)),
    }

    enum class Reward(val title: String, val text: String) {
        TRACK("More track", "+$REWARD_TRACK km of track"),
        TRAIN("New train", "One more train for any line"),
        LINE("New line", "One more line, with a train"),
        SEATS("Longer trains", "+2 seats on every train"),
        POWER("Bigger battery", "+3 seconds of boost a day"),
        TUNNEL("Tunnel drill", "The river costs no extra track"),
        SORRY("Free ice cream", "$SORRY_HEALS fewer angry people"),
    }

    class Station(val x: Int, val y: Int, val kind: Kind)

    class Line {
        /** Station numbers in order. A [loop] runs on from the last one to the first. */
        val stops = mutableListOf<Int>()
        var loop = false
        var trains = 0
        val running get() = trains > 0 && stops.size > 1
        val legs get() = if (stops.size < 2) 0 else if (loop) stops.size else stops.size - 1
        fun from(leg: Int) = stops[leg]
        fun to(leg: Int) = stops[(leg + 1) % stops.size]
    }

    /** Someone who will turn up at [station] at [time] and wants to reach a [kind]. */
    class Person(val station: Int, val kind: Int, val time: Float)

    class Train(val line: Int, var at: Int, var dir: Int) {
        /** How far it has got towards the next stop, and how long it still waits at [at]. */
        var along = 0f
        var dwell = 0f
        val riders = mutableListOf<Int>()
    }

    /** [count] people arriving at [station], shown for a moment. */
    class Arrival(val station: Int, val count: Int) { var age = 0f }

    val stations = mutableListOf<Station>()
    val lines = mutableListOf<Line>()
    /** The river's corners, in grid steps. */
    var river: List<Pair<Float, Float>> = emptyList()
        private set
    var people: List<Person> = emptyList()
        private set
    val waiting = mutableListOf<MutableList<Int>>()
    val trains = mutableListOf<Train>()
    val arrivals = mutableListOf<Arrival>()

    var phase = Phase.PLAN
        private set
    var theme = Theme.ORDINARY
        private set
    var day = 1
        private set
    var score = 0
        private set
    /** People left stranded so far. [MAX_ANGRY] of them end the run. */
    var angry = 0
        private set
    /** Days in a row on which everyone got there. */
    var perfectDays = 0
        private set
    var track = START_TRACK
        private set
    var trainCount = START_LINES
        private set
    var seats = START_SEATS
        private set
    var battery = START_POWER
        private set
    var tunnels = false
        private set
    /** The upgrades on offer after a day. */
    var offers: List<Reward> = emptyList()
        private set

    /** The line being edited. */
    var selected = 0
        private set
    /** Why the last edit didn't work, or an empty string. */
    var note = ""
        private set

    /** Seconds into the day. */
    var time = 0f
        private set
    var delivered = 0
        private set
    /** Who got stranded yesterday, and the bonus, for the summary. */
    var missed = 0
        private set
    var bonus = 0
        private set
    /** Seconds of boost left today. */
    var power = 0f
        private set
    /** The line being boosted, or -1. Set while the player holds it. */
    var boosting = -1
    /** Runs the day at double speed. */
    var fast = false
    private var spawned = 0

    override var isGameOver = false
        private set
    override var paused = false
    override val hasProgress get() = day > 1 || phase != Phase.PLAN || lines.any { it.stops.isNotEmpty() }

    private class Plan(val lines: List<Triple<List<Int>, Boolean, Int>>)
    private val undos = ArrayDeque<Plan>()
    val canUndo get() = undos.isNotEmpty()

    override fun reset() {
        phase = Phase.PLAN
        day = 1; score = 0; angry = 0; perfectDays = 0
        track = START_TRACK; trainCount = START_LINES; seats = START_SEATS; battery = START_POWER; tunnels = false
        offers = emptyList(); missed = 0; bonus = 0
        isGameOver = false
        paused = false
        fast = false
        selected = 0
        lines.clear()
        repeat(START_LINES) { lines += Line() }
        stations.clear()
        clearDay()
        river = digRiver()
        for (kind in listOf(Kind.HOME, Kind.OFFICE, Kind.SHOP, Kind.HOME)) addStation(kind)
        planDay()
    }

    private fun clearDay() {
        time = 0f; delivered = 0; spawned = 0; power = battery; boosting = -1
        trains.clear(); arrivals.clear(); waiting.clear()
        undos.clear()
        note = ""
    }

    // ---- The city ----

    /** A river from the left edge to the right, wandering through the middle. */
    private fun digRiver(): List<Pair<Float, Float>> {
        val out = mutableListOf<Pair<Float, Float>>()
        var x = -2f
        var y = ROWS / 2f - 1f + random.nextInt(2)
        out += x to y
        while (x < COLS + 1) {
            x += 1 + random.nextInt(2); out += x to y
            val step = if (y > ROWS / 2f + 1f) -1 else if (y < ROWS / 2f - 2f) 1 else if (random.nextBoolean()) 1 else -1
            x += 1; y += step; out += x to y
        }
        return out
    }

    private fun addStation(kind: Kind): Boolean {
        val reach = 2.3f + day * 0.45f
        val cells = (0 until COLS).flatMap { x -> (0 until ROWS).map { y -> x to y } }.shuffled(random)
        val free = cells.filter { (x, y) ->
            stations.all { max(abs(it.x - x), abs(it.y - y)) >= 2 } &&
                river.zipWithNext().all { (a, b) -> gap(x.toFloat(), y.toFloat(), a, b) > 0.6f }
        }
        // Somewhere not under a line that's already there, and nearer the middle early on.
        val clear = free.filter { (x, y) ->
            lines.all { l -> (0 until l.legs).all { leg -> legPath(l.from(leg), l.to(leg)).zipWithNext().all { (a, b) -> gap(x.toFloat(), y.toFloat(), a, b) > 0.6f } } }
        }
        fun near(c: Pair<Int, Int>) = abs(c.first - (COLS - 1) / 2f) <= reach && abs(c.second - (ROWS - 1) / 2f) <= reach + 0.6f
        val spot = clear.firstOrNull(::near) ?: clear.firstOrNull() ?: free.firstOrNull() ?: return false
        stations += Station(spot.first, spot.second, kind)
        paths.clear()
        return true
    }

    /** Decides who travels today. */
    private fun planDay() {
        val themes = Theme.entries.filter { t -> t != Theme.ORDINARY && t != theme && (t != Theme.SUNNY || stations.any { it.kind == Kind.PARK }) }
        theme = if (day < 3 || day % 2 == 0) Theme.ORDINARY else themes.random(random)
        people = List(crowdOn(day)) {
            val from = pick(stations.indices.toList()) { theme.from[stations[it].kind.ordinal] }
            val to = pick(Kind.entries.filter { k -> k != stations[from].kind && stations.any { it.kind == k } }) { theme.to[it.ordinal] }
            Person(from, to.ordinal, random.nextFloat() * ARRIVE_UNTIL)
        }.sortedBy { it.time }
        routes = null
    }

    private fun <T> pick(from: List<T>, weight: (T) -> Int): T {
        var roll = random.nextInt(from.sumOf(weight))
        return from.first { roll -= weight(it); roll < 0 }
    }

    /** How many people will leave [station] for each kind today. */
    fun expected(station: Int): IntArray = IntArray(Kind.entries.size).also { n -> people.forEach { if (it.station == station) n[it.kind]++ } }

    // ---- Track ----

    private val paths = HashMap<Int, List<Pair<Float, Float>>>()

    /** The corners of the track between two stations: one straight and one diagonal piece. */
    fun legPath(a: Int, b: Int): List<Pair<Float, Float>> {
        if (a > b) return legPath(b, a).asReversed()
        return paths.getOrPut(a * 100 + b) { route(a, b) }
    }

    private fun route(a: Int, b: Int): List<Pair<Float, Float>> {
        val s = stations[a]
        val e = stations[b]
        val dx = e.x - s.x
        val dy = e.y - s.y
        val diagonal = min(abs(dx), abs(dy))
        val start = s.x.toFloat() to s.y.toFloat()
        val end = e.x.toFloat() to e.y.toFloat()
        if (diagonal == 0 || abs(dx) == abs(dy)) return listOf(start, end)
        val ox = dx.sign * diagonal
        val oy = dy.sign * diagonal
        // Turn early or late, whichever keeps clear of other stations and then the river.
        return listOf(
            listOf(start, (s.x + ox).toFloat() to (s.y + oy).toFloat(), end),
            listOf(start, (e.x - ox).toFloat() to (e.y - oy).toFloat(), end),
        ).minBy { path ->
            val hits = stations.indices.count { i ->
                i != a && i != b && path.zipWithNext().any { (p, q) -> gap(stations[i].x.toFloat(), stations[i].y.toFloat(), p, q) < 0.5f }
            }
            hits * 100 + crossings(path)
        }
    }

    private fun crossings(path: List<Pair<Float, Float>>): Int =
        path.zipWithNext().sumOf { (a, b) -> river.zipWithNext().count { (c, d) -> cross(a, b, c, d) } }

    fun legLength(a: Int, b: Int): Float = legPath(a, b).zipWithNext().sumOf { (p, q) -> hypot(q.first - p.first, q.second - p.second).toDouble() }.toFloat()

    /** What track between two stations costs, in km. */
    fun legCost(a: Int, b: Int): Int = legLength(a, b).roundToInt() + if (tunnels) 0 else crossings(legPath(a, b)) * RIVER_COST

    private fun cost(line: Line) = (0 until line.legs).sumOf { legCost(line.from(it), line.to(it)) }
    val trackUsed get() = lines.sumOf(::cost)
    val trackLeft get() = track - trackUsed
    val spareTrains get() = trainCount - lines.sumOf { it.trains }

    // ---- Planning ----

    fun select(line: Int) {
        if (phase != Phase.PLAN || line !in lines.indices) return
        selected = line
        note = ""
    }

    /** Remembers the lines as they are, for undo. Call once before each gesture. */
    fun mark() {
        if (phase != Phase.PLAN) return
        undos.addLast(snapshot())
        if (undos.size > 60) undos.removeFirst()
        note = ""
    }

    /** Forgets the last [mark] if nothing changed since. */
    fun settle() {
        if (undos.isNotEmpty() && undos.last().lines == snapshot().lines) undos.removeLast()
    }

    fun undo() {
        if (phase != Phase.PLAN) return
        restore(undos.removeLastOrNull() ?: return)
        note = ""
    }

    private fun snapshot() = Plan(lines.map { Triple(it.stops.toList(), it.loop, it.trains) })

    private fun restore(plan: Plan) {
        plan.lines.forEachIndexed { i, (stops, loop, n) ->
            lines[i].apply { this.stops.clear(); this.stops += stops; this.loop = loop; trains = n }
        }
        routes = null
    }

    /** Makes a change to the selected line, and takes it back if there isn't enough track. */
    private fun edit(change: Line.() -> Unit): Boolean {
        if (phase != Phase.PLAN) return false
        val before = snapshot()
        val usedBefore = trackUsed
        val line = lines[selected]
        line.change()
        if (line.stops.size < 3) line.loop = false
        if (trackUsed > track && trackUsed > usedBefore) {
            val short = trackUsed - track
            restore(before)
            note = "That needs $short km more track"
            return false
        }
        if (line.stops.size < 2 && line.trains > 0) line.trains = 0
        if (line.stops.size > 1 && line.trains == 0) {
            if (spareTrains > 0) line.trains = 1 else note = "This line needs a train. Take one from another line."
        }
        if (note.startsWith("That needs")) note = ""
        routes = null
        return true
    }

    /** Takes [station] off the selected line, or adds it where it costs the least track. */
    fun tapStation(station: Int): Boolean {
        val line = lines.getOrNull(selected) ?: return false
        if (station in line.stops) return edit { stops.remove(station); if (stops.size == 1) stops.clear() }
        if (line.stops.isEmpty()) { note = "Drag from one station to another"; return false }
        val n = line.stops.size
        val slots = if (line.loop) 1..n else 0..n
        val slot = slots.minBy { added(line, it, station) }
        return edit { stops.add(slot, station) }
    }

    /** The extra track for putting [station] in as stop number [slot]. */
    private fun added(line: Line, slot: Int, station: Int): Int {
        val before = line.stops.getOrNull(slot - 1)
        val after = line.stops.getOrNull(slot) ?: if (line.loop) line.stops.first() else null
        return (before?.let { legCost(it, station) } ?: 0) + (after?.let { legCost(station, it) } ?: 0) -
            (if (before != null && after != null) legCost(before, after) else 0)
    }

    /**
     * The player dragged from station [a] to [b]. From an end of the line that extends it, back
     * along the line lifts track, and end to end closes a loop. Otherwise the new station joins
     * next to the one it was dragged to or from.
     */
    fun connect(a: Int, b: Int): Boolean {
        if (a == b) return false
        var line = lines.getOrNull(selected) ?: return false
        if (line.stops.isNotEmpty() && a !in line.stops && b !in line.stops) {
            val empty = lines.indexOfFirst { it.stops.isEmpty() }
            if (empty < 0) { note = "All your lines are in use. Drag from the line you picked, or clear it."; return false }
            selected = empty
            line = lines[empty]
        }
        val stops = line.stops
        if (stops.isEmpty()) return edit { this.stops += a; this.stops += b }
        val isEnd = !line.loop && (a == stops.first() || a == stops.last())
        if (a in stops && b in stops) {
            val ia = stops.indexOf(a)
            val ib = stops.indexOf(b)
            return when {
                isEnd && abs(ia - ib) == 1 -> edit { this.stops.remove(a); if (this.stops.size == 1) this.stops.clear() }
                isEnd && abs(ia - ib) == stops.size - 1 -> edit { loop = true }
                else -> false
            }
        }
        if (isEnd) return edit { if (a == this.stops.last()) this.stops.add(b) else this.stops.add(0, b) }
        val anchor = if (a in stops) a else b
        val new = if (a in stops) b else a
        val i = stops.indexOf(anchor)
        val end = !line.loop && (i == 0 || i == stops.lastIndex)
        val slot = when {
            end -> if (i == 0) 0 else stops.size
            line.loop && i == 0 -> listOf(1, stops.size).minBy { added(line, it, new) }
            else -> listOf(i, i + 1).minBy { added(line, it, new) }
        }
        return edit { this.stops.add(slot, new) }
    }

    /** The player pulled the track of [leg] over to [station]. */
    fun insert(leg: Int, station: Int): Boolean {
        if (station in lines[selected].stops || leg !in 0 until lines[selected].legs) return false
        return edit { stops.add(leg + 1, station) }
    }

    fun clearLine() {
        mark()
        edit { stops.clear(); loop = false }
        settle()
    }

    fun addTrain() {
        val line = lines[selected]
        if (phase != Phase.PLAN || spareTrains <= 0 || line.stops.size < 2) return
        if (line.trains >= MAX_TRAINS) { note = "$MAX_TRAINS trains is the most a line can take"; return }
        mark(); line.trains++; routes = null
    }

    fun removeTrain() {
        val line = lines[selected]
        if (phase != Phase.PLAN || line.trains <= 0) return
        mark(); line.trains--; routes = null
    }

    /** People today who can't get where they want to with the lines as planned. */
    val withoutRoute: Int get() = people.count { !canTravel(it.station, it.kind) }
    /** Seconds from [station] to the nearest [kind], with the usual waits. */
    fun tripTime(station: Int, kind: Int) = routes().cost[kind][station]
    fun canTravel(station: Int, kind: Int) = routes().cost[kind][station] < NO_WAY

    // ---- Finding the way ----

    /** How long it takes to get from each station to each kind, and from each spot on each line. */
    private class Routes(val cost: Array<FloatArray>, val stay: List<Array<Array<FloatArray>>>)
    private var routes: Routes? = null

    private fun routes() = routes ?: findRoutes().also { routes = it }

    private fun rideTime(a: Int, b: Int) = legLength(a, b) / SPEED + STOP_TIME

    private fun findRoutes(): Routes {
        val kinds = Kind.entries.size
        val cost = Array(kinds) { k -> FloatArray(stations.size) { if (stations[it].kind.ordinal == k) 0f else NO_WAY } }
        // stay[line][kind][0 for backwards, 1 for forwards][stop]: time to go on from that stop without getting off.
        val stay = lines.map { l -> Array(kinds) { Array(2) { FloatArray(l.stops.size) { NO_WAY } } } }
        val rides = lines.map { l -> FloatArray(l.legs) { rideTime(l.from(it), l.to(it)) } }
        // Waiting for a train takes half the gap between trains on average.
        val waits = lines.mapIndexed { i, l -> if (l.running) rides[i].sum() * (if (l.loop) 1f else 2f) / l.trains / 2f else NO_WAY }
        var changed = true
        var rounds = 0
        while (changed && rounds++ < 12) {
            changed = false
            lines.forEachIndexed { i, l ->
                if (!l.running) return@forEachIndexed
                val n = l.stops.size
                for (k in 0 until kinds) for (forward in 0..1) {
                    val best = stay[i][k][forward]
                    // Twice around settles loops too.
                    for (step in 0 until n * 2) {
                        val at = (if (forward == 1) n * 2 - 1 - step else step) % n
                        val next = if (forward == 1) at + 1 else at - 1
                        if (!l.loop && next !in 0 until n) continue
                        val to = (next + n) % n
                        val ride = rides[i][if (forward == 1) at else to]
                        best[at] = min(best[at], ride + min(best[to], cost[k][l.stops[to]]))
                    }
                    for (at in 0 until n) {
                        val total = waits[i] + best[at]
                        if (total < cost[k][l.stops[at]] - 0.001f) { cost[k][l.stops[at]] = total; changed = true }
                    }
                }
            }
        }
        return Routes(cost, stay)
    }

    private fun stayCost(t: Train, kind: Int) = routes().stay[t.line][kind][if (t.dir > 0) 1 else 0][t.at]

    // ---- The day ----

    val canOpen get() = phase == Phase.PLAN && lines.any { it.running }

    fun open() {
        if (!canOpen) return
        clearDay()
        stations.forEach { _ -> waiting += mutableListOf<Int>() }
        phase = Phase.RUSH
        lines.forEachIndexed { i, l ->
            if (!l.running) return@forEachIndexed
            repeat(l.trains) { n ->
                // Spread over the line there and back, so they don't bunch up.
                val lap = if (l.loop) l.stops.size else (l.stops.size - 1) * 2
                val at = n * lap / l.trains
                trains += if (l.loop) Train(i, at, if (n % 2 == 0) 1 else -1)
                else if (at < l.stops.size - 1) Train(i, at, 1) else Train(i, lap - at, -1)
            }
        }
        trains.forEach { it.dwell = STOP_TIME }
    }

    fun update(dt: Float) {
        if (paused || isGameOver) return
        arrivals.forEach { it.age += dt }
        arrivals.removeAll { it.age > ARRIVAL_SHOWN }
        if (phase != Phase.RUSH) return
        // Small steps, so double speed and slow frames play out alike.
        var left = if (fast) dt * 2 else dt
        while (left > 0f && phase == Phase.RUSH) {
            step(min(left, STEP))
            left -= STEP
        }
    }

    private fun step(dt: Float) {
        time += dt
        while (spawned < people.size && people[spawned].time <= time) people[spawned++].let { waiting[it.station] += it.kind }
        val boosted = if (power > 0f) boosting else -1
        if (boosted in lines.indices && lines[boosted].running) power = max(0f, power - dt)
        for (t in trains) move(t, if (t.line == boosted) dt * BOOST else dt)
        // Close early when nobody is left who could still get anywhere.
        val done = spawned == people.size && trains.all { it.riders.isEmpty() } &&
            waiting.indices.all { s -> waiting[s].all { !canTravel(s, it) } }
        if (time >= DAY_LENGTH || done) closeDay()
    }

    private fun move(t: Train, dt: Float) {
        val line = lines[t.line]
        if (t.dwell > 0f) {
            t.dwell -= dt
            if (t.dwell <= 0f) { board(t); t.along = 0f }
            return
        }
        t.along += SPEED * dt
        val next = Math.floorMod(t.at + t.dir, line.stops.size)
        if (t.along < legLength(line.stops[t.at], line.stops[next])) return
        t.at = next
        t.along = 0f
        t.dwell = STOP_TIME
        if (!line.loop && (next == 0 || next == line.stops.lastIndex)) t.dir = if (next == 0) 1 else -1
        val here = line.stops[next]
        val arrived = t.riders.count { it == stations[here].kind.ordinal }
        if (arrived > 0) {
            t.riders.removeAll { it == stations[here].kind.ordinal }
            delivered += arrived
            score += arrived * POINTS
            arrivals += Arrival(here, arrived)
        }
        // Change trains where that's quicker than riding on.
        val changing = t.riders.filter { routes().cost[it][here] < stayCost(t, it) }
        changing.forEach { t.riders.remove(it); waiting[here] += it }
    }

    private fun board(t: Train) {
        val here = lines[t.line].stops[t.at]
        val queue = waiting[here].iterator()
        while (t.riders.size < seats && queue.hasNext()) {
            val kind = queue.next()
            // A train that's here now is worth taking if it beats waiting for the best one.
            if (stayCost(t, kind) <= routes().cost[kind][here] && stayCost(t, kind) < NO_WAY) { t.riders += kind; queue.remove() }
        }
    }

    private fun closeDay() {
        missed = people.size - delivered
        boosting = -1
        angry += missed
        bonus = 0
        if (missed == 0) {
            perfectDays++
            bonus = PERFECT_POINTS * min(perfectDays, MAX_PERFECT)
            score += bonus
            angry = max(0, angry - PERFECT_HEALS)
        } else perfectDays = 0
        trains.clear()
        if (angry >= MAX_ANGRY) { isGameOver = true; return }
        phase = Phase.REWARD
        val lineAllowed = lines.size < MAX_LINES
        offers = Reward.entries.filter {
            when (it) {
                Reward.LINE -> lineAllowed
                Reward.TRAIN -> trainCount < lines.size * MAX_TRAINS
                Reward.SEATS -> seats < MAX_SEATS
                Reward.TUNNEL -> !tunnels
                Reward.SORRY -> angry >= 5
                Reward.POWER -> battery < MAX_POWER
                else -> true
            }
        }.shuffled(random).take(3).sorted()
    }

    fun choose(reward: Reward) {
        if (phase != Phase.REWARD || reward !in offers) return
        when (reward) {
            Reward.TRACK -> track += REWARD_TRACK
            Reward.TRAIN -> trainCount++
            Reward.LINE -> { lines += Line(); trainCount++ }
            Reward.SEATS -> seats += 2
            Reward.POWER -> battery += 3f
            Reward.TUNNEL -> tunnels = true
            Reward.SORRY -> angry = max(0, angry - SORRY_HEALS)
        }
        offers = emptyList()
        day++
        if (stations.size < MAX_STATIONS) {
            // A park opens first, then whatever there's least of, with plenty of homes.
            val scarce = Kind.entries.minBy { k -> stations.count { it.kind == k } * (if (k == Kind.HOME) 1 else 2) * 10 + random.nextInt(10) }
            if (addStation(if (day == 2) Kind.PARK else scarce)) track += STATION_TRACK
        }
        phase = Phase.PLAN
        clearDay()
        planDay()
    }

    // ---- Saving ----

    override fun save(out: SaveWriter) {
        out.int(SAVE_VERSION).int(phase.ordinal).int(theme.ordinal).int(day).int(score).int(angry).int(perfectDays)
        out.int(track).int(trainCount).int(seats).float(battery).bool(tunnels).int(selected)
        out.float(time).int(delivered).int(spawned).int(missed).int(bonus).float(power).bool(fast)
        out.int(river.size); river.forEach { out.float(it.first).float(it.second) }
        out.int(stations.size); stations.forEach { out.int(it.x).int(it.y).int(it.kind.ordinal) }
        out.int(lines.size); lines.forEach { out.bool(it.loop).int(it.trains); out.ints(it.stops) }
        out.int(people.size); people.forEach { out.int(it.station).int(it.kind).float(it.time) }
        out.int(waiting.size); waiting.forEach { out.ints(it) }
        out.int(trains.size); trains.forEach { out.int(it.line).int(it.at).int(it.dir).float(it.along).float(it.dwell); out.ints(it.riders) }
        out.ints(offers.map { it.ordinal })
    }

    override fun load(input: SaveReader) {
        check(input.int() == SAVE_VERSION)
        phase = Phase.entries[input.int()]; theme = Theme.entries[input.int()]
        day = input.int(); score = input.int(); angry = input.int(); perfectDays = input.int()
        track = input.int(); trainCount = input.int(); seats = input.int(); battery = input.float(); tunnels = input.bool()
        selected = input.int()
        arrivals.clear(); undos.clear(); paths.clear()
        note = ""; boosting = -1; routes = null; isGameOver = false
        time = input.float(); delivered = input.int(); spawned = input.int(); missed = input.int(); bonus = input.int()
        power = input.float(); fast = input.bool()
        river = List(input.int()) { input.float() to input.float() }
        stations.clear(); repeat(input.int()) { stations += Station(input.int(), input.int(), Kind.entries[input.int()]) }
        lines.clear()
        repeat(input.int()) { lines += Line().apply { loop = input.bool(); trains = input.int(); stops += input.ints() } }
        check(selected in lines.indices && lines.all { l -> l.stops.all { it in stations.indices } })
        people = List(input.int()) { Person(input.int(), input.int(), input.float()) }
        waiting.clear(); repeat(input.int()) { waiting += input.ints().toMutableList() }
        check(phase != Phase.RUSH || waiting.size == stations.size)
        trains.clear()
        repeat(input.int()) {
            trains += Train(input.int(), input.int(), input.int()).apply { along = input.float(); dwell = input.float(); riders += input.ints() }
        }
        offers = input.ints().map { Reward.entries[it] }
    }

    private fun SaveWriter.ints(list: List<Int>) { int(list.size); list.forEach { int(it) } }
    private fun SaveReader.ints() = List(int()) { int() }

    /** Test and tutorial hook: a small made-up city with no river and nobody in it. */
    internal fun stage(vararg city: Station, riverAt: List<Pair<Float, Float>> = emptyList(), crowd: List<Person> = emptyList()) {
        stations.clear(); stations += city
        river = riverAt
        people = crowd.sortedBy { it.time }
        lines.forEach { it.stops.clear(); it.loop = false; it.trains = 0 }
        paths.clear()
        clearDay()
        routes = null
    }

    // Last, so every field above is set up by now.
    init { reset() }

    companion object {
        const val COLS = 8
        const val ROWS = 10
        const val START_LINES = 2
        const val MAX_LINES = 6
        /** The most trains on one line. */
        const val MAX_TRAINS = 4
        const val MAX_STATIONS = 16
        const val START_TRACK = 14
        /** Track that comes with each new station. */
        const val STATION_TRACK = 4
        const val REWARD_TRACK = 8
        const val RIVER_COST = 3
        const val START_SEATS = 6
        const val MAX_SEATS = 10
        const val START_POWER = 6f
        const val MAX_POWER = 18f
        const val MAX_ANGRY = 30
        const val SORRY_HEALS = 10
        const val PERFECT_HEALS = 2
        const val POINTS = 10
        const val PERFECT_POINTS = 50
        const val MAX_PERFECT = 5
        /** Seconds from opening to closing, and until the last person turns up. */
        const val DAY_LENGTH = 45f
        const val ARRIVE_UNTIL = 26f
        /** Grid steps per second, and seconds at each stop. */
        const val SPEED = 1.7f
        const val STOP_TIME = 0.5f
        const val BOOST = 2f
        const val ARRIVAL_SHOWN = 1f
        const val NO_WAY = 1e6f
        private const val STEP = 1f / 60f
        private const val SAVE_VERSION = 1

        /** People on [day]. It pulls ahead of what trains can carry, so every run ends. */
        fun crowdOn(day: Int): Int = 9 + day * 2 + day * day * day / 20

        /** How far [x], [y] is from the straight piece between [a] and [b]. */
        fun gap(x: Float, y: Float, a: Pair<Float, Float>, b: Pair<Float, Float>): Float {
            val dx = b.first - a.first
            val dy = b.second - a.second
            val along = (((x - a.first) * dx + (y - a.second) * dy) / (dx * dx + dy * dy)).coerceIn(0f, 1f)
            return hypot(x - a.first - dx * along, y - a.second - dy * along)
        }

        /** Whether two straight pieces cross. Touching at the start of the second one counts once. */
        private fun cross(a: Pair<Float, Float>, b: Pair<Float, Float>, c: Pair<Float, Float>, d: Pair<Float, Float>): Boolean {
            fun side(p: Pair<Float, Float>, q: Pair<Float, Float>, r: Pair<Float, Float>) =
                (q.first - p.first) * (r.second - p.second) - (q.second - p.second) * (r.first - p.first) >= 0f
            return side(a, b, c) != side(a, b, d) && side(c, d, a) != side(c, d, b)
        }
    }
}
