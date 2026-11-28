package com.thomasgleiforst.androidgame.cascade

import com.thomasgleiforst.androidgame.common.SavableGame
import com.thomasgleiforst.androidgame.common.SaveReader
import com.thomasgleiforst.androidgame.common.SaveWriter
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/**
 * Cascade: a falling-block puzzle where every block has a colour.
 *
 * - Pieces are random connected shapes of 4 or 5 blocks, using two colours (three, sometimes,
 *   from level [THREE_COLOUR_LEVEL]).
 * - A full row clears, and so does any group of [GROUP_SIZE]+ touching blocks of one colour.
 * - Blocks of a piece stay stuck together after it lands. After a clear, only what has lost
 *   its support falls, and it falls as a whole: a piece hanging off the stack stays put, so
 *   holes under overhangs don't fill themselves. Falling pieces can set off further clears,
 *   and each step of a chain multiplies the points.
 *
 * Row 0 is the top of the well. Cell value 0 is empty, 1..[COLORS] is a colour.
 */
class CascadeState(private val random: Random = Random.Default) : SavableGame {

    data class Block(val dx: Int, val dy: Int, val color: Int)

    val columns = 8
    val rows = 16
    private val grid = Array(rows) { IntArray(columns) }
    /** Which locked piece each cell came from; cells with the same id are stuck together. */
    private val ids = Array(rows) { IntArray(columns) }
    private var nextId = 1

    var piece: List<Block> = emptyList()
        private set
    var pieceX = 0
        private set
    var pieceY = 0
        private set
    var next: List<Block> = emptyList()
        private set

    var score = 0
        private set
    var level = 1
        private set
    var blocksCleared = 0
        private set
    /** Longest chain in the last lock, for a "Chain x3!" message. */
    var lastChain = 0
        private set
    /** Cells cleared by the last lock, for a flash effect. */
    var lastCleared: Set<Pair<Int, Int>> = emptySet()
        private set

    override var isGameOver = false
        private set
    override var paused = false
    override val hasProgress get() = score > 0 || grid.any { r -> r.any { it != 0 } }

    private var fallTimer = 0f

    init {
        reset()
    }

    operator fun get(col: Int, row: Int) = grid[row][col]

    /** True when the cell and its neighbour at (col+dx, row+dy) are filled and stuck together. */
    fun linked(col: Int, row: Int, dx: Int, dy: Int): Boolean {
        val c = col + dx
        val r = row + dy
        if (c !in 0 until columns || r !in 0 until rows) return false
        return grid[row][col] != 0 && grid[r][c] != 0 && ids[row][col] == ids[r][c]
    }

    /** Sets a cell. Cells given the same [id] are stuck together; by default each cell is loose. */
    internal fun setCell(col: Int, row: Int, color: Int, id: Int = nextId++) {
        grid[row][col] = color
        ids[row][col] = if (color == 0) 0 else id
        if (id >= nextId) nextId = id + 1
    }

    override fun reset() {
        grid.forEach { it.fill(0) }
        ids.forEach { it.fill(0) }
        nextId = 1
        score = 0
        level = 1
        blocksCleared = 0
        lastChain = 0
        lastCleared = emptySet()
        isGameOver = false
        paused = false
        fallTimer = 0f
        next = randomPiece()
        spawn()
    }

    val fallInterval get() = max(0.12f, 0.8f * Math.pow(0.88, (level - 1).toDouble()).toFloat())

    fun update(dt: Float) {
        if (isGameOver || paused) return
        fallTimer += dt
        while (fallTimer >= fallInterval && !isGameOver) {
            fallTimer -= fallInterval
            if (!tryMove(0, 1)) lock()
        }
    }

    fun moveLeft() = !isGameOver && !paused && tryMove(-1, 0)
    fun moveRight() = !isGameOver && !paused && tryMove(1, 0)

    /** Rotates clockwise, nudging sideways if the wall or blocks are in the way. */
    fun rotate(): Boolean {
        if (isGameOver || paused) return false
        val rotated = normalise(piece.map { Block(-it.dy, it.dx, it.color) })
        for (kick in listOf(0, -1, 1, -2, 2)) {
            if (fits(rotated, pieceX + kick, pieceY)) {
                piece = rotated
                pieceX += kick
                return true
            }
        }
        return false
    }

    /** Drops the piece straight down and locks it. */
    fun hardDrop() {
        if (isGameOver || paused) return
        var dropped = 0
        while (tryMove(0, 1)) dropped++
        score += dropped
        lock()
    }

    /** Where the piece would land, for the ghost outline. */
    fun ghostY(): Int {
        var y = pieceY
        while (fits(piece, pieceX, y + 1)) y++
        return y
    }

    private fun tryMove(dx: Int, dy: Int): Boolean {
        if (!fits(piece, pieceX + dx, pieceY + dy)) return false
        pieceX += dx
        pieceY += dy
        return true
    }

    private fun fits(blocks: List<Block>, x: Int, y: Int) = blocks.all {
        val c = x + it.dx
        val r = y + it.dy
        c in 0 until columns && r < rows && (r < 0 || grid[r][c] == 0)
    }

    private fun lock() {
        val id = nextId++
        for (b in piece) {
            val r = pieceY + b.dy
            if (r < 0) {
                isGameOver = true
                return
            }
            grid[r][pieceX + b.dx] = b.color
            ids[r][pieceX + b.dx] = id
        }
        resolve()
        fallTimer = 0f
        spawn()
    }

    /** Clears rows and colour groups, lets blocks fall, and repeats until nothing clears. */
    internal fun resolve() {
        var chain = 0
        val allCleared = mutableSetOf<Pair<Int, Int>>()
        while (true) {
            val clear = mutableSetOf<Pair<Int, Int>>()
            for (r in 0 until rows) {
                if (grid[r].all { it != 0 }) for (c in 0 until columns) clear += c to r
            }
            clear += colourGroups()
            if (clear.isEmpty()) break
            chain++
            for ((c, r) in clear) { grid[r][c] = 0; ids[r][c] = 0 }
            score += clear.size * 10 * chain * level
            blocksCleared += clear.size
            allCleared += clear
            settle()
        }
        lastChain = chain
        lastCleared = allCleared
        level = 1 + blocksCleared / BLOCKS_PER_LEVEL
    }

    private fun colourGroups(): Set<Pair<Int, Int>> {
        val seen = Array(rows) { BooleanArray(columns) }
        val result = mutableSetOf<Pair<Int, Int>>()
        for (r in 0 until rows) for (c in 0 until columns) {
            val color = grid[r][c]
            if (color == 0 || seen[r][c]) continue
            val group = mutableListOf<Pair<Int, Int>>()
            val stack = ArrayDeque(listOf(c to r))
            seen[r][c] = true
            while (stack.isNotEmpty()) {
                val (x, y) = stack.removeLast()
                group += x to y
                for ((nx, ny) in listOf(x - 1 to y, x + 1 to y, x to y - 1, x to y + 1)) {
                    if (nx in 0 until columns && ny in 0 until rows && !seen[ny][nx] && grid[ny][nx] == color) {
                        seen[ny][nx] = true
                        stack.addLast(nx to ny)
                    }
                }
            }
            if (group.size >= GROUP_SIZE) result += group
        }
        return result
    }

    /**
     * Sticky gravity: each clump of stuck-together blocks (what is left of a piece) falls as one
     * rigid shape until something is under it. Anything still resting on the stack stays where
     * it is, even with a gap beneath part of it.
     */
    private fun settle() {
        while (true) {
            var moved = false
            // Lowest clumps first, so a stack of loose clumps comes down together.
            for (clump in clumps().sortedByDescending { cl -> cl.maxOf { it.second } }) {
                val cells = clump.toSet()
                val canFall = clump.all { (c, r) ->
                    r + 1 < rows && (grid[r + 1][c] == 0 || (c to r + 1) in cells)
                }
                if (!canFall) continue
                moved = true
                // Move bottom cells first so nothing is overwritten.
                for ((c, r) in clump.sortedByDescending { it.second }) {
                    grid[r + 1][c] = grid[r][c]; ids[r + 1][c] = ids[r][c]
                    grid[r][c] = 0; ids[r][c] = 0
                }
            }
            if (!moved) return
        }
    }

    /** Groups of touching cells that share a piece id. */
    private fun clumps(): List<List<Pair<Int, Int>>> {
        val seen = Array(rows) { BooleanArray(columns) }
        val result = mutableListOf<List<Pair<Int, Int>>>()
        for (r in 0 until rows) for (c in 0 until columns) {
            if (grid[r][c] == 0 || seen[r][c]) continue
            val id = ids[r][c]
            val clump = mutableListOf<Pair<Int, Int>>()
            val stack = ArrayDeque(listOf(c to r))
            seen[r][c] = true
            while (stack.isNotEmpty()) {
                val (x, y) = stack.removeLast()
                clump += x to y
                for ((nx, ny) in listOf(x - 1 to y, x + 1 to y, x to y - 1, x to y + 1)) {
                    if (nx in 0 until columns && ny in 0 until rows && !seen[ny][nx] &&
                        grid[ny][nx] != 0 && ids[ny][nx] == id
                    ) {
                        seen[ny][nx] = true
                        stack.addLast(nx to ny)
                    }
                }
            }
            result += clump
        }
        return result
    }

    private fun spawn() {
        piece = next
        next = randomPiece()
        val width = piece.maxOf { it.dx } + 1
        pieceX = (columns - width) / 2
        pieceY = -piece.maxOf { it.dy }
        if (!fits(piece, pieceX, pieceY)) isGameOver = true
    }

    /**
     * A random connected shape of 4 or 5 blocks, grown one block at a time, in two colours
     * (or three, now and then, from level [THREE_COLOUR_LEVEL]). Five-block pieces get more
     * common as the level rises.
     */
    private fun randomPiece(): List<Block> {
        val fiveChance = min(0.7f, 0.35f + 0.05f * (level - 1))
        val size = if (random.nextFloat() < fiveChance) 5 else 4
        val cells = mutableListOf(0 to 0)
        while (cells.size < size) {
            val (x, y) = cells[random.nextInt(cells.size)]
            val (dx, dy) = listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)[random.nextInt(4)]
            val n = x + dx to y + dy
            if (n !in cells) cells += n
        }
        val colourCount = if (level >= THREE_COLOUR_LEVEL && random.nextFloat() < 0.3f) 3 else 2
        val colours = List(colourCount) { 1 + random.nextInt(COLORS) }
        return normalise(cells.map { (x, y) -> Block(x, y, colours[random.nextInt(colourCount)]) })
    }

    private fun normalise(blocks: List<Block>): List<Block> {
        val minX = blocks.minOf { it.dx }
        val minY = blocks.minOf { it.dy }
        return blocks.map { it.copy(dx = it.dx - minX, dy = it.dy - minY) }
    }

    override fun save(out: SaveWriter) {
        out.int(SAVE_VERSION).int(score).int(level).int(blocksCleared).int(pieceX).int(pieceY).float(fallTimer)
        for (list in listOf(piece, next)) {
            out.int(list.size)
            list.forEach { out.int(it.dx).int(it.dy).int(it.color) }
        }
        grid.forEach { row -> row.forEach { out.int(it) } }
        out.int(nextId)
        ids.forEach { row -> row.forEach { out.int(it) } }
    }

    override fun load(input: SaveReader) {
        val version = input.int()
        check(version == 1 || version == SAVE_VERSION)
        score = input.int(); level = input.int(); blocksCleared = input.int()
        pieceX = input.int(); pieceY = input.int(); fallTimer = input.float()
        piece = List(input.int()) { Block(input.int(), input.int(), input.int()) }
        next = List(input.int()) { Block(input.int(), input.int(), input.int()) }
        for (r in 0 until rows) for (c in 0 until columns) grid[r][c] = input.int()
        if (version == 1) {
            // Older saves have no piece ids: treat every block as loose.
            nextId = 1
            for (r in 0 until rows) for (c in 0 until columns) ids[r][c] = if (grid[r][c] != 0) nextId++ else 0
        } else {
            nextId = input.int()
            for (r in 0 until rows) for (c in 0 until columns) ids[r][c] = input.int()
        }
        isGameOver = false
        lastChain = 0
        lastCleared = emptySet()
    }

    companion object {
        const val COLORS = 4
        const val GROUP_SIZE = 6
        const val BLOCKS_PER_LEVEL = 40
        const val THREE_COLOUR_LEVEL = 3
        private const val SAVE_VERSION = 2
    }
}
