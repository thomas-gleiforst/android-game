package com.thomasgleiforst.androidgame.shortcut

import com.thomasgleiforst.androidgame.common.SavableGame
import com.thomasgleiforst.androidgame.common.SaveReader
import com.thomasgleiforst.androidgame.common.SaveWriter
import java.util.PriorityQueue
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.random.Random

/**
 * Road building for drivers who don't wait for roads. Cars set off from homes to the nearest
 * place of their colour, straight over the grass if they have to, which is slow and wears a
 * track. Paving makes them fast, and a worn track costs half as much to pave. Every driver has a
 * limited temper: one who runs out of it gives up and costs a heart.
 *
 * The town is a [COLS] by [ROWS] grid of squares, numbered row by row. Roads are links between
 * the middles of neighbouring squares, diagonals included, so two roads side by side stay apart
 * unless you join them.
 */
class ShortcutState(private val random: Random = Random.Default) : SavableGame {

    enum class Ground { GRASS, WOODS, WATER }

    /** What the crew can bring at the end of a day. */
    enum class Perk(val title: String, val text: String, val most: Int = Int.MAX_VALUE) {
        ASPHALT("Extra load", "$EXTRA_LOAD more asphalt"),
        ROUNDABOUTS("Roundabouts", "$KITS_PER_PERK more roundabouts"),
        HEART("Fresh start", "Get a heart back"),
        CALM("Calm radio", "Drivers keep their temper 12% longer", most = 4),
        TYRES("Chunky tyres", "Cars cross grass 20% faster", most = 2),
        GEAR("Heavy gear", "Woods and water cost 1 less to build through", most = 3),
    }

    class Building(val cell: Int, val color: Int, val isPlace: Boolean) {
        /** Seconds since it was built. */
        var age = 0f
        /** Seconds until the next driver sets off (homes only). */
        var nextCar = 0f
    }

    /** A car on its way from the middle of [from] to the middle of [to], or still at home while [to] is -1. */
    class Car(val color: Int, var from: Int, val patience: Float) {
        /** The square before [from], for drawing the turn. */
        var prev = -1
        var to = -1
        /** Where it goes after [to], once the way is clear. */
        var next = -1
        /** How far it has come from [from], in squares. */
        var pos = 0f
        var speed = 0f
        var left = patience
        /** 1 when it sets off, 0 when the driver gives up. */
        val temper get() = (left / patience).coerceIn(0f, 1f)
        val happy get() = temper >= HAPPY
    }

    enum class EffectKind { ARRIVED, GAVE_UP, HONK }
    class Effect(val kind: EffectKind, val x: Float, val y: Float, val color: Int, val points: Int = 0) { var age = 0f }

    var score = 0; private set
    var hearts = HEARTS; private set
    var day = 1; private set
    /** Seconds into the day. */
    var dayTime = 0f; private set
    var asphalt = START_ASPHALT; private set
    var kits = 1; private set
    /** The two perks to choose from after a day; empty while the town is running. */
    var offers: List<Perk> = emptyList(); private set
    val perks = IntArray(Perk.entries.size)
    val buildings = mutableListOf<Building>()
    val cars = mutableListOf<Car>()
    val effects = mutableListOf<Effect>()
    /** Where the last driver gave up, to show what went wrong. */
    var lastGiveUp = -1; private set

    private val ground = Array(CELLS) { Ground.GRASS }
    private val links = IntArray(CELLS)
    /** What was paid for the road on each square, to give back. 0 means there is none. */
    private val paid = IntArray(CELLS)
    private val roundabout = BooleanArray(CELLS)
    private val visits = IntArray(CELLS)
    /** How often each link was driven off-road, for drawing tracks: 4 directions for each square. */
    private val tracks = IntArray(CELLS * 4)
    private val at = arrayOfNulls<Building>(CELLS)

    /** Whether a day on which nobody gave up has just earned a heart back. */
    var healed = false; private set

    private var nextBuilding = 0f
    private var calmDay = true
    private var started = false
    private var clock = 0f
    private val nodeFree = FloatArray(CELLS)
    private val fields = Array(COLORS) { FloatArray(CELLS) { INF } }
    private val load = IntArray(CELLS * 8)
    private var fieldAge = 0f
    private var fieldsStale = true

    override val isGameOver get() = hearts <= 0
    override val hasProgress get() = started
    override var paused = false

    init { reset() }

    override fun reset() {
        score = 0; hearts = HEARTS; day = 1; dayTime = 0f
        asphalt = START_ASPHALT; kits = 1
        offers = emptyList(); perks.fill(0)
        buildings.clear(); cars.clear(); effects.clear(); at.fill(null)
        links.fill(0); paid.fill(0); roundabout.fill(false); visits.fill(0); tracks.fill(0); nodeFree.fill(0f)
        lastGiveUp = -1; calmDay = true; started = false; paused = false; clock = 0f
        do landscape() while (!connected())
        // One colour to begin with, and a second a little later.
        openColor(0)
        addBuilding(0, isPlace = false)
        nextBuilding = 16f
        fieldsStale = true
        refreshFields()
    }

    // ---- The map ----

    private fun landscape() {
        ground.fill(Ground.GRASS)
        repeat(2) { blob(Ground.WATER, 6 + random.nextInt(6)) }
        repeat(3) { blob(Ground.WOODS, 3 + random.nextInt(4)) }
    }

    private fun blob(kind: Ground, size: Int) {
        var cell = index(random.nextInt(COLS), random.nextInt(ROWS))
        // Leaves the middle open for the first homes.
        fun free(c: Int) = ground[c] == Ground.GRASS && !(col(c) in 3..6 && row(c) in 5..9)
        repeat(size * 4) {
            if (free(cell) && (0 until CELLS).count { ground[it] == kind } < size * 3) ground[cell] = kind
            val next = (0 until 8 step 2).mapNotNull { neighbour(cell, it).takeIf { n -> n >= 0 } }
            cell = next.random(random)
        }
    }

    /** Whether every open square can be reached from every other without a road. */
    private fun connected(): Boolean {
        val open = (0 until CELLS).filter { ground[it] == Ground.GRASS }
        if (open.size < CELLS * 0.72f) return false
        val seen = hashSetOf(open[0])
        val queue = ArrayDeque(listOf(open[0]))
        while (queue.isNotEmpty()) {
            val c = queue.removeFirst()
            for (d in 0 until 8) {
                val n = neighbour(c, d)
                if (n >= 0 && ground[n] == Ground.GRASS && !cornerBlocked(c, d) && seen.add(n)) queue.add(n)
            }
        }
        return seen.size == open.size
    }

    fun groundAt(cell: Int) = ground[cell]
    fun buildingAt(cell: Int): Building? = at[cell]
    fun hasRoad(cell: Int) = paid[cell] > 0
    fun hasRoundabout(cell: Int) = roundabout[cell]
    fun linked(cell: Int, dir: Int) = links[cell] shr dir and 1 == 1
    fun degree(cell: Int) = Integer.bitCount(links[cell])
    fun isJunction(cell: Int) = hasRoad(cell) && degree(cell) >= 3
    fun isWorn(cell: Int) = visits[cell] >= WORN
    /** How worn the grass is from [cell] towards [dir], 0 to 1. */
    fun track(cell: Int, dir: Int): Float {
        val n = neighbour(cell, dir)
        if (n < 0) return 0f
        return (tracks[trackIndex(cell, dir)] / WORN.toFloat()).coerceAtMost(1f)
    }

    /** What it costs to pave [cell]. Squares with a road or a building are free to join up. */
    fun price(cell: Int): Int = when {
        hasRoad(cell) || at[cell] != null -> 0
        ground[cell] == Ground.WATER -> max(1, WATER_PRICE - perks[Perk.GEAR.ordinal])
        ground[cell] == Ground.WOODS -> max(1, WOODS_PRICE - perks[Perk.GEAR.ordinal])
        isWorn(cell) -> WORN_PRICE
        else -> GRASS_PRICE
    }

    // ---- Building ----

    enum class Paved { DONE, ALREADY, TOO_DEAR, BLOCKED }

    /** Builds a road between the neighbouring squares [a] and [b]. */
    fun pave(a: Int, b: Int): Paved {
        val dir = direction(a, b)
        if (isGameOver || dir < 0) return Paved.BLOCKED
        if (linked(a, dir)) return Paved.ALREADY
        // Two diagonals can't cross without a square to cross on.
        if (dir % 2 == 1) {
            val side = neighbour(a, dir - 1)
            if (linked(side, direction(side, neighbour(a, (dir + 1) % 8)))) return Paved.BLOCKED
        }
        val cost = price(a) + price(b)
        if (cost > asphalt) return Paved.TOO_DEAR
        for (cell in intArrayOf(a, b)) if (at[cell] == null && paid[cell] == 0) paid[cell] = price(cell)
        asphalt -= cost
        links[a] = links[a] or (1 shl dir)
        links[b] = links[b] or (1 shl (dir + 4) % 8)
        started = true
        fieldsStale = true
        return Paved.DONE
    }

    /** Takes up the road on [cell] and gives back what it cost. At a building, just cuts it off. */
    fun erase(cell: Int): Boolean {
        if (isGameOver || (links[cell] == 0 && paid[cell] == 0)) return false
        for (d in 0 until 8) if (linked(cell, d)) {
            val n = neighbour(cell, d)
            links[n] = links[n] and (1 shl (d + 4) % 8).inv()
            // A lone square left behind is no use to anyone.
            if (links[n] == 0) takeUp(n)
        }
        links[cell] = 0
        takeUp(cell)
        fieldsStale = true
        return true
    }

    private fun takeUp(cell: Int) {
        asphalt += paid[cell]
        paid[cell] = 0
        if (roundabout[cell]) { roundabout[cell] = false; kits++ }
    }

    /** Puts a roundabout on a junction, or takes it off to use elsewhere. With none left it's made from asphalt. */
    fun toggleRoundabout(cell: Int): Boolean {
        if (isGameOver) return false
        if (roundabout[cell]) { roundabout[cell] = false; kits++; fieldsStale = true; return true }
        if (!isJunction(cell) || (kits <= 0 && asphalt < ROUNDABOUT_PRICE)) return false
        roundabout[cell] = true
        if (kits > 0) kits-- else asphalt -= ROUNDABOUT_PRICE
        fieldsStale = true
        return true
    }

    fun choose(perk: Perk) {
        if (perk !in offers) return
        offers = emptyList()
        perks[perk.ordinal]++
        when (perk) {
            Perk.ASPHALT -> asphalt += EXTRA_LOAD
            Perk.ROUNDABOUTS -> kits += KITS_PER_PERK
            Perk.HEART -> hearts = min(HEARTS, hearts + 1)
            else -> Unit
        }
        fieldsStale = true
    }

    // ---- The town ----

    /** How long a driver setting off today stays calm, in seconds. */
    val patience get() = max(MIN_PATIENCE, START_PATIENCE - PATIENCE_STEP * (day - 1)) * (1f + 0.12f * perks[Perk.CALM.ordinal])
    private val grassSpeed get() = GRASS_SPEED * (1f + 0.2f * perks[Perk.TYRES.ordinal])
    /** Seconds between cars from one home. In a town short of homes, each sends more. */
    private val carEvery get() = max(MIN_CAR_EVERY, CAR_EVERY * CAR_RAMP.pow(day - 1)) *
        (buildings.count { !it.isPlace } / min(18f, 3f * day)).coerceIn(0.4f, 1f)
    private val buildEvery get() = max(6.5f, 13f - 0.6f * day)

    val colorsInPlay get() = buildings.filter { it.isPlace }.map { it.color }.toSet().size

    private fun openColor(color: Int): Boolean {
        if (!addBuilding(color, isPlace = true)) return false
        if (addBuilding(color, isPlace = false)) return true
        // No room for anyone to come here.
        val place = buildings.removeAt(buildings.lastIndex)
        at[place.cell] = null
        return false
    }

    private fun grow() {
        val colors = colorsInPlay
        if (colors < min(COLORS, 1 + day) && openColor(colors)) return
        fun count(color: Int, places: Boolean) = buildings.count { it.color == color && it.isPlace == places }
        // A new home for a colour with few of them for its places, or a new place once they all have plenty.
        val crowd = (0 until colors).associateWith { count(it, false).toFloat() / count(it, true) }
        val byNeed = (0 until colors).shuffled(random).sortedBy { crowd.getValue(it).toInt() }
        val fullest = byNeed.last()
        if (crowd.getValue(fullest) >= HOMES_PER_PLACE && addBuilding(fullest, isPlace = true)) return
        byNeed.any { addBuilding(it, isPlace = false) }
    }

    /** Puts up a building on open grass, if there is a good spot left. Later ones are further out. */
    private fun addBuilding(color: Int, isPlace: Boolean): Boolean {
        val reach = 2.5f + day * 1.1f
        val spots = (0 until CELLS).filter { c ->
            ground[c] == Ground.GRASS && at[c] == null && !hasRoad(c) &&
                abs(col(c) - (COLS - 1) / 2f) <= reach && abs(row(c) - (ROWS - 1) / 2f) <= reach + 1.5f &&
                buildings.none { max(abs(col(it.cell) - col(c)), abs(row(it.cell) - row(c))) < 2 } &&
                buildings.none { it.color == color && it.isPlace != isPlace && distance(it.cell, c) < MIN_TRIP }
        }.shuffled(random)
        for (spot in spots) {
            val b = Building(spot, color, isPlace).apply { nextCar = 2.5f + random.nextFloat() * 2f }
            buildings += b
            at[spot] = b
            computeFields()
            // Everyone can still get through, and the first drivers from a new home have a chance over the grass.
            val fair = isPlace || tripTime(b) < patience * if (day <= 4) 0.8f else 1.25f
            if (fair && buildings.all { it.isPlace || tripTime(it) < INF }) {
                fieldsStale = true
                return true
            }
            buildings -= b
            at[spot] = null
        }
        fieldsStale = true
        return false
    }

    fun update(dt: Float) {
        for (e in effects) e.age += dt
        effects.removeAll { it.age > EFFECT_TIME }
        if (paused || isGameOver || offers.isNotEmpty()) return
        var rest = dt
        while (rest > 0f && !isGameOver && offers.isEmpty()) {
            step(min(rest, STEP))
            rest -= STEP
        }
    }

    private fun step(dt: Float) {
        clock += dt
        dayTime += dt
        if (dayTime >= DAY) { endDay(); return }
        nextBuilding -= dt
        if (nextBuilding <= 0f) { grow(); nextBuilding = buildEvery }
        for (b in buildings) {
            b.age += dt
            if (b.isPlace) continue
            b.nextCar -= dt
            if (b.nextCar <= 0f) {
                cars += Car(b.color, b.cell, patience)
                b.nextCar = carEvery * (0.75f + random.nextFloat() * 0.5f)
                started = true
            }
        }
        fieldAge += dt
        if (fieldsStale || fieldAge > 1f) refreshFields()
        moveCars(dt)
    }

    private fun endDay() {
        day++
        dayTime = 0f
        asphalt += DELIVERY
        healed = calmDay && hearts < HEARTS
        if (healed) hearts++
        calmDay = true
        offers = Perk.entries.filter { it != Perk.HEART || hearts < HEARTS }
            .filter { perks[it.ordinal] < it.most }.shuffled(random).take(2)
    }

    // ---- Traffic ----

    private fun refreshFields() {
        computeFields()
        fieldsStale = false
        fieldAge = 0f
    }

    /** For each colour, the seconds to its nearest place from every square, given today's queues. */
    private fun computeFields() {
        load.fill(0)
        for (c in cars) if (c.to >= 0) load[c.from * 8 + direction(c.from, c.to)]++
        for (color in 0 until COLORS) {
            val field = fields[color]
            field.fill(INF)
            val queue = PriorityQueue<Pair<Float, Int>>(compareBy { it.first })
            for (b in buildings) if (b.isPlace && b.color == color) { field[b.cell] = 0f; queue += 0f to b.cell }
            while (queue.isNotEmpty()) {
                val (d, b) = queue.poll()!!
                if (d > field[b]) continue
                for (k in 0 until 8) {
                    val a = neighbour(b, k)
                    if (a < 0) continue
                    val there = at[a]
                    if (there != null && there.isPlace && there.color == color) continue
                    val total = d + cost(a, (k + 4) % 8)
                    if (total < field[a]) {
                        field[a] = total
                        // Nobody drives through a building, they only start or end there.
                        if (there == null) queue += total to a
                    }
                }
            }
        }
    }

    /** Seconds to drive from [a] to its neighbour in direction [dir], or [INF] if there's no way. */
    private fun cost(a: Int, dir: Int): Float {
        val b = neighbour(a, dir)
        val length = length(dir)
        if (linked(a, dir)) {
            val wait = if (!isJunction(b)) 0f else if (roundabout[b]) ROUNDABOUT_TIME else JUNCTION_TIME
            return length / ROAD_SPEED + wait + load[a * 8 + dir] * 0.22f
        }
        if (ground[b] != Ground.GRASS) return INF
        // You can't drive off the side of a bridge, or out of the woods.
        if (ground[a] != Ground.GRASS && hasRoad(a)) return INF
        if (cornerBlocked(a, dir)) return INF
        return length / grassSpeed + load[a * 8 + dir] * 0.4f
    }

    /** Whether going diagonally would cut across water or woods. */
    private fun cornerBlocked(a: Int, dir: Int) = dir % 2 == 1 &&
        (ground[neighbour(a, dir - 1)] != Ground.GRASS || ground[neighbour(a, (dir + 1) % 8)] != Ground.GRASS)

    /** The best square to go to from [cell] for a car that came from [back], or -1. */
    private fun bestStep(color: Int, cell: Int, back: Int): Int {
        val field = fields[color]
        var best = -1
        var least = INF
        for (d in 0 until 8) {
            val n = neighbour(cell, d)
            if (n < 0 || field[n] >= INF || (at[n] != null && field[n] > 0f)) continue
            val total = cost(cell, d) + field[n] + if (n == back) 1.5f else 0f
            if (total < least) { least = total; best = n }
        }
        return best
    }

    /** Seconds a driver would need from [home] right now. */
    fun tripTime(home: Building): Float = fields[home.color][home.cell]

    private fun moveCars(dt: Float) {
        for (car in cars) {
            val before = car.left
            car.left -= dt
            if (before > HONK_AT && car.left <= HONK_AT) spot(car).let { effects += Effect(EffectKind.HONK, it.x, it.y, car.color) }
            if (car.to < 0) { setOff(car); continue }
            drive(car, dt)
        }
        cars.removeAll(arrived)
        arrived.clear()
        for (car in cars.toList()) {
            if (car.left > 0f) continue
            val p = spot(car)
            effects += Effect(EffectKind.GAVE_UP, p.x, p.y, car.color)
            lastGiveUp = if (car.to >= 0) car.to else car.from
            cars -= car
            calmDay = false
            hearts--
            if (hearts <= 0) { hearts = 0; return }
        }
    }

    private fun setOff(car: Car) {
        val n = bestStep(car.color, car.from, -1)
        if (n < 0 || !hasRoom(car.from, n, 0f, car)) return
        car.to = n
        wear(car.from, n)
    }

    /** Whether there's room for a car to start from [a] to [b] at [pos], on a road or on grass. */
    private fun hasRoom(a: Int, b: Int, pos: Float, me: Car) = cars.none { c ->
        c !== me && when {
            c.from == a && c.to == b -> c.pos < pos + GAP
            // One that's about to turn in counts as being just short of the start.
            c.to == a && c.next == b -> c.pos - length(direction(c.from, a)) < pos + GAP
            else -> false
        }
    }

    private fun drive(car: Car, dt: Float) {
        var dir = direction(car.from, car.to)
        var length = length(dir)
        val onRoad = linked(car.from, dir)
        val top = if (onRoad) ROAD_SPEED else grassSpeed
        car.speed = min(top, car.speed + ACCELERATION * dt)
        var target = car.pos + car.speed * dt
        for (c in cars) {
            if (c !== car && c.from == car.from && c.to == car.to && (c.pos > car.pos)) target = min(target, max(car.pos, c.pos - GAP))
        }
        val arriving = at[car.to]
        if (arriving != null && arriving.isPlace && arriving.color == car.color) {
            car.pos = target
            if (car.pos >= length - 0.2f) arrive(car)
            return
        }
        // Everyone stops short of a square until there's room beyond it.
        val stop = length - STOP
        if (car.next < 0 && target >= stop) {
            val n = bestStep(car.color, car.to, car.from)
            val busy = isJunction(car.to) && nodeFree[car.to] > clock
            if (n >= 0 && !busy && hasRoom(car.to, n, target - length, car)) {
                car.next = n
                if (isJunction(car.to)) nodeFree[car.to] = clock + if (roundabout[car.to]) ROUNDABOUT_TIME else JUNCTION_TIME
            } else target = min(target, max(car.pos, stop))
        }
        if (target <= car.pos) car.speed = 0f
        car.pos = target
        if (car.pos >= length && car.next >= 0) {
            car.pos -= length
            car.prev = car.from
            car.from = car.to
            car.to = car.next
            car.next = -1
            // The road it had picked may have gone, or a building come up, since it chose.
            dir = direction(car.from, car.to)
            val blocked = cost(car.from, dir) >= INF || (at[car.to] != null && fields[car.color][car.to] > 0f)
            if (blocked) bestStep(car.color, car.from, -1).let { if (it >= 0) car.to = it }
            length = length(direction(car.from, car.to))
            car.pos = min(car.pos, length)
            wear(car.from, car.to)
        }
    }

    /** Wears the grass between two squares. */
    private fun wear(a: Int, b: Int) {
        val dir = direction(a, b)
        if (linked(a, dir)) return
        tracks[trackIndex(a, dir)]++
        if (ground[b] == Ground.GRASS && at[b] == null && !hasRoad(b)) visits[b]++
    }

    private val arrived = mutableListOf<Car>()

    private fun arrive(car: Car) {
        arrived += car
        val points = if (car.happy) 2 else 1
        score += points
        effects += Effect(EffectKind.ARRIVED, col(car.to) + 0.5f, row(car.to) + 0.5f, car.color, points)
    }

    /** Where a car is, in squares, and which way it points (dx, dy). Cars keep right and round off their turns. */
    class Spot(val x: Float, val y: Float, val dx: Float, val dy: Float)

    fun spot(car: Car): Spot {
        if (car.to < 0) return Spot(col(car.from) + 0.5f, row(car.from) + 0.5f, 0f, -1f)
        val length = length(direction(car.from, car.to))
        val toEnd = length - car.pos
        return when {
            toEnd < TURN && car.next >= 0 -> turn(car.from, car.to, car.next, 0.5f - toEnd / TURN / 2f)
            car.pos < TURN && car.prev >= 0 -> turn(car.prev, car.from, car.to, 0.5f + car.pos / TURN / 2f)
            else -> lane(car.from, car.to, car.pos)
        }
    }

    private fun lane(a: Int, b: Int, pos: Float): Spot {
        val dir = direction(a, b)
        val dx = DX[dir] / length(dir)
        val dy = DY[dir] / length(dir)
        return Spot(col(a) + 0.5f + dx * pos - dy * LANE, row(a) + 0.5f + dy * pos + dx * LANE, dx, dy)
    }

    private fun turn(a: Int, b: Int, c: Int, k: Float): Spot {
        val start = lane(a, b, length(direction(a, b)) - TURN)
        val end = lane(b, c, TURN)
        // Each half heads for the middle of the lane at the corner.
        val s2 = lane(a, b, length(direction(a, b)))
        val e2 = lane(b, c, 0f)
        val mx = (s2.x + e2.x) / 2f
        val my = (s2.y + e2.y) / 2f
        val i = 1f - k
        val x = i * i * start.x + 2 * i * k * mx + k * k * end.x
        val y = i * i * start.y + 2 * i * k * my + k * k * end.y
        val dx = i * (mx - start.x) + k * (end.x - mx)
        val dy = i * (my - start.y) + k * (end.y - my)
        val d = hypot(dx, dy)
        return if (d < 0.001f) Spot(x, y, end.dx, end.dy) else Spot(x, y, dx / d, dy / d)
    }

    // ---- Saving ----

    override fun save(out: SaveWriter) {
        out.int(VERSION).int(score).int(hearts).int(day).float(dayTime).int(asphalt).int(kits)
        out.bool(calmDay).float(nextBuilding)
        perks.forEach { out.int(it) }
        out.int(offers.size); offers.forEach { out.int(it.ordinal) }
        for (c in 0 until CELLS) out.int(ground[c].ordinal).int(links[c]).int(paid[c]).bool(roundabout[c]).int(visits[c])
        tracks.forEach { out.int(it) }
        out.int(buildings.size)
        for (b in buildings) out.int(b.cell).int(b.color).bool(b.isPlace).float(b.age).float(b.nextCar)
        out.int(cars.size)
        for (c in cars) out.int(c.color).int(c.from).float(c.patience).int(c.prev).int(c.to).int(c.next).float(c.pos).float(c.speed).float(c.left)
    }

    override fun load(input: SaveReader) {
        check(input.int() == VERSION)
        score = input.int(); hearts = input.int(); day = input.int(); dayTime = input.float()
        asphalt = input.int(); kits = input.int()
        calmDay = input.bool(); nextBuilding = input.float()
        for (i in perks.indices) perks[i] = input.int()
        offers = List(input.int()) { Perk.entries[input.int()] }
        for (c in 0 until CELLS) {
            ground[c] = Ground.entries[input.int()]
            links[c] = input.int(); paid[c] = input.int(); roundabout[c] = input.bool(); visits[c] = input.int()
        }
        for (i in tracks.indices) tracks[i] = input.int()
        buildings.clear(); cars.clear(); effects.clear(); arrived.clear(); at.fill(null)
        repeat(input.int()) {
            val b = Building(input.int(), input.int(), input.bool()).apply { age = input.float(); nextCar = input.float() }
            buildings += b
            at[b.cell] = b
        }
        repeat(input.int()) {
            cars += Car(input.int(), input.int(), input.float()).apply {
                prev = input.int(); to = input.int(); next = input.int(); pos = input.float(); speed = input.float(); left = input.float()
            }
        }
        clock = 0f; nodeFree.fill(0f)
        started = true; lastGiveUp = -1
        refreshFields()
    }

    companion object {
        const val COLS = 10
        const val ROWS = 15
        const val CELLS = COLS * ROWS
        const val COLORS = 6
        const val HEARTS = 5
        /** Seconds in a day. */
        const val DAY = 45f
        const val START_ASPHALT = 24
        const val DELIVERY = 9
        const val EXTRA_LOAD = 12
        const val KITS_PER_PERK = 2
        const val ROUNDABOUT_PRICE = 10
        const val GRASS_PRICE = 2
        const val WORN_PRICE = 1
        const val WOODS_PRICE = 3
        const val WATER_PRICE = 4
        /** Cars it takes to wear a square into a track. */
        const val WORN = 4
        /** Drivers with at least this much temper left are happy, and worth double. */
        const val HAPPY = 0.5f
        const val EFFECT_TIME = 1.2f

        internal const val ROAD_SPEED = 3f
        internal const val GRASS_SPEED = 0.75f
        private const val START_PATIENCE = 17f
        private const val PATIENCE_STEP = 0.8f
        private const val MIN_PATIENCE = 5f
        private const val CAR_EVERY = 8f
        private const val CAR_RAMP = 0.9f
        private const val MIN_CAR_EVERY = 0.5f
        private const val HOMES_PER_PLACE = 4f
        private const val MIN_TRIP = 4f
        private const val JUNCTION_TIME = 0.5f
        private const val ROUNDABOUT_TIME = 0.14f
        private const val HONK_AT = 3f
        private const val ACCELERATION = 9f
        /** Least distance between two cars' middles on a road, and from a stopped car to the middle of the square ahead. */
        private const val GAP = 0.42f
        private const val STOP = 0.4f
        private const val TURN = 0.35f
        private const val LANE = 0.13f
        private const val STEP = 1f / 30f
        private const val INF = 1e9f
        private const val VERSION = 1

        /** Directions, clockwise from up. Odd ones are diagonal. */
        val DX = intArrayOf(0, 1, 1, 1, 0, -1, -1, -1)
        val DY = intArrayOf(-1, -1, 0, 1, 1, 1, 0, -1)
        private const val DIAGONAL = 1.4142135f

        fun index(col: Int, row: Int) = row * COLS + col
        fun col(cell: Int) = cell % COLS
        fun row(cell: Int) = cell / COLS
        fun length(dir: Int) = if (dir % 2 == 1) DIAGONAL else 1f
        fun distance(a: Int, b: Int) = hypot((col(a) - col(b)).toFloat(), (row(a) - row(b)).toFloat())

        /** The square next to [cell] in direction [dir], or -1 off the map. */
        fun neighbour(cell: Int, dir: Int): Int {
            val c = col(cell) + DX[dir]
            val r = row(cell) + DY[dir]
            return if (c in 0 until COLS && r in 0 until ROWS) index(c, r) else -1
        }

        /** The direction from [a] to its neighbour [b], or -1 if they aren't neighbours. */
        fun direction(a: Int, b: Int): Int {
            val dx = col(b) - col(a)
            val dy = row(b) - row(a)
            for (d in 0 until 8) if (DX[d] == dx && DY[d] == dy) return d
            return -1
        }

        private fun trackIndex(cell: Int, dir: Int) = if (dir < 4) cell * 4 + dir else neighbour(cell, dir) * 4 + dir - 4
    }
}
