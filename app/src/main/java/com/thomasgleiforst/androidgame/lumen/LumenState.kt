package com.thomasgleiforst.androidgame.lumen

import com.thomasgleiforst.androidgame.common.SavableGame
import com.thomasgleiforst.androidgame.common.SaveReader
import com.thomasgleiforst.androidgame.common.SaveWriter
import kotlin.math.min
import kotlin.random.Random

/**
 * Lumen: steer a laser with mirrors against the clock.
 *
 * A square grid holds mirrors, half-mirror splitters, walls, crystals and mines. A laser
 * shines in from one edge. Tap a mirror or splitter to turn it a quarter turn (it flips
 * between / and \). A level is solved when the beam lights every crystal and no mine.
 * Splitters let the beam carry on straight and also bounce off them. Bolted mirrors don't turn.
 *
 * Every level is built backwards from a solution, so it can always be solved, and the
 * fewest taps that solve it is its par. Solving earns points (double for doing it in par)
 * and adds time to the clock. The run ends when the clock runs out. Skipping a level costs time.
 * The clock doesn't start until the first tap, so the first board can be studied for free.
 *
 * Zen mode (picked before the first tap) has no clock and never ends; skipping is free.
 * The screen keeps a count of every board ever solved in Zen.
 */
class LumenState(private val random: Random = Random.Default) : SavableGame {

    companion object {
        const val EMPTY = 0
        const val WALL = 1
        const val MIRROR = 2
        const val SPLITTER = 3
        const val CRYSTAL = 4
        const val MINE = 5

        const val START_TIME = 45f
        const val MAX_TIME = 99f
        const val SKIP_COST = 10f
        /** How long a solved board stays on screen before the next one. */
        const val SOLVE_PAUSE = 1.1f
        /** Most pieces a player can turn on one board, so par can be worked out exactly. */
        const val MAX_ROTATABLE = 13
        const val WALL_LEVEL = 3
        const val MINE_LEVEL = 5
        const val SPLIT_LEVEL = 6
        const val BOLT_LEVEL = 9
        private const val SAVE_VERSION = 2
        /** Where the count of every board ever solved in Zen mode is kept. */
        const val ZEN_SOLVED_KEY = "LUMEN_ZEN"

        /** Directions: right, down, left, up. */
        val DX = intArrayOf(1, 0, -1, 0)
        val DY = intArrayOf(0, 1, 0, -1)

        fun sizeFor(level: Int) = when {
            level <= 3 -> 5
            level <= 7 -> 6
            level <= 13 -> 7
            else -> 8
        }

        /** Where a beam heading [dir] goes after a mirror: orientation 0 is '/', 1 is '\'. */
        fun reflect(dir: Int, orient: Int) = if (orient == 0) 3 - dir else dir xor 1

        fun points(level: Int, perfect: Boolean) = (50 + 10 * level) * if (perfect) 2 else 1
        fun timeBonus(par: Int, perfect: Boolean) = 6f + 2f * par + if (perfect) 4f else 0f
    }

    var size = 5; private set
    var kind = IntArray(25); private set
    var orient = IntArray(25); private set
    var fixed = BooleanArray(25); private set
    /** The laser sits just outside the grid at this cell position, shining in [emitterDir]. */
    var emitterX = -1; private set
    var emitterY = 0; private set
    var emitterDir = 0; private set

    var level = 1; private set
    var score = 0; private set
    var timeLeft = START_TIME; private set
    var moves = 0; private set
    var par = 0; private set
    /** The clock runs once the player has tapped something. */
    var started = false; private set
    /** No clock and no end. Can only be changed before the first tap. */
    var zen = false
        set(value) { if (!started) field = value }
    /** Boards solved in this run. */
    var solvedCount = 0; private set
    /** Seconds since the board was solved, or -1 while it's still being played. */
    var solveTimer = -1f; private set
    var lastPoints = 0; private set
    var lastBonus = 0f; private set
    var lastPerfect = false; private set
    /** Counts boards built, so the screen knows when to forget its animations. */
    var board = 0; private set

    /** Bitmasks per cell of the directions the beam enters it in, and leaves it in. */
    var beamIn = IntArray(25); private set
    var beamOut = IntArray(25); private set
    var crystalsLit = 0; private set
    var crystalsTotal = 0; private set
    var mineLit = false; private set

    private var over = false
    override val isGameOver get() = over
    override val hasProgress get() = started || level > 1
    /** Zen has no clock, so there's nothing to pause, and the menu doesn't offer to resume it. */
    override var paused = false
        set(value) { field = value && !zen }
    override val offerResume get() = hasProgress && !isGameOver && !zen

    val solved get() = crystalsTotal > 0 && crystalsLit == crystalsTotal && !mineLit
    val solving get() = solveTimer >= 0f

    override fun reset() {
        level = 1
        score = 0
        timeLeft = START_TIME
        started = false
        solvedCount = 0
        over = false
        paused = false
        lastPoints = 0
        lastBonus = 0f
        lastPerfect = false
        newBoard()
    }

    fun index(x: Int, y: Int) = y * size + x
    fun inGrid(x: Int, y: Int) = x in 0 until size && y in 0 until size
    fun canTurn(i: Int) = (kind[i] == MIRROR || kind[i] == SPLITTER) && !fixed[i]

    fun update(dt: Float) {
        if (paused || over) return
        if (solving) {
            solveTimer += dt
            if (solveTimer >= SOLVE_PAUSE) {
                level++
                newBoard()
            }
            return
        }
        if (!started || zen) return
        timeLeft -= dt
        if (timeLeft <= 0f) {
            timeLeft = 0f
            over = true
        }
    }

    /** Turns the piece at ([x], [y]) if it can turn. Returns true if it did. */
    fun tap(x: Int, y: Int): Boolean {
        if (paused || over || solving || !inGrid(x, y)) return false
        val i = index(x, y)
        if (!canTurn(i)) return false
        orient[i] = orient[i] xor 1
        moves++
        started = true
        retrace()
        if (solved) {
            lastPerfect = moves <= par
            lastPoints = points(level, lastPerfect)
            lastBonus = if (zen) 0f else timeBonus(par, lastPerfect)
            score += lastPoints
            solvedCount++
            timeLeft = min(MAX_TIME, timeLeft + lastBonus)
            solveTimer = 0f
        }
        return true
    }

    /** Swaps this board for a new one of the same level, for [SKIP_COST] seconds. */
    fun skip() {
        if (paused || over || solving) return
        started = true
        if (!zen) timeLeft -= SKIP_COST
        if (timeLeft <= 0f) {
            timeLeft = 0f
            over = true
            return
        }
        newBoard()
    }

    // ---- Beam ----

    private var stack = IntArray(0)
    private var traceCrystals = 0
    private var traceMine = false

    /** Follows the beam with orientations [o], filling [ins] and [outs]. */
    private fun trace(o: IntArray, ins: IntArray, outs: IntArray) {
        ins.fill(0)
        outs.fill(0)
        val n = size
        if (stack.size < 8 * n * n + 8) stack = IntArray(8 * n * n + 8)
        var top = 0
        fun push(x: Int, y: Int, d: Int) {
            if (x in 0 until n && y in 0 until n) stack[top++] = (y * n + x) * 4 + d
        }
        push(emitterX + DX[emitterDir], emitterY + DY[emitterDir], emitterDir)
        while (top > 0) {
            val s = stack[--top]
            val i = s / 4
            val d = s % 4
            val bit = 1 shl d
            if (ins[i] and bit != 0) continue
            ins[i] = ins[i] or bit
            val x = i % n
            val y = i / n
            fun go(nd: Int) {
                outs[i] = outs[i] or (1 shl nd)
                push(x + DX[nd], y + DY[nd], nd)
            }
            when (kind[i]) {
                WALL, MINE -> {}
                MIRROR -> go(reflect(d, o[i]))
                SPLITTER -> { go(d); go(reflect(d, o[i])) }
                else -> go(d)
            }
        }
        traceCrystals = 0
        traceMine = false
        for (i in 0 until n * n) {
            if (ins[i] == 0) continue
            if (kind[i] == CRYSTAL) traceCrystals++
            if (kind[i] == MINE) traceMine = true
        }
    }

    private fun retrace() {
        trace(orient, beamIn, beamOut)
        crystalsLit = traceCrystals
        mineLit = traceMine
        crystalsTotal = kind.count { it == CRYSTAL }
    }

    /** The fewest turns that solve the board from here, or -1 if it can't be solved. */
    fun minTurns(): Int {
        val rot = (0 until size * size).filter { canTurn(it) }
        val o = orient.copyOf()
        val ins = IntArray(size * size)
        val outs = IntArray(size * size)
        val total = kind.count { it == CRYSTAL }
        var best = -1
        for (mask in 0 until (1 shl rot.size)) {
            val flips = Integer.bitCount(mask)
            if (best >= 0 && flips >= best) continue
            for (k in rot.indices) o[rot[k]] = orient[rot[k]] xor ((mask shr k) and 1)
            trace(o, ins, outs)
            if (traceCrystals == total && !traceMine) best = flips
        }
        return best
    }

    // ---- Level building ----

    private fun newBoard() {
        moves = 0
        solveTimer = -1f
        board++
        while (!tryBuild()) Unit
        retrace()
    }

    /** Builds a board backwards from a solution. False if this attempt didn't work out. */
    private fun tryBuild(): Boolean {
        val n = sizeFor(level)
        size = n
        kind = IntArray(n * n)
        orient = IntArray(n * n)
        fixed = BooleanArray(n * n)
        beamIn = IntArray(n * n)
        beamOut = IntArray(n * n)

        val along = random.nextInt(n)
        when (random.nextInt(4)) {
            0 -> { emitterX = -1; emitterY = along; emitterDir = 0 }
            1 -> { emitterX = along; emitterY = -1; emitterDir = 1 }
            2 -> { emitterX = n; emitterY = along; emitterDir = 2 }
            else -> { emitterX = along; emitterY = n; emitterDir = 3 }
        }

        // Walk the main beam, dropping turning pieces as it goes.
        val target = min(2 + (level - 1) / 2, 9)
        val passed = BooleanArray(n * n)
        val pieces = mutableListOf<Int>()
        val lastSegment = mutableListOf<Int>()
        var d = emitterDir
        var x = emitterX + DX[d]
        var y = emitterY + DY[d]
        var steps = 0
        while (true) {
            val i = index(x, y)
            if (kind[i] != EMPTY) return false
            if (pieces.size < target && !passed[i]) {
                val aheadOk = inGrid(x + DX[d], y + DY[d])
                if (!aheadOk || random.nextFloat() < 0.45f) {
                    val options = listOf((d + 1) % 4, (d + 3) % 4)
                        .filter { nd -> inGrid(x + DX[nd], y + DY[nd]) && kind[index(x + DX[nd], y + DY[nd])] == EMPTY }
                        .shuffled(random)
                    if (options.isNotEmpty()) {
                        val nd = options[0]
                        kind[i] = if (level >= SPLIT_LEVEL && random.nextFloat() < 0.25f) SPLITTER else MIRROR
                        orient[i] = if (reflect(d, 0) == nd) 0 else 1
                        pieces += i
                        passed[i] = true
                        lastSegment.clear()
                        d = nd
                        x += DX[d]; y += DY[d]
                        continue
                    }
                }
            }
            passed[i] = true
            lastSegment += i
            x += DX[d]; y += DY[d]
            if (!inGrid(x, y)) break
            if (++steps > 4 * n * n) return false
        }
        if (pieces.size < maxOf(2, target - 1) || lastSegment.isEmpty()) return false

        if (level >= BOLT_LEVEL) {
            for (p in pieces) if (random.nextFloat() < 0.25f) fixed[p] = true
            if (pieces.all { fixed[it] }) fixed[pieces[0]] = false
        }

        fun free() = (0 until n * n).filter { kind[it] == EMPTY && !passed[it] }
        fun nearPath(i: Int) = (0 until 4).any { k ->
            val nx = i % n + DX[k]; val ny = i / n + DY[k]
            inGrid(nx, ny) && passed[index(nx, ny)]
        }

        // Decoys: pieces off the beam's path, mostly right next to it so they tempt.
        val rotatable = pieces.count { !fixed[it] }
        val decoys = min(1 + level / 2, MAX_ROTATABLE - rotatable).coerceAtLeast(0)
        val spots = free().shuffled(random).sortedByDescending { nearPath(it) }
        for (i in spots.take(decoys)) {
            kind[i] = if (level >= SPLIT_LEVEL && random.nextFloat() < 0.2f) SPLITTER else MIRROR
            orient[i] = random.nextInt(2)
        }
        if (level >= WALL_LEVEL) {
            for (i in free().shuffled(random).take(min(1 + (level - WALL_LEVEL) / 3, 5))) kind[i] = WALL
        }

        // See where the solved beam goes, then put crystals on it and mines beside it.
        trace(orient, beamIn, beamOut)
        val lit = { i: Int -> beamIn[i] != 0 }
        val crystals = min(1 + (level - 1) / 3, 5)
        val end = lastSegment.filter { kind[it] == EMPTY && lit(it) }
        if (end.isEmpty()) return false
        kind[end.random(random)] = CRYSTAL
        val more = (0 until n * n).filter { kind[it] == EMPTY && lit(it) }.shuffled(random)
        for (i in more.take(crystals - 1)) kind[i] = CRYSTAL
        if (level >= MINE_LEVEL) {
            val mines = min(1 + (level - MINE_LEVEL) / 3, 4)
            val beside = (0 until n * n).filter { i ->
                kind[i] == EMPTY && !lit(i) && (0 until 4).any { k ->
                    val nx = i % n + DX[k]; val ny = i / n + DY[k]
                    inGrid(nx, ny) && canTurn(index(nx, ny))
                }
            }.shuffled(random)
            for (i in beside.take(mines)) kind[i] = MINE
        }
        trace(orient, beamIn, beamOut)
        if (traceCrystals != kind.count { it == CRYSTAL } || traceMine) return false

        // Scramble the turnable pieces so the board needs a few turns.
        val rot = (0 until n * n).filter { canTurn(it) }
        if (rot.isEmpty()) return false
        val solution = orient.copyOf()
        val need = min(rot.size, if (level <= 2) 1 else min(2 + (level - 3) / 4, 5))
        repeat(30) {
            for (i in rot) orient[i] = solution[i] xor random.nextInt(2)
            par = minTurns()
            if (par >= need) return true
        }
        return false
    }

    // Last, so every field above is set up before the first board is built.
    init {
        reset()
    }

    // ---- Saving ----

    override fun save(out: SaveWriter) {
        out.int(SAVE_VERSION)
        out.int(level); out.int(score); out.float(timeLeft); out.int(moves); out.int(par)
        out.bool(started); out.float(solveTimer); out.bool(zen); out.int(solvedCount)
        out.int(lastPoints); out.float(lastBonus); out.bool(lastPerfect)
        out.int(size); out.int(emitterX); out.int(emitterY); out.int(emitterDir)
        for (i in 0 until size * size) { out.int(kind[i]); out.int(orient[i]); out.bool(fixed[i]) }
    }

    override fun load(input: SaveReader) {
        val version = input.int()
        check(version in 1..SAVE_VERSION) { "Unknown save" }
        level = input.int(); score = input.int(); timeLeft = input.float(); moves = input.int(); par = input.int()
        started = false
        val wasStarted = input.bool(); solveTimer = input.float()
        if (version >= 2) { zen = input.bool(); solvedCount = input.int() } else { zen = false; solvedCount = level - 1 }
        started = wasStarted
        lastPoints = input.int(); lastBonus = input.float(); lastPerfect = input.bool()
        val n = input.int()
        check(n in 3..12)
        size = n
        emitterX = input.int(); emitterY = input.int(); emitterDir = input.int()
        kind = IntArray(n * n) { 0 }
        orient = IntArray(n * n)
        fixed = BooleanArray(n * n)
        for (i in 0 until n * n) {
            kind[i] = input.int().also { check(it in EMPTY..MINE) }
            orient[i] = input.int() and 1
            fixed[i] = input.bool()
        }
        beamIn = IntArray(n * n)
        beamOut = IntArray(n * n)
        over = false
        board++
        retrace()
    }
}
