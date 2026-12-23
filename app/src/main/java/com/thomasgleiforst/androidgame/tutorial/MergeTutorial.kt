package com.thomasgleiforst.androidgame.tutorial

import androidx.compose.ui.graphics.Color
import com.thomasgleiforst.androidgame.merge.drawGlow
import com.thomasgleiforst.androidgame.merge.drawTile
import kotlin.math.PI
import kotlin.math.sin

private const val CELL = 9f
private const val LEFT = 27.5f
private const val FLOOR = 56f
private val Slot = Color(0xFF1C2329)
private val Points = Color(0xFFFFF59D)

private fun colX(col: Int) = LEFT + col * CELL
private fun rowY(row: Float) = FLOOR - (row + 1) * CELL

private fun Stage.well(rows: Int = 4) {
    backdrop(Color(0xFF101418))
    for (c in 0 until 5) box(colX(c) + CELL * 0.04f, rowY(rows - 1f), CELL * 0.92f, rows * CELL, Slot, round = CELL * 0.12f)
}

private fun Stage.tile(value: Int, col: Float, row: Float, scale: Float = 1f) =
    drawTile(measurer, value, px(LEFT + col * CELL, rowY(row)), CELL * u, scale)

/** The outline the game puts round tiles that are about to join. */
private fun Stage.glow(col: Float, row: Float, alpha: Float = 1f) = drawGlow(px(LEFT + col * CELL, rowY(row)), CELL * u, alpha)

/** A tile made by a merge [since] seconds ago, swelling and showing the points it scored. */
private fun Stage.merged(value: Int, col: Float, since: Float) {
    val k = part(since, 0f, 0.6f)
    tile(value, col, 0f, 1f + 0.22f * sin(PI.toFloat() * part(since, 0f, 0.35f)))
    if (k < 1f) label("+$value", LEFT + (col + 0.5f) * CELL, rowY(0f) - 1f - CELL * 0.5f * k, CELL * 0.45f, Points.fade(1f - 0.6f * k))
}

internal val mergeTutorial = listOf(
    TutorialStep(
        "Tap a column to drop",
        "The tile at the top is the one you drop next. Tap a column and it falls to the lowest free space.",
        seconds = 3.5f,
    ) { t ->
        well()
        tile(8, 0f, 0f); tile(2, 1f, 0f); tile(16, 4f, 0f)
        val fall = part(t, 1.2f, 1.6f)
        tile(4, mix(2f, 3f, ease(t, 1f, 1.2f)), mix(4.6f, 0f, fall * fall))
        finger(colX(3) + 5f, 40f, down = t in 0.9f..1.3f)
    },
    TutorialStep(
        "Match numbers to merge",
        "When a tile touches another with the same number, they join and double. Above, below and beside all count.",
        seconds = 3.5f,
    ) { t ->
        well()
        tile(8, 0f, 0f); tile(2, 4f, 0f)
        val fall = part(t, 0.6f, 1f)
        val join = ease(t, 1.3f, 1.7f)
        if (join < 1f) {
            if (fall >= 1f) { glow(2f, 0f); glow(mix(1f, 2f, join), 0f, 1f - join) }
            tile(4, mix(1f, 2f, join), 0f, 1f - 0.25f * join)
            tile(4, 2f, mix(4.6f, 0f, fall * fall))
        } else {
            merged(8, 2f, t - 1.7f)
            label("4 + 4 = 8", 50f, 12f, 6f, Color(0xFFFFE082))
        }
    },
    TutorialStep(
        "Join several at once",
        "A tile doubles once for every match it touches, so landing between two equal tiles is worth far more than two " +
            "separate merges.",
        seconds = 3.5f,
    ) { t ->
        well()
        val fall = part(t, 0.6f, 1f)
        val join = ease(t, 1.3f, 1.8f)
        if (join < 1f) {
            if (fall >= 1f) { glow(2f, 0f); glow(mix(1f, 2f, join), 0f, 1f - join); glow(mix(3f, 2f, join), 0f, 1f - join) }
            tile(4, mix(1f, 2f, join), 0f, 1f - 0.25f * join); tile(4, mix(3f, 2f, join), 0f, 1f - 0.25f * join)
            tile(4, 2f, mix(4.6f, 0f, fall * fall))
        } else {
            merged(16, 2f, t - 1.8f)
            label("Three 4s make 16", 50f, 12f, 6f, Color(0xFFFFE082))
        }
    },
    TutorialStep(
        "Set off chains",
        "A merged tile can match its new neighbours and merge again. Keep big numbers next to each other so one drop " +
            "sets off a chain. Each merge scores the number it makes.",
        seconds = 4.5f,
    ) { t ->
        well()
        val fall = part(t, 0.5f, 0.9f)
        val a = ease(t, 1.2f, 1.6f)
        val b = ease(t, 2f, 2.4f)
        val c = ease(t, 2.8f, 3.2f)
        if (c < 1f) tile(8, mix(3f, 2f, c), 0f)
        if (b < 1f) tile(4, mix(1f, 2f, b), 0f)
        when {
            a < 1f -> { tile(2, 2f, mix(0f, 0f, a)); tile(2, 2f, mix(mix(4.6f, 1f, fall * fall), 0f, a)) }
            b < 1f -> merged(4, 2f, t - 1.6f)
            c < 1f -> merged(8, 2f, t - 2.4f)
            else -> { merged(16, 2f, t - 3.2f); label("Chain x3!", 50f, 12f, 7f, Color(0xFFFFE082)) }
        }
    },
    TutorialStep(
        "Don't fill the board",
        "The game ends when every column is full to the top. Keep one column low so you always have somewhere to put " +
            "an awkward tile.",
        seconds = 3.5f,
    ) { t ->
        well()
        val rows = listOf(listOf(8, 2, 16, 4), listOf(32, 4, 2, 8), listOf(16, 8, 4, 2), listOf(4, 64, 8, 16), listOf(2, 16))
        rows.forEachIndexed { c, column -> column.forEachIndexed { r, v -> tile(v, c.toFloat(), r.toFloat()) } }
        val glow = 0.4f + 0.6f * kotlin.math.abs(1f - (t % 1.75f) / 0.875f)
        box(colX(4) + 0.4f, rowY(3f), CELL - 0.8f, 2 * CELL, Color(0xFF80DEEA).fade(glow), round = CELL * 0.12f, outline = 0.8f)
        label("Still room here", 50f, 12f, 5.5f, Color(0xFF80DEEA))
    },
)
