package com.thomasgleiforst.androidgame.overflow

import com.thomasgleiforst.androidgame.common.SavableGame
import com.thomasgleiforst.androidgame.common.SaveReader
import com.thomasgleiforst.androidgame.common.SaveWriter
import kotlin.random.Random

/**
 * Overflow: colour sorting against the clock.
 *
 * Tubes hold up to [CAPACITY] blobs of colour, listed bottom to top. Tap a tube, then
 * another, to pour its top run of one colour onto an empty tube or the same colour.
 * A tube filled with one colour corks itself and empties for points.
 *
 * The twist: a pipe above the tubes keeps dripping. It shows which tube it's over and
 * which colour comes next, then drops it in. A drip into a full tube spills and costs a
 * life. Drips speed up, and new colours (each with a new tube) join as you clear.
 */
class OverflowState(private val random: Random = Random.Default) : SavableGame {

    companion object {
        const val CAPACITY = 4
        const val START_COLORS = 4
        const val MAX_COLORS = 7
        const val START_LIVES = 3
        const val FALL_TIME = 0.3f
        const val START_INTERVAL = 3.2f
        const val MIN_INTERVAL = 1.0f
        const val COMBO_TIME = 5f
        const val MAX_COMBO = 5
        /** Clears needed per level. */
        const val CLEARS_PER_LEVEL = 4
        /** How long the screen shows an effect, in seconds. */
        const val EFFECT_TIME = 0.6f
    }

    /** Something the screen can animate; [age] counts up in seconds. */
    data class Effect(val kind: Kind, val tube: Int, val color: Int, val from: Int = -1, val points: Int = 0, var age: Float = 0f) {
        enum class Kind { POUR, CLEAR, SPILL }
    }

    val tubes = mutableListOf<MutableList<Int>>()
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

    /** Which tube the pipe is over, and the colour it will drop next. */
    var dripTube = 0
        private set
    var dripColor = 0
        private set
    /** Seconds until the next drip starts to fall. */
    var dripTimer = 0f
        private set
    /** How far the falling drip has got, 0 to 1, or -1 when nothing is falling. */
    var dripFall = -1f
        private set
    var interval = START_INTERVAL
        private set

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
        colors = START_COLORS
        repeat(colors + 2) { tubes.add(mutableListOf()) }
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
        interval = START_INTERVAL
        dripTimer = interval
        dripFall = -1f
        started = false
        isGameOver = false
        paused = false
        effects.clear()
        aimNextDrip()
    }

    fun isFull(tube: Int) = tubes[tube].size >= CAPACITY

    /** How many blobs would move from [from] to [to], or 0 if the pour isn't allowed. */
    fun pourAmount(from: Int, to: Int): Int {
        if (from == to || from !in tubes.indices || to !in tubes.indices) return 0
        val src = tubes[from]
        val dst = tubes[to]
        if (src.isEmpty() || dst.size >= CAPACITY) return 0
        val color = src.last()
        if (dst.isNotEmpty() && dst.last() != color) return 0
        val run = src.takeLastWhile { it == color }.size
        return minOf(run, CAPACITY - dst.size)
    }

    /** Handles a tap on [tube]: picks it up, pours into it, or changes the pick. */
    fun tap(tube: Int) {
        if (isGameOver || paused || tube !in tubes.indices) return
        started = true
        when {
            selected == -1 -> if (tubes[tube].isNotEmpty()) selected = tube
            selected == tube -> selected = -1
            pour(selected, tube) -> selected = -1
            else -> selected = if (tubes[tube].isNotEmpty()) tube else -1
        }
    }

    /** Pours [from]'s top run into [to]. Returns false if it isn't allowed. */
    fun pour(from: Int, to: Int): Boolean {
        val n = pourAmount(from, to)
        if (n == 0) return false
        val color = tubes[from].last()
        repeat(n) { tubes[to].add(tubes[from].removeAt(tubes[from].lastIndex)) }
        effects.add(Effect(Effect.Kind.POUR, to, color, from = from))
        checkClear(to)
        return true
    }

    /** Advances the drip and effects by [dt] seconds. */
    fun update(dt: Float) {
        effects.forEach { it.age += dt }
        effects.removeAll { it.age > EFFECT_TIME }
        if (isGameOver || paused || !started) return
        if (comboTimer > 0f) {
            comboTimer -= dt
            if (comboTimer <= 0f) { comboTimer = 0f; combo = 0 }
        }
        if (dripFall >= 0f) {
            dripFall += dt / FALL_TIME
            if (dripFall >= 1f) land()
        } else {
            dripTimer -= dt
            if (dripTimer <= 0f) dripFall = 0f
        }
    }

    /** Drops the next blob now, skipping the wait (for impatient players: a small bonus). */
    fun dripNow() {
        if (isGameOver || paused || dripFall >= 0f) return
        started = true
        score += level
        dripFall = 0f
    }

    private fun land() {
        dripFall = -1f
        val tube = tubes[dripTube]
        if (tube.size >= CAPACITY) {
            lives--
            effects.add(Effect(Effect.Kind.SPILL, dripTube, dripColor))
            if (lives <= 0) {
                isGameOver = true
                selected = -1
                return
            }
        } else {
            tube.add(dripColor)
            checkClear(dripTube)
        }
        aimNextDrip()
        dripTimer = interval
    }

    private fun aimNextDrip() {
        // Never the same tube twice in a row, so a spill can't repeat straight away.
        val choices = tubes.indices.filter { it != dripTube }
        dripTube = choices.random(random)
        dripColor = random.nextInt(colors)
    }

    private fun checkClear(index: Int) {
        val tube = tubes[index]
        if (tube.size < CAPACITY || tube.any { it != tube[0] }) return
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
    }

    private fun levelUp() {
        interval = maxOf(MIN_INTERVAL, interval * 0.88f)
        // Every other level brings a new colour and a tube to sort it in.
        if (level % 2 == 1 && colors < MAX_COLORS) {
            colors++
            tubes.add(mutableListOf())
        }
    }

    override fun save(out: SaveWriter) {
        out.int(1) // save version
        out.int(tubes.size)
        tubes.forEach { t -> out.int(t.size); t.forEach { out.int(it) } }
        out.int(colors); out.int(score); out.int(lives); out.int(clears)
        out.int(combo); out.float(comboTimer)
        out.int(dripTube); out.int(dripColor); out.float(dripTimer); out.float(dripFall)
        out.float(interval); out.bool(started); out.bool(isGameOver)
    }

    override fun load(input: SaveReader) {
        check(input.int() == 1) { "Unknown save version" }
        val n = input.int()
        require(n in 2..MAX_COLORS + 2)
        val loaded = List(n) { MutableList(input.int()) { input.int() } }
        tubes.clear()
        tubes.addAll(loaded)
        colors = input.int(); score = input.int(); lives = input.int(); clears = input.int()
        combo = input.int(); comboTimer = input.float()
        dripTube = input.int(); dripColor = input.int(); dripTimer = input.float(); dripFall = input.float()
        interval = input.float(); started = input.bool(); isGameOver = input.bool()
        require(dripTube in tubes.indices && colors in 1..MAX_COLORS)
        require(tubes.all { t -> t.size <= CAPACITY && t.all { it in 0 until colors } })
        selected = -1
        effects.clear()
    }

    /** For tests: puts the next drip over [tube] with [color]. */
    internal fun aimDrip(tube: Int, color: Int) {
        dripTube = tube
        dripColor = color
    }
}
