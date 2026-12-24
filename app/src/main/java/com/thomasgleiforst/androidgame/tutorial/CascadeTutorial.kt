package com.thomasgleiforst.androidgame.tutorial

import androidx.compose.ui.graphics.Color
import com.thomasgleiforst.androidgame.cascade.CascadeState
import com.thomasgleiforst.androidgame.cascade.Well
import com.thomasgleiforst.androidgame.cascade.drawBlock
import com.thomasgleiforst.androidgame.cascade.drawGhost
import com.thomasgleiforst.androidgame.cascade.drawLink
import kotlin.math.roundToInt

private const val CELL = 7f
private const val LEFT = 22f
private const val BOTTOM = 58f
private const val RED = 1
private const val BLUE = 2
private const val YELLOW = 3
private const val GREEN = 4

/** A block at column [x], [y] rows up from the floor. */
private class B(val x: Int, val y: Int, val color: Int)

private fun Stage.well() {
    backdrop(Color(0xFF101418))
    box(LEFT, 2f, CELL * 8, 56f, Well, round = CELL * 0.2f)
}

private fun corner(x: Float, y: Float) = LEFT + x * CELL to BOTTOM - (y + 1) * CELL

/** Blocks that belong to one piece, joined by the same links the game draws. */
private fun Stage.piece(blocks: List<B>, dx: Float = 0f, dy: Float = 0f) {
    for (b in blocks) {
        val (x, y) = corner(b.x + dx, b.y + dy)
        drawBlock(b.color, px(x, y), CELL * u, 1f)
    }
    for (b in blocks) {
        val (x, y) = corner(b.x + dx, b.y + dy)
        if (blocks.any { it.x == b.x + 1 && it.y == b.y }) drawLink(px(x, y), CELL * u, horizontal = true)
        if (blocks.any { it.x == b.x && it.y == b.y - 1 }) drawLink(px(x, y), CELL * u, horizontal = false)
    }
}

/** The outline of where [blocks] will land. */
private fun Stage.ghost(blocks: List<B>, dx: Float = 0f) {
    for (b in blocks) {
        val (x, y) = corner(b.x + dx, b.y.toFloat())
        drawGhost(b.color, px(x, y), CELL * u)
    }
}

/** White flash over [blocks] that fades as [k] goes from 0 to 1. */
private fun Stage.flash(blocks: List<B>, k: Float) {
    if (k <= 0f || k >= 1f) return
    for (b in blocks) {
        val (x, y) = corner(b.x.toFloat(), b.y.toFloat())
        box(x + CELL * 0.05f, y + CELL * 0.05f, CELL * 0.9f, CELL * 0.9f, Color.White.fade(0.6f * (1f - k)), round = CELL * 0.2f)
    }
}

private val ell = listOf(B(3, 0, BLUE), B(4, 0, BLUE), B(5, 0, RED), B(5, 1, RED))
private val ellTurned = listOf(B(4, 0, RED), B(5, 0, RED), B(4, 1, BLUE), B(4, 2, BLUE))

internal val cascadeTutorial = listOf(
    TutorialStep(
        "Move, turn and drop",
        "Drag left or right to move the falling piece. Tap to turn it. Swipe down to drop it straight away. The outline " +
            "shows where it will land.",
        seconds = 5.5f,
    ) { t ->
        well()
        piece(listOf(B(0, 0, GREEN), B(1, 0, GREEN), B(2, 0, YELLOW), B(3, 0, YELLOW)))
        // Pieces hop a whole column at a time.
        val dx = (ease(t, 0.6f, 1.5f) * 2f).roundToInt() - 1f
        val drop = part(t, 4f, 4.25f)
        val shape = if (t < 2.5f) ell else ellTurned
        if (drop < 1f) ghost(shape.map { B(it.x, it.y + if (dx < 0f) 1 else 0, it.color) }, dx)
        piece(shape, dx = dx, dy = mix(5f, 0f, drop * drop))
        when {
            t < 1.8f -> finger(mix(40f, 58f, ease(t, 0.6f, 1.5f)), 46f, down = t in 0.4f..1.6f)
            t < 3.4f -> finger(58f, 46f, down = t in 2.3f..2.7f)
            else -> finger(58f, mix(30f, 50f, ease(t, 3.8f, 4.1f)), down = t in 3.7f..4.2f)
        }
        val word = if (t < 1.8f) "Drag" else if (t < 3.4f) "Tap" else "Swipe"
        label(word, 11f, 30f, 5.5f, Color(0xFFFFD54F))
    },
    TutorialStep(
        "Fill a row",
        "Fill every space in a row and it clears. The colours don't matter.",
        seconds = 4f,
    ) { t ->
        well()
        val row = listOf(B(0, 0, GREEN), B(1, 0, GREEN), B(2, 0, YELLOW), B(3, 0, YELLOW), B(6, 0, BLUE), B(7, 0, GREEN))
        val drop = part(t, 0.6f, 1.1f)
        val gone = t > 1.7f
        if (!gone) {
            piece(row.take(4)); piece(row.drop(4))
            if (drop < 1f) ghost(ellTurned)
            piece(ellTurned, dy = mix(5f, 0f, drop * drop))
        } else {
            val fall = part(t, 2.2f, 2.4f)
            piece(listOf(B(4, 1, BLUE), B(4, 2, BLUE)), dy = -fall)
        }
        flash(row + B(4, 0, RED) + B(5, 0, RED), part(t, 1.4f, 2.2f))
    },
    TutorialStep(
        "Or match colours",
        "${CascadeState.GROUP_SIZE} or more touching blocks of one colour clear too. They can be any shape and come from " +
            "different pieces.",
        seconds = 4f,
    ) { t ->
        well()
        val low = listOf(B(2, 0, RED), B(3, 0, RED), B(4, 0, RED), B(5, 0, GREEN))
        val top = listOf(B(2, 1, RED), B(3, 1, RED), B(4, 1, RED), B(5, 1, YELLOW))
        val drop = part(t, 0.6f, 1.1f)
        if (t < 1.7f) {
            piece(low); if (drop < 1f) ghost(top)
            piece(top, dy = mix(5f, 0f, drop * drop))
        } else piece(listOf(B(5, 0, GREEN))).also { piece(listOf(B(5, 1, YELLOW))) }
        flash((low + top).filter { it.color == RED }, part(t, 1.4f, 2.2f))
        if (t > 1.7f) label("6 reds!", 50f, 14f, 7f, Color(0xFFFFD54F))
    },
    TutorialStep(
        "Pieces stay stuck together",
        "The white links show blocks that hold on to each other. After a clear, only pieces with nothing under them fall. " +
            "A piece that still rests on something stays up, even with a gap under part of it.",
        seconds = 4.5f,
    ) { t ->
        well()
        val post = listOf(B(1, 0, GREEN), B(1, 1, GREEN))
        val reds = listOf(B(5, 0, RED), B(6, 0, RED), B(7, 0, RED), B(5, 1, RED), B(6, 1, RED), B(7, 1, RED))
        val shelf = listOf(B(1, 2, BLUE), B(2, 2, BLUE), B(3, 2, YELLOW), B(4, 2, YELLOW))
        val loose = listOf(B(6, 2, BLUE), B(7, 2, BLUE))
        piece(post)
        if (t < 1.4f) piece(reds)
        flash(reds, part(t, 1.1f, 1.9f))
        piece(shelf)
        val fall = part(t, 1.9f, 2.3f)
        piece(loose, dy = -2f * fall * fall)
        if (t > 2.4f) {
            label("Stays", 39f, 23f, 5f, Color(0xFF80DEEA))
            label("Falls", 71f, 23f, 5f, Color(0xFFFFD54F))
        }
    },
    TutorialStep(
        "Chain reactions",
        "A falling piece can complete another row or colour group. Every step of a chain multiplies the points: x2, x3 " +
            "and so on. The run ends when a new piece has no room at the top.",
        seconds = 4.5f,
    ) { t ->
        well()
        val reds = listOf(B(2, 0, RED), B(3, 0, RED), B(4, 0, RED), B(2, 1, RED), B(3, 1, RED), B(4, 1, RED))
        val left = listOf(B(5, 0, BLUE), B(6, 0, BLUE), B(6, 1, BLUE), B(5, 1, BLUE))
        val top = listOf(B(3, 2, BLUE), B(4, 2, BLUE))
        val fall = part(t, 1.7f, 2.1f)
        if (t < 1.2f) piece(reds)
        if (t < 2.5f) { piece(left); piece(top, dy = -2f * fall * fall) }
        flash(reds, part(t, 0.9f, 1.7f))
        flash(left + B(3, 0, BLUE) + B(4, 0, BLUE), part(t, 2.2f, 3f))
        if (t > 2.5f) label("Chain x2!", 50f, 24f, 8f, Color(0xFFFFD54F))
    },
)
