package com.thomasgleiforst.androidgame.overflow

import com.thomasgleiforst.androidgame.common.SavableGame
import com.thomasgleiforst.androidgame.common.SaveReader
import com.thomasgleiforst.androidgame.common.SaveWriter
import kotlin.random.Random

/**
 * Overflow: colour sorting against the clock.
 *
 * Tubes hold up to [CAPACITY] blobs of colour, listed bottom to top. Tap a tube, then
 * another, to pour its top run of one colour onto any tube with room, whatever colour
 * is on top, in any row. A tube filled with one colour corks itself and empties for points.
 *
 * The twist: each row of tubes has a pipe above it that keeps dripping. It shows which
 * tube it's over and which colour comes next, then drops it in. A drip into a full tube
 * spills and costs a life. Drips get much faster each level, and new colours (each with
 * a new tube) join. Every 10th level the pace eases off but a new row arrives, with its own pipe,
 * up to MAX_ROWS rows.
 *
 * Pouring takes time, longer the more it pours, and both tubes are busy until it ends.
 * A pour moves one blob at a time and stops early if a drip lands on the source and
 * changes its top colour, or the target fills up.
 */
class OverflowState(private val random: Random = Random.Default) : SavableGame {

    companion object {
        const val CAPACITY = 4
        const val START_COLORS = 4
        const val MAX_COLORS = 7
        const val START_LIVES = 3
        const val FALL_TIME = 0.3f
        /** Seconds between drips when a Classic game starts. */
        const val START_INTERVAL = 2.2f
        /** The calmer pace of Zen mode, and of Classic whenever a new row has just arrived. */
        const val CALM_INTERVAL = 3.0f
        const val MIN_INTERVAL = 0.55f
        /** Each speed-up makes drips come this much faster. */
        const val SPEEDUP = 0.8f
        /** With one row it's gentler: the game starts brisk, but is no faster by the second row. */
        const val FIRST_ROW_SPEEDUP = 0.85f
        /** Time to tip a tube before liquid flows, then per blob poured. */
        const val POUR_START = 0.3f
        const val POUR_PER_BLOB = 0.35f
        /** Time for an emptied tube to tip back upright. */
        const val RETURN_TIME = 0.3f
        const val COMBO_TIME = 5f
        const val MAX_COMBO = 5
        /** Clears needed per level. */
        const val CLEARS_PER_LEVEL = 4
        /** Every this many levels, the pace eases off and a new row of tubes arrives. */
        const val LEVELS_PER_ROW = 10
        /** No new rows past this many; later levels grow the rows or speed up instead. */
        const val MAX_ROWS = 4
        /** Tubes in each row after the first. */
        const val NEW_ROW_TUBES = 5
        /** Rows stop growing at this many tubes: as many as the first row has once every colour is in. */
        const val MAX_ROW_TUBES = MAX_COLORS + 2
        /** Where Zen mode's best score is kept, apart from Classic's. */
        const val ZEN_BEST_KEY = "OVERFLOW_ZEN"
        /** Blobs a new tube arrives with. */
        const val SPAWN_BLOBS = 2
        /** How long the screen shows an effect, in seconds. */
        const val EFFECT_TIME = 0.6f
    }

    /** Something the screen can animate; [age] counts up in seconds. */
    data class Effect(val kind: Kind, val tube: Int, val color: Int, val from: Int = -1, val points: Int = 0, var age: Float = 0f) {
        enum class Kind { CLEAR, SPILL }
    }

    /**
     * A pour in progress: [left] blobs still to move, the next one after [timer] seconds.
     * Once done, [back] counts up while the tube tips back upright (-1 until then).
     */
    data class Pour(val from: Int, val to: Int, val color: Int, var left: Int, var timer: Float, var age: Float = 0f, var back: Float = -1f)

    val pours = mutableListOf<Pour>()

    /** True while a pour is using [tube]: as its source until it's back upright, or as its target. */
    fun isBusy(tube: Int) = pours.any { it.from == tube || (it.to == tube && it.back < 0f) }

    /**
     * A pipe over one row: it drips [color] into [tube] once [timer] runs out.
     * [fall] is how far the falling drip has got, 0 to 1, or -1 when nothing is falling.
     */
    data class Nozzle(val row: Int, var tube: Int, var color: Int, var timer: Float, var fall: Float = -1f)

    val tubes = mutableListOf<MutableList<Int>>()
    /** Which row each tube is in. Tubes of a row aren't necessarily next to each other in [tubes]. */
    val rowOf = mutableListOf<Int>()
    val nozzles = mutableListOf<Nozzle>()
    val rows get() = nozzles.size
    fun tubesInRow(row: Int) = tubes.indices.filter { rowOf[it] == row }
    /** True on a level that just brought a new row. */
    val newRowThisLevel get() = addedRowAt == level
    private var addedRowAt = -1
    var colors = START_COLORS
        private set
    var score = 0
        private set
    var lives = START_LIVES
        private set
    var clears = 0
        private set
    val level get() = 1 + clears / CLEARS_PER_LEVEL
    var combo = 0
        private set
    var comboTimer = 0f
        private set

    /** The tube picked up by the first tap, or -1. */
    var selected = -1
        private set

    var interval = START_INTERVAL
        private set

    /**
     * Zen mode: no lives and no speed-up. Spills just splash, and the game only ends
     * when a drip finds every tube full.
     * It can only be switched before the game has started.
     */
    var zen: Boolean
        get() = zenMode
        set(value) {
            if (started || value == zenMode) return
            zenMode = value
            interval = startInterval
            nozzles.forEach { it.timer = interval }
        }
    private var zenMode = false
    private val startInterval get() = if (zenMode) CALM_INTERVAL else START_INTERVAL

    /** Nothing drips until the first tap. */
    var started = false
        private set

    val effects = mutableListOf<Effect>()

    override var isGameOver = false
        private set
    override var paused = false
    override val hasProgress get() = started

    init { reset() }

    override fun reset() {
        tubes.clear()
        rowOf.clear()
        nozzles.clear()
        colors = START_COLORS
        repeat(colors + 2) { tubes.add(mutableListOf()); rowOf.add(0) }
        // A few blobs to sort from the start, never enough to clear a tube by themselves.
        repeat(colors * 2) {
            val open = tubes.indices.filter { tubes[it].size < 2 }
            tubes[open.random(random)].add(random.nextInt(colors))
        }
        score = 0
        lives = START_LIVES
        clears = 0
        combo = 0
        comboTimer = 0f
        selected = -1
        interval = startInterval
        started = false
        isGameOver = false
        paused = false
        effects.clear()
        pours.clear()
        nozzles.add(Nozzle(0, -1, 0, interval).also { aim(it) })
    }

    fun isFull(tube: Int) = tubes[tube].size >= CAPACITY

    /** How many blobs would move from [from] to [to], or 0 if the pour isn't allowed. */
    fun pourAmount(from: Int, to: Int): Int {
        if (from == to || from !in tubes.indices || to !in tubes.indices) return 0
        if (isBusy(from) || isBusy(to)) return 0
        val src = tubes[from]
        val dst = tubes[to]
        if (src.isEmpty() || dst.size >= CAPACITY) return 0
        val color = src.last()
        val run = src.takeLastWhile { it == color }.size
        return minOf(run, CAPACITY - dst.size)
    }

    /** Handles a tap on [tube]: picks it up, pours into it, or changes the pick. */
    fun tap(tube: Int) {
        if (isGameOver || paused || tube !in tubes.indices) return
        started = true
        if (isBusy(tube)) return
        when {
            selected == -1 -> if (tubes[tube].isNotEmpty()) selected = tube
            selected == tube -> selected = -1
            pour(selected, tube) -> selected = -1
            else -> selected = if (tubes[tube].isNotEmpty()) tube else -1
        }
    }

    /** Starts pouring [from]'s top run into [to]. Returns false if it isn't allowed. */
    fun pour(from: Int, to: Int): Boolean {
        val n = pourAmount(from, to)
        if (n == 0) return false
        pours.add(Pour(from, to, tubes[from].last(), n, POUR_START + POUR_PER_BLOB))
        return true
    }

    /** How long pouring [blobs] takes, in seconds. */
    fun pourTime(blobs: Int) = POUR_START + POUR_PER_BLOB * blobs

    private fun updatePours(dt: Float) {
        val it = pours.iterator()
        while (it.hasNext()) {
            val p = it.next()
            p.age += dt
            if (p.back >= 0f) {
                p.back += dt
                if (p.back >= RETURN_TIME) it.remove()
                continue
            }
            p.timer -= dt
            while (p.left > 0 && p.timer <= 0f) {
                val src = tubes[p.from]
                val dst = tubes[p.to]
                // A drip may have landed on the source or filled the target: then the flow stops.
                if (src.lastOrNull() != p.color || dst.size >= CAPACITY) {
                    p.left = 0
                    break
                }
                dst.add(src.removeAt(src.lastIndex))
                p.left--
                p.timer += POUR_PER_BLOB
                if (checkClear(p.to)) p.left = 0
            }
            if (p.left <= 0) p.back = 0f
        }
    }

    /** Advances the drip and effects by [dt] seconds. */
    fun update(dt: Float) {
        effects.forEach { it.age += dt }
        effects.removeAll { it.age > EFFECT_TIME }
        if (isGameOver || paused || !started) return
        updatePours(dt)
        if (comboTimer > 0f) {
            comboTimer -= dt
            if (comboTimer <= 0f) { comboTimer = 0f; combo = 0 }
        }
        for (n in nozzles.toList()) {
            if (isGameOver) break
            if (n.fall >= 0f) {
                n.fall += dt / FALL_TIME
                if (n.fall >= 1f) land(n)
            } else {
                n.timer -= dt
                if (n.timer <= 0f) n.fall = 0f
            }
        }
    }

    /** Drops [row]'s next blob now, skipping the wait (for impatient players: a small bonus). */
    fun dripNow(row: Int = 0) {
        val n = nozzles.getOrNull(row) ?: return
        if (isGameOver || paused || n.fall >= 0f) return
        started = true
        score += level
        n.fall = 0f
    }

    private fun land(n: Nozzle) {
        n.fall = -1f
        val tube = tubes[n.tube]
        if (tube.size >= CAPACITY) {
            if (!zen) lives--
            effects.add(Effect(Effect.Kind.SPILL, n.tube, n.color))
            if (lives <= 0 || (zen && tubes.all { it.size >= CAPACITY })) {
                isGameOver = true
                selected = -1
                return
            }
        } else {
            tube.add(n.color)
            checkClear(n.tube)
        }
        aim(n)
        n.timer = interval
    }

    private fun aim(n: Nozzle) {
        // Never the same tube twice in a row, so a spill can't repeat straight away.
        val choices = tubesInRow(n.row).filter { it != n.tube }
        n.tube = choices.random(random)
        n.color = random.nextInt(colors)
    }

    /** Clears tube [index] if it's full of one colour. Returns whether it did. */
    private fun checkClear(index: Int): Boolean {
        val tube = tubes[index]
        if (tube.size < CAPACITY || tube.any { it != tube[0] }) return false
        val color = tube[0]
        tube.clear()
        if (selected == index) selected = -1
        combo = if (comboTimer > 0f) minOf(combo + 1, MAX_COMBO) else 1
        comboTimer = COMBO_TIME
        val points = 10 * combo * level
        score += points
        val levelBefore = level
        clears++
        effects.add(Effect(Effect.Kind.CLEAR, index, color, points = points))
        if (level > levelBefore) levelUp()
        return true
    }

    private fun levelUp() {
        val row = (0 until rows).minBy { r -> rowOf.count { it == r } * 100 - r }
        val rowFull = rowOf.count { it == row } >= MAX_ROW_TUBES
        val rowLevel = level % LEVELS_PER_ROW == 0
        // A new row only comes once every row already has its full set of tubes.
        if (rowLevel && rows < MAX_ROWS && rowFull) {
            // Back to a calm pace, but with a whole new row and pipe to look after.
            addedRowAt = level
            interval = CALM_INTERVAL
            val row = rows
            repeat(NEW_ROW_TUBES) { spawnTube(row) }
            // Its first drip comes half a beat after the others, so they don't land together.
            nozzles.add(Nozzle(row, -1, 0, interval * 1.5f).also { aim(it) })
            return
        }
        // Every other level brings a tube in the smallest row (plus a new colour, until all are
        // in play), so later rows grow just like the first one did. A row level whose new row
        // has to wait for the others to fill up brings a tube too. That's enough to get used
        // to, so those levels keep the drip speed as it was.
        if ((level % 2 == 0 && !rowLevel) || rowFull) {
            if (!zen) interval = maxOf(MIN_INTERVAL, interval * if (rows == 1) FIRST_ROW_SPEEDUP else SPEEDUP)
        } else {
            if (colors < MAX_COLORS) colors++
            spawnTube(row)
        }
    }

    /** Adds a tube to [row] that arrives with a couple of random blobs already in it. */
    private fun spawnTube(row: Int) {
        tubes.add(MutableList(SPAWN_BLOBS) { random.nextInt(colors) })
        rowOf.add(row)
    }

    override fun save(out: SaveWriter) {
        out.int(5) // save version
        out.int(tubes.size)
        tubes.forEachIndexed { i, t -> out.int(rowOf[i]); out.int(t.size); t.forEach { out.int(it) } }
        out.int(nozzles.size)
        nozzles.forEach { out.int(it.tube); out.int(it.color); out.float(it.timer); out.float(it.fall) }
        out.int(colors); out.int(score); out.int(lives); out.int(clears)
        out.int(combo); out.float(comboTimer)
        out.float(interval); out.bool(started); out.bool(isGameOver)
        out.int(pours.size)
        pours.forEach { out.int(it.from); out.int(it.to); out.int(it.color); out.int(it.left); out.float(it.timer); out.float(it.age); out.float(it.back) }
        out.bool(zen)
    }

    override fun load(input: SaveReader) {
        val version = input.int()
        check(version in 4..5) { "Unknown save version" }
        val n = input.int()
        require(n in 2..200)
        val rowList = mutableListOf<Int>()
        val loaded = List(n) { rowList.add(input.int()); MutableList(input.int()) { input.int() } }
        val nozzleList = List(input.int()) { r -> Nozzle(r, input.int(), input.int(), input.float(), input.float()) }
        tubes.clear(); tubes.addAll(loaded)
        rowOf.clear(); rowOf.addAll(rowList)
        nozzles.clear(); nozzles.addAll(nozzleList)
        colors = input.int(); score = input.int(); lives = input.int(); clears = input.int()
        combo = input.int(); comboTimer = input.float()
        interval = input.float(); started = input.bool(); isGameOver = input.bool()
        require(colors in 1..MAX_COLORS && nozzles.isNotEmpty())
        require(rowOf.all { it in nozzles.indices } && nozzles.all { it.tube in tubes.indices && rowOf[it.tube] == it.row })
        require(tubes.all { t -> t.size <= CAPACITY && t.all { it in 0 until colors } })
        pours.clear()
        repeat(input.int()) {
            pours.add(Pour(input.int(), input.int(), input.int(), input.int(), input.float(), input.float(), input.float()))
        }
        require(pours.all { it.from in tubes.indices && it.to in tubes.indices })
        zenMode = version >= 5 && input.bool()
        selected = -1
        effects.clear()
    }

    /** For tests: completes every pour in progress without moving time on for anything else. */
    internal fun finishPours() {
        while (pours.isNotEmpty()) updatePours(POUR_PER_BLOB)
    }

    /** For tests: puts the next drip of [tube]'s row over [tube] with [color]. */
    internal fun aimDrip(tube: Int, color: Int) {
        val n = nozzles[rowOf[tube]]
        n.tube = tube
        n.color = color
    }
}
