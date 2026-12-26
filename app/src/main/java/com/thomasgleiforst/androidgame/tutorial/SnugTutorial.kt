package com.thomasgleiforst.androidgame.tutorial

import androidx.compose.ui.graphics.Color
import com.thomasgleiforst.androidgame.snug.SnugBackground
import com.thomasgleiforst.androidgame.snug.SnugState
import com.thomasgleiforst.androidgame.snug.SnugState.Cell
import com.thomasgleiforst.androidgame.snug.SnugState.Piece
import com.thomasgleiforst.androidgame.snug.drawGem
import com.thomasgleiforst.androidgame.snug.drawSnugBlock
import com.thomasgleiforst.androidgame.snug.drawSnugGhost
import com.thomasgleiforst.androidgame.snug.drawSnugGlow
import com.thomasgleiforst.androidgame.snug.drawSnugPiece
import com.thomasgleiforst.androidgame.snug.drawSnugVanishing
import com.thomasgleiforst.androidgame.snug.drawSnugWell

/** The boards in the pictures (digits are block colours) and the moves made on them. TutorialsTest checks them against the game. */
internal object SnugBoards {
    val bar2 = Piece(1, 0)
    val bar3 = Piece(2, 0)
    val bar5 = Piece(4, 0)
    val square = Piece(5, 0)
    val corner = Piece(8, 0)
    val tee = Piece(12, 0)

    class Move(val board: List<String>, val piece: Piece, val col: Int, val row: Int)

    private val empty = "........"

    val row = Move(listOf(empty, empty, empty, "..22....", "..22....", "3......5", "33.6..55", "1111...4"), bar3, 4, 7)
    val spin = Move(listOf(empty, empty, empty, empty, "22......", "2211..3.", "44.11.66", "4.557.11"), bar3.turn(), 5, 5)
    val gem = Move(listOf(empty, empty, empty, empty, "3.......", "33...22.", "1111..22", "6665577."), Piece(0, 0), 7, 7)
    val gemCell = Cell(3, 7)
    val comboFirst = Move(listOf(empty, empty, empty, empty, empty, "3......2", "111122..", "777333.."), bar2, 6, 7)
    val comboSecond = Move(listOf(empty, empty, empty, empty, empty, "3......2", "111122..", empty), bar2, 6, 6)
    val crowded = Move(listOf("111111..", "22.33.44", "2.533.4.", ".5.6.77.", "44..667.", "4.33.222", ".1.3.5.2", "11.66.55"), bar2, 6, 0)
    val roomy = Move(listOf(empty) + crowded.board.drop(1), bar5, 0, 0)
}

private const val CELL = 7f
private const val LEFT = 5f
private const val TOP = 2f
private const val TRAY = 4.2f
private const val SLOT_X = 81f
private val Gold = Color(0xFFFFD54F)

private fun slotY(slot: Int) = 11f + slot * 19f

private fun Stage.board(rows: List<String>, gem: Cell? = null) {
    backdrop(SnugBackground)
    drawSnugWell(px(LEFT, TOP), CELL * u)
    rows.forEachIndexed { r, line -> line.forEachIndexed { c, ch -> if (ch != '.') block(ch.digitToInt(), c, r, gem == Cell(c, r)) } }
}

private fun Stage.at(col: Float, row: Float) = px(LEFT + col * CELL, TOP + row * CELL)
private fun Stage.at(col: Int, row: Int) = at(col.toFloat(), row.toFloat())
private fun Stage.block(color: Int, col: Int, row: Int, gem: Boolean = false) = drawSnugBlock(color, at(col, row), CELL * u, gem = gem)

private fun Stage.inTray(piece: Piece, slot: Int) =
    drawSnugPiece(piece, px(SLOT_X - piece.width * TRAY / 2f, slotY(slot) - piece.height * TRAY / 2f), TRAY * u)

/** [piece] on its way from tray slot [slot] to a place on the board, [k] of the way there, with the finger below it. */
private fun Stage.dragged(piece: Piece, slot: Int, col: Int, row: Int, k: Float) {
    val x = mix(SLOT_X - piece.width * CELL / 2f, LEFT + col * CELL, k)
    val y = mix(slotY(slot) - piece.height * CELL, TOP + row * CELL, k)
    drawSnugPiece(piece, px(x, y), CELL * u, alpha = 0.92f)
    finger(x + piece.width * CELL / 2f, minOf(y + piece.height * CELL + 4f, 56f), down = true)
}

/** The outline and glow the game shows before you let go. */
private fun Stage.preview(move: SnugBoards.Move, lines: Set<Cell>) {
    for (c in lines) drawSnugGlow(at(c.col, c.row), CELL * u)
    for (c in move.piece.cells) drawSnugGhost(move.piece.color, at(move.col + c.col, move.row + c.row), CELL * u)
}

private fun rowCells(row: Int) = (0 until SnugState.SIZE).map { Cell(it, row) }.toSet()

private fun SnugBoards.Move.colorAt(c: Cell) =
    if (Cell(c.col - col, c.row - row) in piece.cells) piece.color else board[c.row][c.col].digitToInt()

private fun SnugBoards.Move.without(row: Int) = board.mapIndexed { r, line -> if (r == row) "........" else line }

/** Drags [move]'s piece in from [start] for a second, then clears [row] and shows [points]. */
private fun Stage.clearing(move: SnugBoards.Move, slot: Int, row: Int, t: Float, start: Float, points: String, gem: Cell? = null) {
    val end = start + 1.1f
    if (t < end) {
        board(move.board, gem)
        if (t > end - 0.4f) preview(move, rowCells(row))
        if (t < start) inTray(move.piece, slot) else dragged(move.piece, slot, move.col, move.row, ease(t, start, end - 0.2f))
    } else {
        board(move.without(row), gem.takeIf { it?.row != row })
        val k = part(t, end, end + 0.4f)
        if (k < 1f) for (c in rowCells(row)) drawSnugVanishing(move.colorAt(c), at(c.col, c.row), CELL * u, k)
        val rise = part(t, end, end + 1.3f)
        label(points, LEFT + 4 * CELL, TOP + (row - 0.2f - rise) * CELL, 6.5f, Color.White.fade((1f - rise) * 2.5f))
    }
}

internal val snugTutorial = listOf(
    TutorialStep(
        "Fill a row or column",
        "Drag pieces onto the board. A full row or column clears and scores. Clearing several lines with one piece scores " +
            "much more. You get three new pieces once all three are placed.",
        seconds = 4f,
    ) { t ->
        clearing(SnugBoards.row, 0, 7, t, 0.7f, "+100")
        inTray(SnugBoards.square, 1); inTray(SnugBoards.corner, 2)
    },
    TutorialStep(
        "Tap a piece to turn it",
        "Placing a turned piece uses up one spin. You can hold up to ${SnugState.MAX_SPINS}. Turning is free to try, so tap " +
            "until it's back the way it came if you change your mind.",
        seconds = 4.5f,
    ) { t ->
        val move = SnugBoards.spin
        val turned = t > 1f
        val k = ease(t, 1.7f, 2.8f)
        board(move.board)
        if (t > 3f) drawSnugPiece(move.piece, at(move.col, move.row), CELL * u)
        else if (t > 2.6f) preview(move, emptySet())
        if (!turned) inTray(SnugBoards.bar3, 1) else if (t < 1.7f) inTray(move.piece, 1) else if (t <= 3f) dragged(move.piece, 1, move.col, move.row, k)
        if (t < 1.4f) finger(SLOT_X, slotY(1) + 3f, down = t in 0.8f..1.15f)
        inTray(SnugBoards.square, 2)
        val spent = t > 3f
        for (i in 0 until 3) drawGem(px(SLOT_X + (i - 1) * 7f, 9f), 3f * u, if (i > 0 || spent) 0f else if (turned) 0.45f else 1f)
        label("Spins", SLOT_X, 15.5f, 4f, Color(0xFFB0BEC5), bold = false)
    },
    TutorialStep(
        "Clear gems to earn spins",
        "Some pieces carry a gem. Clear the block it sits on and you get a spin. If you already hold " +
            "${SnugState.MAX_SPINS}, the gem is worth ${SnugState.SPARE_GEM_POINTS} points instead.",
        seconds = 4f,
    ) { t ->
        clearing(SnugBoards.gem, 1, 7, t, 0.7f, "+1 spin", SnugBoards.gemCell)
        val fly = ease(t, 1.9f, 2.6f)
        if (t > 1.8f && fly < 1f) {
            drawGem(px(mix(LEFT + 3.5f * CELL, SLOT_X - 7f, fly), mix(TOP + 7.5f * CELL, 9f, fly)), 2.6f * u, 1f)
        }
        for (i in 0 until 3) drawGem(px(SLOT_X + (i - 1) * 7f, 9f), 3f * u, if (i == 0 && fly >= 1f) 1f else 0f)
        label("Spins", SLOT_X, 15.5f, 4f, Color(0xFFB0BEC5), bold = false)
        inTray(SnugBoards.tee, 2)
    },
    TutorialStep(
        "Keep a combo going",
        "Each clear in a row multiplies the points, up to ×${SnugState.MAX_MULTIPLIER}. The combo ends if you place " +
            "${SnugState.GRACE} pieces without clearing anything.",
        seconds = 5f,
    ) { t ->
        if (t < 2.4f) {
            clearing(SnugBoards.comboFirst, 0, 7, t, 0.4f, "+100")
            inTray(SnugBoards.bar2, 1)
        } else {
            clearing(SnugBoards.comboSecond, 1, 6, t, 2.4f, "+200")
            if (t > 3.5f) label("Combo ×2", SLOT_X, 30f, 6f, Gold)
        }
        inTray(SnugBoards.square, 2)
    },
    TutorialStep(
        "Every deal fits",
        "All three pieces can always be placed the way they come if you find the right order and spots. The game ends when " +
            "none of the pieces you have left fits anywhere.",
        seconds = 5.5f,
    ) { t ->
        if (t < 3.2f) clearing(SnugBoards.crowded, 1, 0, t, 1.5f, "+100") else {
            val move = SnugBoards.roomy
            board(move.board)
            if (t in 3.8f..4.4f) preview(move, emptySet())
            if (t > 4.4f) drawSnugPiece(move.piece, at(move.col, move.row), CELL * u)
        }
        when {
            t < 3.2f -> inTray(SnugBoards.bar5, 0)
            t < 4.4f -> dragged(SnugBoards.bar5, 0, 0, 0, ease(t, 3.2f, 4.2f))
        }
        when {
            t < 1.5f -> label("No room yet", SLOT_X, 18f, 5f, Color(0xFFFFAB91))
            t in 2.6f..3.2f -> label("Now it fits", SLOT_X, 18f, 5f, Color(0xFFA5D6A7))
        }
    },
)
