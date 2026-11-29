package com.thomasgleiforst.androidgame.merge

import com.thomasgleiforst.androidgame.common.SavableGame
import com.thomasgleiforst.androidgame.common.SaveReader
import com.thomasgleiforst.androidgame.common.SaveWriter
import kotlin.random.Random

/**
 * Drop-and-merge puzzle logic.
 *
 * Tiles are dropped into a column and fall to the lowest free cell (row 0 is the bottom).
 * A tile absorbs every orthogonal neighbour with the same value, doubling once per tile
 * absorbed. Gravity then applies and any tiles that moved can merge again, so chains form.
 */
class MergeBoard(
    val columns: Int = 5,
    val rows: Int = 7,
    private val random: Random = Random.Default,
) : SavableGame {
    data class Cell(val col: Int, val row: Int)

    /** A copy of the board, indexed `[row][col]`, used to replay a move step by step. */
    class Snapshot(private val cells: List<IntArray>) {
        operator fun get(col: Int, row: Int): Int = cells[row][col]
    }

    /**
     * One merge inside a move: the [absorbed] tiles (all equal to [value]) join [target], which
     * becomes [result]. Afterwards gravity moves the tiles listed in [falls] (old -> new cell).
     * [before] is the board just before the tiles join.
     */
    data class MergeStep(
        val before: Snapshot,
        val target: Cell,
        val absorbed: List<Cell>,
        val value: Int,
        val result: Int,
        val falls: Map<Cell, Cell>,
    ) {
        /** Tiles in the merge, including the target. */
        val count get() = absorbed.size + 1
    }

    /** Everything that happened in one drop, so the screen can animate and explain it. */
    data class Move(
        val before: Snapshot,
        val landing: Cell,
        val value: Int,
        val steps: List<MergeStep>,
    ) {
        val points get() = steps.sumOf { it.result }
    }

    private val cells = Array(rows) { IntArray(columns) }

    var next = 2
        internal set
    var score = 0
        private set
    var maxTile = 2
        private set
    override var isGameOver = false
        private set
    /** Turn-based, so pausing changes nothing; kept for the shared interface. */
    override var paused = false
    override val hasProgress get() = cells.any { row -> row.any { it != 0 } }

    /** Cells changed by the last drop, for a highlight effect. */
    var lastChanged: Set<Cell> = emptySet()
        private set
    /** Number of merges caused by the last drop. */
    var lastChain = 0
        private set
    /** Step-by-step record of the last drop, or null before the first drop. */
    var lastMove: Move? = null
        private set

    init {
        reset()
    }

    operator fun get(col: Int, row: Int): Int = cells[row][col]

    internal operator fun set(col: Int, row: Int, value: Int) {
        cells[row][col] = value
        if (value > maxTile) maxTile = value
    }

    override fun reset() {
        cells.forEach { it.fill(0) }
        score = 0
        maxTile = 2
        isGameOver = false
        lastChanged = emptySet()
        lastChain = 0
        lastMove = null
        next = randomTile()
    }

    override fun save(out: SaveWriter) {
        out.int(SAVE_VERSION).int(columns).int(rows).int(next).int(score).int(maxTile)
        cells.forEach { row -> row.forEach { out.int(it) } }
    }

    override fun load(input: SaveReader) {
        check(input.int() == SAVE_VERSION)
        check(input.int() == columns && input.int() == rows)
        val n = input.int(); val sc = input.int(); val mx = input.int()
        val loaded = Array(rows) { IntArray(columns) { input.int() } }
        loaded.forEachIndexed { r, row -> row.copyInto(cells[r]) }
        next = n; score = sc; maxTile = mx
        lastChanged = emptySet(); lastChain = 0; lastMove = null
        isGameOver = (0 until columns).none { cells[rows - 1][it] == 0 }
    }

    fun canDrop(col: Int) = !isGameOver && col in 0 until columns && cells[rows - 1][col] == 0

    /** Drops [next] into [col]. Returns false if the column is full or the game is over. */
    fun drop(col: Int): Boolean {
        if (!canDrop(col)) return false
        val row = (0 until rows).first { cells[it][col] == 0 }
        val before = snapshot()
        cells[row][col] = next
        val steps = resolve(Cell(col, row))
        lastMove = Move(before, Cell(col, row), next, steps)
        next = randomTile()
        isGameOver = (0 until columns).none { cells[rows - 1][it] == 0 }
        return true
    }

    private fun snapshot() = Snapshot(cells.map { it.copyOf() })

    private fun resolve(start: Cell): List<MergeStep> {
        var focus = listOf(start)
        val changed = mutableSetOf(start)
        val steps = mutableListOf<MergeStep>()
        var chain = 0
        while (true) {
            // The tile touching the most matches absorbs them, so a tile that lands between two
            // equal tiles takes both rather than being swallowed by one. Ties go to tiles that
            // just landed or merged, then bottom-up.
            val candidates = (focus + allCells()).distinct()
            val target = candidates
                .map { c -> c to matchCount(c) }
                .filter { it.second > 0 }
                .maxByOrNull { it.second }
                ?.first ?: break

            val value = this[target.col, target.row]
            val before = snapshot()
            val same = neighbours(target).filter { this[it.col, it.row] == value }
            same.forEach { cells[it.row][it.col] = 0 }
            val merged = value shl same.size
            this[target.col, target.row] = merged
            score += merged
            chain++

            val moves = applyGravity()
            steps += MergeStep(before, target, same, value, merged, moves)
            val newTarget = moves[target] ?: target
            focus = listOf(newTarget) + moves.values.filter { it != newTarget }
            changed += newTarget
        }
        lastChanged = changed
        lastChain = chain
        return steps
    }

    /** Compacts each column downwards. Returns old position -> new position for moved tiles. */
    private fun applyGravity(): Map<Cell, Cell> {
        val moves = mutableMapOf<Cell, Cell>()
        for (col in 0 until columns) {
            var write = 0
            for (row in 0 until rows) {
                val v = cells[row][col]
                if (v == 0) continue
                if (row != write) {
                    cells[write][col] = v
                    cells[row][col] = 0
                    moves[Cell(col, row)] = Cell(col, write)
                }
                write++
            }
        }
        return moves
    }

    private fun matchCount(c: Cell): Int {
        val v = this[c.col, c.row]
        return if (v == 0) 0 else neighbours(c).count { this[it.col, it.row] == v }
    }

    private fun neighbours(c: Cell): List<Cell> = listOf(
        Cell(c.col, c.row - 1),
        Cell(c.col - 1, c.row),
        Cell(c.col + 1, c.row),
        Cell(c.col, c.row + 1),
    ).filter { it.col in 0 until columns && it.row in 0 until rows }

    private fun allCells() = (0 until rows).flatMap { r -> (0 until columns).map { Cell(it, r) } }

    /** Small values are more likely; the range grows as bigger tiles appear. */
    private fun randomTile(): Int {
        val cap = (maxTile / 4).coerceIn(8, 64)
        val options = generateSequence(2) { it * 2 }.takeWhile { it <= cap }.toList()
        val i = minOf(random.nextInt(options.size), random.nextInt(options.size))
        return options[i]
    }

    private companion object {
        const val SAVE_VERSION = 1
    }
}
