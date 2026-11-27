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
        lastChanged = emptySet(); lastChain = 0
        isGameOver = (0 until columns).none { cells[rows - 1][it] == 0 }
    }

    fun canDrop(col: Int) = !isGameOver && col in 0 until columns && cells[rows - 1][col] == 0

    /** Drops [next] into [col]. Returns false if the column is full or the game is over. */
    fun drop(col: Int): Boolean {
        if (!canDrop(col)) return false
        val row = (0 until rows).first { cells[it][col] == 0 }
        cells[row][col] = next
        resolve(Cell(col, row))
        next = randomTile()
        isGameOver = (0 until columns).none { cells[rows - 1][it] == 0 }
        return true
    }

    private fun resolve(start: Cell) {
        var focus = listOf(start)
        val changed = mutableSetOf(start)
        var chain = 0
        while (true) {
            val candidates = focus + allCells()
            val target = candidates.firstOrNull { c ->
                val v = this[c.col, c.row]
                v != 0 && neighbours(c).any { this[it.col, it.row] == v }
            } ?: break

            val value = this[target.col, target.row]
            val same = neighbours(target).filter { this[it.col, it.row] == value }
            same.forEach { cells[it.row][it.col] = 0 }
            val merged = value shl same.size
            this[target.col, target.row] = merged
            score += merged
            chain++

            val moves = applyGravity()
            val newTarget = moves[target] ?: target
            focus = listOf(newTarget) + moves.values.filter { it != newTarget }
            changed += newTarget
        }
        lastChanged = changed
        lastChain = chain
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
