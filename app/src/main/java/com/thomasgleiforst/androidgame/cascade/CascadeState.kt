package com.thomasgleiforst.androidgame.cascade

import com.thomasgleiforst.androidgame.common.SavableGame
import com.thomasgleiforst.androidgame.common.SaveReader
import com.thomasgleiforst.androidgame.common.SaveWriter
import kotlin.math.max
import kotlin.random.Random

/**
 * Cascade: a falling-block puzzle where every block has a colour.
 *
 * - Pieces are random connected shapes of 3 or 4 blocks, using two colours.
 * - A full row clears, and so does any group of [GROUP_SIZE]+ touching blocks of one colour.
 * - After a clear, every loose block falls on its own (not as rows), which can set off
 *   further clears. Each step of a chain multiplies the points.
 *
 * Row 0 is the top of the well. Cell value 0 is empty, 1..[COLORS] is a colour.
 */
class CascadeState(private val random: Random = Random.Default) : SavableGame {

    data class Block(val dx: Int, val dy: Int, val color: Int)

    val columns = 8
    val rows = 16
    private val grid = Array(rows) { IntArray(columns) }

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

    internal fun setCell(col: Int, row: Int, color: Int) {
        grid[row][col] = color
    }

    override fun reset() {
        grid.forEach { it.fill(0) }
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
        for (b in piece) {
            val r = pieceY + b.dy
            if (r < 0) {
                isGameOver = true
                return
            }
            grid[r][pieceX + b.dx] = b.color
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
            for ((c, r) in clear) grid[r][c] = 0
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

    /** Every block falls on its own until it rests on something. */
    private fun settle() {
        for (c in 0 until columns) {
            var write = rows - 1
            for (r in rows - 1 downTo 0) {
                val v = grid[r][c]
                if (v == 0) continue
                grid[r][c] = 0
                grid[write][c] = v
                write--
            }
        }
    }

    private fun spawn() {
        piece = next
        next = randomPiece()
        val width = piece.maxOf { it.dx } + 1
        pieceX = (columns - width) / 2
        pieceY = -piece.maxOf { it.dy }
        if (!fits(piece, pieceX, pieceY)) isGameOver = true
    }

    /** A random connected shape of 3 or 4 blocks in two colours, grown one block at a time. */
    private fun randomPiece(): List<Block> {
        val size = if (random.nextFloat() < 0.35f) 3 else 4
        val cells = mutableListOf(0 to 0)
        while (cells.size < size) {
            val (x, y) = cells[random.nextInt(cells.size)]
            val (dx, dy) = listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)[random.nextInt(4)]
            val n = x + dx to y + dy
            if (n !in cells) cells += n
        }
        val a = 1 + random.nextInt(COLORS)
        val b = 1 + random.nextInt(COLORS)
        return normalise(cells.map { (x, y) -> Block(x, y, if (random.nextBoolean()) a else b) })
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
    }

    override fun load(input: SaveReader) {
        check(input.int() == SAVE_VERSION)
        score = input.int(); level = input.int(); blocksCleared = input.int()
        pieceX = input.int(); pieceY = input.int(); fallTimer = input.float()
        piece = List(input.int()) { Block(input.int(), input.int(), input.int()) }
        next = List(input.int()) { Block(input.int(), input.int(), input.int()) }
        for (r in 0 until rows) for (c in 0 until columns) grid[r][c] = input.int()
        isGameOver = false
        lastChain = 0
        lastCleared = emptySet()
    }

    companion object {
        const val COLORS = 4
        const val GROUP_SIZE = 6
        const val BLOCKS_PER_LEVEL = 40
        private const val SAVE_VERSION = 1
    }
}
