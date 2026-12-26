package com.thomasgleiforst.androidgame.snug

import com.thomasgleiforst.androidgame.common.SavableGame
import com.thomasgleiforst.androidgame.common.SaveReader
import com.thomasgleiforst.androidgame.common.SaveWriter
import kotlin.random.Random

/**
 * Block-fitting puzzle logic. You get three pieces at a time and place them anywhere on an 8x8
 * board; full rows and columns clear. The run ends when none of the pieces left can be placed.
 *
 * Two things set it apart. Every deal can be placed in full, in some order, exactly as dealt,
 * so a loss is never down to the draw. And some pieces carry a gem: clear it to earn a spin,
 * which lets you place one piece turned.
 *
 * The board is also kept as a 64-bit mask (bit = row * 8 + col) to make searching it cheap.
 */
class SnugState(private val random: Random = Random.Default) : SavableGame {
    data class Cell(val col: Int, val row: Int)

    /**
     * A piece in the tray. It was dealt turned [dealt] quarter turns and now sits at [turns];
     * [gem] is the index of the cell carrying a gem, or -1.
     */
    data class Piece(val shape: Int, val dealt: Int, val turns: Int = dealt, val gem: Int = -1) {
        val cells: List<Cell> = turnedCells(shape, turns)
        val width = cells.maxOf { it.col } + 1
        val height = cells.maxOf { it.row } + 1
        /** 1-based colour, the same for every turn of a shape. */
        val color get() = SHAPES[shape].color
        internal val mask: Long = maskOf(cells)
        /** Whether it covers different cells than it did when dealt, so placing it costs a spin. */
        val turned: Boolean get() = mask != maskOf(turnedCells(shape, dealt))
        /** Turned a quarter clockwise. */
        fun turn() = copy(turns = (turns + 1) % 4)
        /** False for squares, which look the same whichever way they're turned. */
        val canTurn: Boolean get() = turn().mask != mask
    }

    class Shape(val color: Int, val weight: Int, val cells: List<Cell>)

    /** What one placement cleared, for the screen to animate. */
    class Clear(
        /** Cleared cells with the colour each had. */
        val cells: Map<Cell, Int>,
        val lines: Int,
        val points: Int,
        val combo: Int,
        val spinsEarned: Int,
        val emptied: Boolean,
    )

    private val colors = IntArray(SIZE * SIZE)
    private var gems = 0L
    /** Filled cells, one bit each. */
    internal var filled = 0L
        private set

    private val slots = arrayOfNulls<Piece>(TRAY)
    /** The three tray slots; null once that piece is placed. */
    val tray: List<Piece?> get() = slots.asList()

    var score = 0
        private set
    var spins = START_SPINS
        private set
    /** Clears in a row, each at most [GRACE] pieces after the last. */
    var combo = 0
        private set
    /** Pieces left to place before the combo is lost, counting the one that has to clear. */
    var comboLeft = 0
        private set
    /** Deals so far, counting the pieces in the tray now. */
    private var deals = 0
    var lastClear: Clear? = null
        private set
    override var isGameOver = false
        private set
    /** Turn-based, so pausing changes nothing; kept for the shared interface. */
    override var paused = false
    override val hasProgress get() = score > 0

    /** The points multiplier the next clear would get. */
    val nextMultiplier get() = (combo + 1).coerceAtMost(MAX_MULTIPLIER)

    init {
        reset()
    }

    /** The colour at [col], [row], or 0 if it's empty. */
    operator fun get(col: Int, row: Int): Int = colors[row * SIZE + col]
    fun hasGem(col: Int, row: Int) = gems and bit(col, row) != 0L

    override fun reset() {
        colors.fill(0)
        gems = 0L
        filled = 0L
        score = 0
        spins = START_SPINS
        combo = 0
        comboLeft = 0
        lastClear = null
        isGameOver = false
        deals = 0
        deal()
    }

    /** Spins not already set aside for a turned piece in the tray. */
    val freeSpins get() = spins - slots.count { it?.turned == true }

    /**
     * Turns the piece in [slot] a quarter clockwise. Turning is free to try; a spin is only used
     * up when a turned piece is placed. Returns false if there's no spin for it or it's square.
     */
    fun turn(slot: Int): Boolean {
        val piece = slots[slot] ?: return false
        if (isGameOver || !piece.canTurn || (!piece.turned && freeSpins <= 0)) return false
        slots[slot] = piece.turn()
        return true
    }

    fun canPlace(piece: Piece, col: Int, row: Int) =
        col >= 0 && row >= 0 && col + piece.width <= SIZE && row + piece.height <= SIZE &&
            filled and (piece.mask shl (row * SIZE + col)) == 0L

    /** Whether the piece in [slot] can go somewhere, turning it if there's a spin for that. */
    fun canPlaceAnywhere(slot: Int): Boolean {
        val piece = slots[slot] ?: return false
        if (fits(filled, piece)) return true
        val turnable = piece.turned || freeSpins > 0
        return turnable && (1..3).any { fits(filled, piece.copy(turns = (piece.turns + it) % 4)) }
    }

    /** The rows and columns that placing [piece] at [col], [row] would clear, as cells. */
    fun wouldClear(piece: Piece, col: Int, row: Int): Set<Cell> =
        if (!canPlace(piece, col, row)) emptySet()
        else cellsOf(fullLines(filled or (piece.mask shl (row * SIZE + col))).first)

    /** Places the piece in [slot] with its top left corner at [col], [row]. Returns false if it doesn't fit. */
    fun place(slot: Int, col: Int, row: Int): Boolean {
        val piece = slots[slot] ?: return false
        if (isGameOver || !canPlace(piece, col, row)) return false
        if (piece.turned) spins--
        piece.cells.forEachIndexed { i, c ->
            colors[(row + c.row) * SIZE + col + c.col] = piece.color
            if (i == piece.gem) gems = gems or bit(col + c.col, row + c.row)
        }
        filled = filled or (piece.mask shl (row * SIZE + col))
        slots[slot] = null
        score += piece.cells.size
        clearLines()
        if (slots.all { it == null }) deal()
        isGameOver = (0 until TRAY).none { canPlaceAnywhere(it) }
        return true
    }

    private fun clearLines() {
        val (gone, lines) = fullLines(filled)
        lastClear = null
        if (lines == 0) {
            if (comboLeft > 0 && --comboLeft == 0) combo = 0
            return
        }
        val multiplier = nextMultiplier
        combo++
        comboLeft = GRACE
        val cleared = cellsOf(gone).associateWith { this[it.col, it.row] }
        val found = java.lang.Long.bitCount(gems and gone)
        val earned = minOf(found, MAX_SPINS - spins)
        spins += earned
        cleared.keys.forEach { colors[it.row * SIZE + it.col] = 0 }
        gems = gems and gone.inv()
        filled = filled and gone.inv()
        val emptied = filled == 0L
        val points = linePoints(lines) * multiplier + (found - earned) * SPARE_GEM_POINTS + if (emptied) EMPTY_POINTS else 0
        score += points
        lastClear = Clear(cleared, lines, points, combo, earned, emptied)
    }

    /**
     * Deals three pieces that can all be placed in some order. On a crowded board, random deals
     * often can't, so after a while it leans towards small pieces. Three single blocks always fit.
     */
    private fun deal() {
        var pieces: List<Piece>
        var attempt = 0
        do {
            val biggest = when {
                attempt < 40 -> 9
                attempt < 80 -> 4
                attempt < 120 -> 3
                else -> 1
            }
            pieces = List(TRAY) { randomPiece(biggest) }
            attempt++
        } while (!allFit(filled, pieces))
        if (random.nextFloat() < GEM_CHANCE) {
            val i = random.nextInt(TRAY)
            pieces = pieces.mapIndexed { k, p -> if (k == i) p.copy(gem = random.nextInt(p.cells.size)) else p }
        }
        pieces.forEachIndexed { i, p -> slots[i] = p }
        deals++
    }

    private fun randomPiece(biggest: Int): Piece {
        val options = SHAPES.indices.filter { SHAPES[it].cells.size <= biggest }
        var pick = random.nextInt(options.sumOf { weight(it) })
        val shape = options.first { pick -= weight(it); pick < 0 }
        return Piece(shape, random.nextInt(4))
    }

    /** How often [shape] turns up. As a run goes on, big pieces get more common and small ones rarer. */
    private fun weight(shape: Int): Int {
        val stage = (deals / DEALS_PER_STAGE).coerceAtMost(MAX_STAGE)
        val size = SHAPES[shape].cells.size
        return when {
            size >= 5 -> SHAPES[shape].weight + 2 * stage
            size <= 3 -> (SHAPES[shape].weight - stage).coerceAtLeast(1)
            else -> SHAPES[shape].weight
        }
    }

    override fun save(out: SaveWriter) {
        out.int(SAVE_VERSION).int(score).int(spins).int(combo).int(comboLeft).int(deals)
        for (i in colors.indices) out.int(colors[i] * 2 + if (gems ushr i and 1L != 0L) 1 else 0)
        for (p in slots) if (p == null) out.int(-1) else out.int(p.shape).int(p.dealt).int(p.turns).int(p.gem)
    }

    override fun load(input: SaveReader) {
        check(input.int() == SAVE_VERSION)
        score = input.int(); spins = input.int(); combo = input.int(); comboLeft = input.int(); deals = input.int()
        check(score >= 0 && spins in 0..MAX_SPINS && combo >= 0 && comboLeft in 0..GRACE && deals >= 1)
        gems = 0L
        filled = 0L
        for (i in colors.indices) {
            val v = input.int()
            check(v / 2 in 0..COLORS)
            colors[i] = v / 2
            if (v / 2 > 0) {
                filled = filled or (1L shl i)
                if (v % 2 == 1) gems = gems or (1L shl i)
            }
        }
        for (i in slots.indices) {
            val shape = input.int()
            slots[i] = if (shape < 0) null else {
                val p = Piece(shape, input.int(), input.int(), input.int())
                check(p.dealt in 0..3 && p.turns in 0..3 && p.gem in -1 until p.cells.size)
                p
            }
        }
        check(slots.any { it != null } && freeSpins >= 0)
        lastClear = null
        isGameOver = (0 until TRAY).none { canPlaceAnywhere(it) }
    }

    companion object {
        const val SIZE = 8
        const val TRAY = 3
        const val COLORS = 7
        const val START_SPINS = 1
        const val MAX_SPINS = 3
        /** A combo lives on while one of the next this many pieces clears something. */
        const val GRACE = 3
        const val MAX_MULTIPLIER = 10
        const val SPARE_GEM_POINTS = 200
        const val EMPTY_POINTS = 1000
        private const val DEALS_PER_STAGE = 15
        private const val MAX_STAGE = 4
        private const val GEM_CHANCE = 0.4f
        private const val SAVE_VERSION = 1

        /** 100 for one line, 300 for two at once, then 600, 1000... */
        fun linePoints(lines: Int) = 50 * lines * (lines + 1)

        private fun shape(color: Int, weight: Int, vararg rows: String) = Shape(
            color, weight,
            rows.flatMapIndexed { r, line -> line.mapIndexedNotNull { c, ch -> if (ch == '#') Cell(c, r) else null } },
        )

        /** Every piece, up to turning. Saves refer to these by position, so only add at the end. */
        val SHAPES = listOf(
            shape(1, 2, "#"),
            shape(1, 5, "##"),
            shape(1, 8, "###"),
            shape(1, 8, "####"),
            shape(1, 6, "#####"),
            shape(2, 8, "##", "##"),
            shape(2, 8, "###", "###"),
            shape(2, 5, "###", "###", "###"),
            shape(3, 6, "#.", "##"),
            shape(3, 6, "#..", "#..", "###"),
            shape(4, 6, "#.", "#.", "##"),
            shape(5, 6, ".#", ".#", "##"),
            shape(6, 8, "###", ".#."),
            shape(7, 4, ".##", "##."),
            shape(7, 4, "##.", ".##"),
        )

        /** The cells of [shape] after [turns] quarter turns clockwise. Cells keep their order, so a gem stays on its cell. */
        private fun turnedCells(shape: Int, turns: Int): List<Cell> {
            var cells = SHAPES[shape].cells
            repeat(turns) {
                val height = cells.maxOf { it.row }
                cells = cells.map { Cell(height - it.row, it.col) }
            }
            return cells
        }

        private fun bit(col: Int, row: Int) = 1L shl (row * SIZE + col)
        private fun maskOf(cells: List<Cell>) = cells.fold(0L) { m, c -> m or bit(c.col, c.row) }
        private fun cellsOf(mask: Long): Set<Cell> =
            (0 until SIZE * SIZE).filter { mask ushr it and 1L != 0L }.map { Cell(it % SIZE, it / SIZE) }.toSet()

        private const val ROW = 0xFFL
        private const val COLUMN = 0x0101010101010101L

        /** The cells in full rows and columns of [board], and how many such lines there are. */
        internal fun fullLines(board: Long): Pair<Long, Int> {
            var gone = 0L
            var lines = 0
            for (i in 0 until SIZE) {
                val row = ROW shl (i * SIZE)
                val column = COLUMN shl i
                if (board and row == row) { gone = gone or row; lines++ }
                if (board and column == column) { gone = gone or column; lines++ }
            }
            return gone to lines
        }

        /** Every place [piece] fits on [board], as the mask of cells it would fill. */
        internal fun spots(board: Long, piece: Piece): Sequence<Long> = sequence {
            for (row in 0..SIZE - piece.height) for (col in 0..SIZE - piece.width) {
                val m = piece.mask shl (row * SIZE + col)
                if (board and m == 0L) yield(m)
            }
        }

        private fun fits(board: Long, piece: Piece) = spots(board, piece).any()

        /** Whether all of [pieces] can be placed on [board] as they are, in some order. */
        internal fun allFit(board: Long, pieces: List<Piece>): Boolean {
            if (pieces.isEmpty()) return true
            // A piece that has no room now may get some once another clears a line, so try every order.
            return pieces.indices.any { i ->
                val rest = pieces.filterIndexed { k, _ -> k != i }
                spots(board, pieces[i]).any { m ->
                    val after = board or m
                    allFit(after and fullLines(after).first.inv(), rest)
                }
            }
        }
    }
}
