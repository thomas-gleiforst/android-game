package com.thomasgleiforst.androidgame.tutorial

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import com.thomasgleiforst.androidgame.lumen.LumenState
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private const val CELL = 13f
private const val TOP = 4f
private val Tile = Color(0xFF111726)
private val Beam = Color(0xFFFF5252)
private val Accent = Color(0xFFFFCA28)

private const val LEFT = 21f
private fun cx(col: Float) = LEFT + (col + 0.5f) * CELL
private fun cy(row: Float) = TOP + (row + 0.5f) * CELL

/** A 5 by 4 board with the laser to the left of [laserRow]. */
private fun Stage.board(laserRow: Int) {
    for (r in 0 until 4) for (c in 0 until 5) box(LEFT + c * CELL + 0.5f, TOP + r * CELL + 0.5f, CELL - 1f, CELL - 1f, Tile)
    box(cx(-1f) - 3.6f, cy(laserRow.toFloat()) - 3.6f, 7.2f, 7.2f, Color(0xFF37474F))
    disc(cx(-1f), cy(laserRow.toFloat()), 1.8f, Beam)
}

/** The beam through [points], given as column and row. */
private fun Stage.beam(vararg points: Pair<Float, Float>) {
    for ((width, color) in listOf(2.8f to Color(0x55FF5252), 1.2f to Beam, 0.5f to Color(0xFFFFCDD2))) {
        points.toList().zipWithNext { a, b -> line(cx(a.first), cy(a.second), cx(b.first), cy(b.second), color, width) }
    }
}

/** A mirror. [turn] 0 is /, 1 is \, and in between it's swinging round. */
private fun Stage.mirror(col: Int, row: Int, turn: Float, color: Color = Color(0xFFE0F7FA), dashed: Boolean = false) {
    val a = (-45f + 90f * turn) * PI.toFloat() / 180f
    val dx = cos(a) * 5f
    val dy = sin(a) * 5f
    val x = cx(col.toFloat())
    val y = cy(row.toFloat())
    if (dashed) for (i in 0 until 5) {
        val from = -1f + i * 0.42f
        line(x + dx * from, y + dy * from, x + dx * (from + 0.2f), y + dy * (from + 0.2f), color, 1f)
    } else line(x - dx, y - dy, x + dx, y + dy, color, 1.4f)
}

private fun Stage.crystal(col: Int, row: Int, lit: Boolean) {
    val c = px(cx(col.toFloat()), cy(row.toFloat()))
    val r = 3.8f * u
    val gem = Path().apply { moveTo(c.x, c.y - r); lineTo(c.x + r * 0.75f, c.y); lineTo(c.x, c.y + r); lineTo(c.x - r * 0.75f, c.y); close() }
    if (lit) disc(cx(col.toFloat()), cy(row.toFloat()), 5.8f, Color(0x55FFF59D))
    drawPath(gem, if (lit) Color(0xFFFFF176) else Color(0xFF2B6F78))
}

private fun Stage.mine(col: Int, row: Int, lit: Boolean = false) {
    val x = cx(col.toFloat())
    val y = cy(row.toFloat())
    val color = if (lit) Color(0xFFFF1744) else Color(0xFF8E3434)
    for (k in 0 until 8) line(x, y, x + 4.4f * cos(k * PI.toFloat() / 4f), y + 4.4f * sin(k * PI.toFloat() / 4f), color, 0.8f)
    disc(x, y, 2.9f, color)
    disc(x, y, 1f, Tile)
}

private fun Stage.wall(col: Int, row: Int) = box(LEFT + col * CELL + 1f, TOP + row * CELL + 1f, CELL - 2f, CELL - 2f, Color(0xFF455A64))

internal val lumenTutorial = listOf(
    TutorialStep(
        "Tap a mirror to turn it",
        "The laser shines in from the edge and bounces off mirrors. Tap a mirror to flip it between / and \\ and send " +
            "the beam the other way.",
        seconds = 3.5f,
    ) { t ->
        board(1)
        val k = ease(t, 1.2f, 1.5f)
        if (k < 0.5f) beam(-1f to 1f, 2f to 1f, 2f to -0.5f) else beam(-1f to 1f, 2f to 1f, 2f to 3f)
        mirror(2, 1, k)
        crystal(2, 3, lit = k >= 0.5f)
        finger(cx(2f) + 3f, cy(1f) + 3f, down = t in 1f..1.4f)
    },
    TutorialStep(
        "Light every crystal",
        "A board is solved when the beam passes through every crystal at once. It carries on through crystals, so one beam " +
            "can light several.",
        seconds = 4.5f,
    ) { t ->
        board(0)
        val a = ease(t, 0.9f, 1.2f)
        val b = ease(t, 2.2f, 2.5f)
        when {
            a < 0.5f -> beam(-1f to 0f, 1f to 0f, 1f to -0.5f)
            b < 0.5f -> beam(-1f to 0f, 1f to 0f, 1f to 3f, -0.5f to 3f)
            else -> beam(-1f to 0f, 1f to 0f, 1f to 3f, 4.5f to 3f)
        }
        mirror(1, 0, a); mirror(1, 3, b)
        crystal(1, 1, lit = a >= 0.5f)
        crystal(3, 3, lit = b >= 0.5f)
        if (t < 1.6f) finger(cx(1f) + 3f, cy(0f) + 3f, down = t in 0.7f..1.1f)
        else if (t < 3f) finger(cx(1f) + 3f, cy(3f) + 3f, down = t in 2f..2.4f)
        else label("Solved!", cx(3f), cy(1f), 7f, Accent)
    },
    TutorialStep(
        "Keep off the mines",
        "Later boards add walls that stop the beam and mines that must stay dark. If the beam touches a mine, the board " +
            "isn't solved, even with every crystal lit.",
        seconds = 4f,
    ) { t ->
        board(1)
        val k = ease(t, 1.8f, 2.1f)
        val safe = k >= 0.5f
        // Both ways round reach the crystal, but only one misses the mine.
        wall(3, 2)
        if (safe) beam(-1f to 1f, 1f to 1f, 1f to 3f, 4.5f to 3f) else beam(-1f to 1f, 1f to 1f, 1f to 0f, 4f to 0f, 4f to 3.5f)
        mirror(1, 1, k); mirror(1, 0, 0f); mirror(1, 3, 1f); mirror(4, 0, 1f)
        mine(3, 0, lit = !safe)
        crystal(4, 3, lit = true)
        if (t < 2.4f) finger(cx(1f) + 3f, cy(1f) + 3f, down = t in 1.6f..2f)
    },
    TutorialStep(
        "Splitters and bolts",
        "A dashed mirror splits the beam: part goes straight on and part bounces off. Mirrors in a grey frame are bolted " +
            "down and can't be turned.",
        seconds = 4f,
    ) { t ->
        board(1)
        val glow = 0.7f + 0.3f * sin(t * 2f * PI.toFloat() / 4f * 3f)
        beam(-1f to 1f, 4f to 1f, 4f to 3f); beam(2f to 1f, 2f to 3.5f)
        mirror(2, 1, 1f, Color(0xFF80DEEA), dashed = true)
        mirror(4, 1, 1f, Color(0xFF90A4AE))
        box(LEFT + 4 * CELL + 0.9f, TOP + CELL + 0.9f, CELL - 1.8f, CELL - 1.8f, Color(0xFF90A4AE).fade(glow), outline = 0.6f)
        crystal(2, 3, true); crystal(4, 3, true); crystal(3, 1, true)
    },
    TutorialStep(
        "Beat the clock",
        "The clock starts on your first tap. Solving a board adds time, and solving it in par, the fewest possible turns, " +
            "scores double. Skipping costs ${LumenState.SKIP_COST.toInt()} seconds. For no clock at all, pick Zen before your first tap.",
        seconds = 4f,
    ) { t ->
        val solved = t > 2f
        val time = if (solved) 38 else 30 - (t * 2f).toInt()
        val left = (if (solved) 0.75f else 0.6f - 0.1f * t / 2f)
        disc(28f, 28f, 16f, Color(0xFF263238), outline = 3f)
        drawArc(
            if (solved) Color(0xFF69F0AE) else Accent, -90f, 360f * left, useCenter = false,
            topLeft = px(12f, 12f), size = androidx.compose.ui.geometry.Size(32f * u, 32f * u),
            style = androidx.compose.ui.graphics.drawscope.Stroke(3f * u),
        )
        label("$time", 28f, 28f, 11f)
        label("Turns ${if (solved) 2 else if (t > 1f) 1 else 0}", 70f, 18f, 6.5f)
        label("Par 2", 70f, 28f, 6.5f, Color(0xFFB0BEC5))
        if (solved) label("In par: points x2", 68f, 42f, 5.5f, Accent)
    },
)
