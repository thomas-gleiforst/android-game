package com.thomasgleiforst.androidgame.tollbridge

import com.thomasgleiforst.androidgame.common.SavableGame
import com.thomasgleiforst.androidgame.common.SaveReader
import com.thomasgleiforst.androidgame.common.SaveWriter
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * A gap to bridge, [gap] cells wide, with road level at 0. The rock offers fixed joints: [cliff] cells
 * down each side, on [posts] two cells above each bank, and on top of an [island]. Nothing may be
 * built below the road between [laneFrom] and [laneTo], where ships pass.
 */
data class Gorge(
    val gap: Int,
    val cliff: Int = 0,
    val posts: Boolean = false,
    val island: Spot? = null,
    val laneFrom: Int = 0,
    val laneTo: Int = 0,
) {
    val hasLane get() = laneTo > laneFrom

    val anchors: Set<Spot> = buildSet {
        add(Spot(0, 0)); add(Spot(gap, 0))
        for (d in 1..cliff) { add(Spot(0, -d)); add(Spot(gap, -d)) }
        if (posts) { add(Spot(0, 2)); add(Spot(gap, 2)) }
        island?.let { add(it) }
    }

    /** Whether a straight piece from [a] to [b] gets in the ships' way. */
    fun inLane(a: Spot, b: Spot): Boolean = hasLane && (1 until 40).any {
        val t = it / 40f
        val x = a.x + (b.x - a.x) * t
        val y = a.y + (b.y - a.y) * t
        x > laneFrom + 0.01f && x < laneTo - 0.01f && y < -LANE_TOP
    }

    companion object {
        const val LANE_TOP = 0.3f
    }
}

/**
 * Toll Bridge: build a bridge over each gorge, then send vehicles over it, every one heavier than the
 * last. Tolls are both the score and the money for building. Once enough have crossed you may move
 * on, or risk one of three lives on a heavier one for a bigger toll.
 */
class TollBridgeState(private val random: Random = Random.Default) : SavableGame {
    enum class Phase { BUILD, CROSSING, OVER }

    /** Why a piece can't go somewhere. */
    enum class Problem { TOO_LONG, LANE, LOOSE, MONEY, NOTHING }

    /** What a drag would build: the [pieces] to add, what they cost after refunds, and a [problem] if they can't be. */
    class Plan(val pieces: List<Piece>, val cost: Int, val problem: Problem?)

    /** What the last crossing did, for a message. */
    sealed interface News {
        data class Crossed(val toll: Int, val snapped: Int) : News
        data class Failed(val stuck: Boolean) : News
        data class Arrived(val grant: Int, val life: Boolean) : News
    }

    var phase = Phase.BUILD
        private set
    var level = 1
        private set
    var gorge = gorgeFor(1)
        private set
    var score = 0
        private set
    var cash = 0
        private set
    var lives = LIVES
        private set
    /** Vehicles that have made it over this bridge. */
    var crossed = 0
        private set
    var news: News? = null
        private set
    var crossing: Crossing? = null
        private set
    private val built = mutableListOf<Piece>()
    val pieces: List<Piece> get() = built
    /** Pieces are also laid on the other side, as in a mirror. */
    var mirror = true
    /** How fast crossings play. */
    var speed = 1

    private val history = mutableListOf<Pair<List<Piece>, Int>>()
    val canUndo get() = history.isNotEmpty() && phase == Phase.BUILD
    private var endFor = 0f

    override var paused = false
    override val isGameOver get() = phase == Phase.OVER
    override val hasProgress get() = score > 0 || built.isNotEmpty() || lives < LIVES || level > 1

    /** How many vehicles have to cross before you may move on. */
    val need get() = NEED
    val canMoveOn get() = phase == Phase.BUILD && crossed >= need
    val nextWeight get() = weightFor(level, crossed)
    val nextToll get() = tollFor(level, crossed)
    /** The highest strain in the last crossing as a share of the limit, or 0 if there hasn't been one. */
    val lastPeak get() = built.maxOfOrNull { it.peak } ?: 0f

    init { reset() }

    override fun reset() {
        phase = Phase.BUILD
        level = 1
        score = 0
        lives = LIVES
        cash = grantFor(1)
        news = null
        paused = false
        open(gorgeFor(1))
    }

    private fun open(next: Gorge) {
        gorge = next
        crossed = 0
        crossing = null
        built.clear()
        history.clear()
    }

    private fun gorgeFor(level: Int): Gorge {
        if (level == 1) return Gorge(4, cliff = 1)
        val gap = min(4 + (level * 2) / 3 + random.nextInt(2), MAX_GAP)
        val cliff = random.nextInt(3)
        val kinds = buildList {
            add("plain")
            if (level >= 3) add("posts")
            if (level >= 4) add("island")
            if (level >= 5) { add("lane"); add("lane posts") }
        }
        val kind = kinds.random(random)
        // Ships need a clear middle, with at least a cell to build in on both sides.
        val lane = if ("lane" in kind) 1 + random.nextInt(2) else 0
        return Gorge(
            gap = gap,
            // A plain gorge always has some rock to build up from.
            cliff = if (kind == "plain") maxOf(1, cliff) else cliff,
            posts = "posts" in kind,
            island = if (kind == "island") Spot(gap / 2 + if (gap % 2 == 1) random.nextInt(2) else 0, -2 - random.nextInt(2)) else null,
            laneFrom = lane,
            laneTo = if (lane > 0) gap - lane else 0,
        )
    }

    private fun min(a: Int, b: Int) = if (a < b) a else b

    /** Whether [spot] can hold a joint. */
    fun inBounds(spot: Spot) = spot.x in 0..gorge.gap && spot.y in LOW..HIGH

    /** Whether a piece can start at [spot]: on the rock or at a joint. */
    fun isJoint(spot: Spot) = spot in gorge.anchors || built.any { it.a == spot || it.b == spot }

    /**
     * Works out a line of [material] from [from] to [to]. It gets a joint at each grid point it
     * passes, and replaces other materials in its way.
     */
    fun plan(from: Spot, to: Spot, material: Material): Plan {
        if (from == to || !inBounds(from) || !inBounds(to)) return Plan(emptyList(), 0, Problem.NOTHING)
        val main = line(from, to, material)
        var line = main
        if (mirror) {
            fun flip(s: Spot) = Spot(gorge.gap - s.x, s.y)
            val other = line(flip(from), flip(to), material)
                .filter { o -> main.none { it.joins(o.a, o.b) } }
            // The other side only follows along when it would be connected and legal there too.
            val open = other.none { gorge.inLane(it.a, it.b) }
            val held = isJoint(flip(from)) || isJoint(flip(to)) || main.any { m -> other.any { o -> m.a == o.a || m.a == o.b || m.b == o.a || m.b == o.b } }
            if (open && held) line = main + other
        }
        val new = line.filter { p -> built.none { it.joins(p.a, p.b) && it.material == material } }
        val cost = new.sumOf { it.cost } - replaced(new).sumOf { it.cost }
        val problem = when {
            main.first().length > material.reach -> Problem.TOO_LONG
            main.any { gorge.inLane(it.a, it.b) } -> Problem.LANE
            !isJoint(from) && !isJoint(to) -> Problem.LOOSE
            new.isEmpty() -> Problem.NOTHING
            cost > cash -> Problem.MONEY
            else -> null
        }
        return Plan(new, cost, problem)
    }

    private fun replaced(new: List<Piece>) = built.filter { old -> new.any { it.joins(old.a, old.b) } }

    private fun line(from: Spot, to: Spot, material: Material): List<Piece> {
        val dx = to.x - from.x
        val dy = to.y - from.y
        val n = gcd(abs(dx), abs(dy))
        return (0 until n).map {
            Piece(Spot(from.x + dx / n * it, from.y + dy / n * it), Spot(from.x + dx / n * (it + 1), from.y + dy / n * (it + 1)), material)
        }
    }

    private fun gcd(a: Int, b: Int): Int = if (b == 0) a else gcd(b, a % b)

    /** Builds a line, or returns what's wrong with it. */
    fun lay(from: Spot, to: Spot, material: Material): Problem? {
        if (phase != Phase.BUILD) return Problem.NOTHING
        val plan = plan(from, to, material)
        plan.problem?.let { return it }
        remember()
        built.removeAll(replaced(plan.pieces))
        built += plan.pieces
        cash -= plan.cost
        return null
    }

    /** Takes [piece] away for its full price, with its mirror image if that's on. */
    fun remove(piece: Piece) {
        if (phase != Phase.BUILD || piece !in built) return
        remember()
        val gone = built.filter { it === piece || (mirror && it.joins(Spot(gorge.gap - piece.a.x, piece.a.y), Spot(gorge.gap - piece.b.x, piece.b.y))) }
        built.removeAll(gone)
        cash += gone.sumOf { it.cost }
    }

    fun clear() {
        if (phase != Phase.BUILD || built.isEmpty()) return
        remember()
        cash += built.sumOf { it.cost }
        built.clear()
    }

    private fun remember() {
        news = null
        history += built.toList() to cash
        if (history.size > 60) history.removeAt(0)
    }

    fun undo() {
        if (!canUndo) return
        val (old, money) = history.removeAt(history.size - 1)
        built.clear()
        built += old
        cash = money
    }

    /** The piece whose line passes closest to [x], [y], within [reach] cells. */
    fun pieceNear(x: Float, y: Float, reach: Float = 0.35f): Piece? = built
        .map { it to distance(x, y, it) }.filter { it.second <= reach }.minByOrNull { it.second }?.first

    private fun distance(px: Float, py: Float, p: Piece): Float {
        val dx = (p.b.x - p.a.x).toFloat()
        val dy = (p.b.y - p.a.y).toFloat()
        val t = (((px - p.a.x) * dx + (py - p.a.y) * dy) / (dx * dx + dy * dy)).coerceIn(0f, 1f)
        return kotlin.math.hypot(px - p.a.x - t * dx, py - p.a.y - t * dy)
    }

    /** Whether the road runs all the way from bank to bank. */
    val roadDone: Boolean
        get() {
            val reached = mutableSetOf(Spot(0, 0))
            val roads = built.filter { it.material.isRoad }
            while (true) {
                val more = roads.flatMap { r -> if (r.a in reached) listOf(r.b) else if (r.b in reached) listOf(r.a) else emptyList() }
                if (!reached.addAll(more)) return Spot(gorge.gap, 0) in reached
            }
        }

    /** Sends the next vehicle. */
    fun send(): Boolean {
        if (phase != Phase.BUILD || !roadDone) return false
        history.clear()
        news = null
        crossing = Crossing(gorge, built, nextWeight)
        phase = Phase.CROSSING
        endFor = 0f
        return true
    }

    /** Leaves this bridge for the next gorge, keeping the money that's left. */
    fun moveOn() {
        if (!canMoveOn) return
        level++
        val grant = grantFor(level)
        cash += grant
        val life = level % LIFE_EVERY == 1 && lives < LIVES
        if (life) lives++
        open(gorgeFor(level))
        news = News.Arrived(grant, life)
    }

    fun update(dt: Float) {
        if (paused || phase != Phase.CROSSING) return
        val run = crossing ?: return
        run.advance(dt * speed)
        if (run.result == Crossing.Result.DRIVING) return
        // Time to watch the vehicle drive off, or the bridge come down.
        endFor += dt
        if (endFor >= if (run.result == Crossing.Result.CROSSED) 0.5f else 1.4f) settle(run)
    }

    private fun settle(run: Crossing) {
        crossing = null
        // Snapped pieces are gone, but their price comes back so you can always rebuild.
        val kept = run.struts.filter { !it.broken }.map { it.piece.copy(peak = it.peak) }
        cash += run.struts.filter { it.broken }.sumOf { it.piece.cost }
        built.clear()
        built += kept
        if (run.result == Crossing.Result.CROSSED) {
            val toll = nextToll
            score += toll
            cash += toll
            crossed++
            news = News.Crossed(toll, run.breaks)
            phase = Phase.BUILD
        } else {
            lives--
            news = News.Failed(run.result == Crossing.Result.STUCK)
            phase = if (lives <= 0) Phase.OVER else Phase.BUILD
        }
    }

    override fun save(out: SaveWriter) {
        out.int(1).int(level).int(score).int(cash).int(lives).int(crossed).bool(mirror).int(speed)
        // Leaving mid-crossing doesn't undo it: the same vehicle sets off again.
        out.bool(phase == Phase.CROSSING)
        with(gorge) {
            out.int(gap).int(cliff).bool(posts).int(laneFrom).int(laneTo).bool(island != null)
            island?.let { out.int(it.x).int(it.y) }
        }
        out.int(built.size)
        for (p in built) out.int(p.a.x).int(p.a.y).int(p.b.x).int(p.b.y).int(p.material.ordinal).float(p.peak)
    }

    override fun load(input: SaveReader) {
        check(input.int() == 1)
        level = input.int(); score = input.int(); cash = input.int(); lives = input.int()
        crossedFrom(input)
    }

    private fun crossedFrom(input: SaveReader) {
        val done = input.int()
        mirror = input.bool()
        speed = input.int().coerceIn(1, 3)
        val driving = input.bool()
        val gap = input.int()
        val cliff = input.int()
        val posts = input.bool()
        val from = input.int()
        val to = input.int()
        check(level > 0 && lives in 1..LIVES && gap in 2..MAX_GAP && done >= 0)
        open(Gorge(gap, cliff, posts, if (input.bool()) Spot(input.int(), input.int()) else null, from, to))
        crossed = done
        repeat(input.int()) {
            val a = Spot(input.int(), input.int())
            val b = Spot(input.int(), input.int())
            check(a != b && inBounds(a) && inBounds(b))
            built += Piece(a, b, Material.entries[input.int()], input.float())
        }
        phase = Phase.BUILD
        news = null
        if (driving) send()
    }

    companion object {
        const val LIVES = 3
        const val NEED = 3
        /** A lost life comes back after this many gorges. */
        const val LIFE_EVERY = 4
        const val MAX_GAP = 10
        /** The lowest and highest joints, in cells from the road. */
        const val LOW = -3
        const val HIGH = 3

        private fun tidy(tonnes: Float) = if (tonnes < 10f) (tonnes * 10).roundToInt() / 10f else tonnes.roundToInt().toFloat()

        /** What vehicle number [index] (from 0) weighs in tonnes. */
        fun weightFor(level: Int, index: Int) = tidy(1.5f * 1.25f.pow(level - 1) * 1.5f.pow(index))

        /** Its toll. Each vehicle pays more than the last, and later gorges pay more than early ones. */
        fun tollFor(level: Int, index: Int) = ((60 + 40 * level) * (1f + 0.5f * index) / 5f).roundToInt() * 5

        /** The building money that comes with a gorge. */
        fun grantFor(level: Int) = 1400 + 500 * (level - 1)
    }
}
