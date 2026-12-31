package com.thomasgleiforst.androidgame.tutorial

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import com.thomasgleiforst.androidgame.lumen.LumenState
import com.thomasgleiforst.androidgame.lumen.beamPulse
import com.thomasgleiforst.androidgame.lumen.drawBeam
import com.thomasgleiforst.androidgame.lumen.drawCell
import com.thomasgleiforst.androidgame.lumen.drawCrystal
import com.thomasgleiforst.androidgame.lumen.drawFlare
import com.thomasgleiforst.androidgame.lumen.drawLaser
import com.thomasgleiforst.androidgame.lumen.drawMine
import com.thomasgleiforst.androidgame.lumen.drawMirror
import com.thomasgleiforst.androidgame.lumen.drawWall

private const val CELL = 13f
private const val TOP = 4f
private const val LEFT = 21f
private val Back = Color(0xFF0E1220)
private val Accent = Color(0xFFFFCA28)
private val Shout = Color(0xFFFFF59D)

private fun cx(col: Float) = LEFT + (col + 0.5f) * CELL
private fun cy(row: Float) = TOP + (row + 0.5f) * CELL
private fun Stage.at(col: Int, row: Int) = px(cx(col.toFloat()), cy(row.toFloat()))

/** A 5 by 4 board. The piece at [bolted], if any, can't be turned. */
private fun Stage.board(bolted: Pair<Int, Int>? = null) {
    backdrop(Back)
    for (r in 0 until 4) for (c in 0 until 5) drawCell(at(c, r), CELL * u, fixed = bolted == c to r)
}

/** Beams through each run of points, given as column and row, and the laser they start from. */
private fun Stage.beam(t: Float, vararg runs: List<Pair<Float, Float>>) {
    val path = Path()
    for (run in runs) run.forEachIndexed { i, (c, r) ->
        val p = px(cx(c), cy(r))
        if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
    }
    drawBeam(path, CELL * u, beamPulse(t.toDouble()))
    drawLaser(px(cx(runs[0][0].first), cy(runs[0][0].second)), CELL * u)
}

/** A mirror. [turn] 0 is /, 1 is \\, and in between it's swinging round. */
private fun Stage.mirror(col: Int, row: Int, turn: Float, splitter: Boolean = false, bolted: Boolean = false) =
    drawMirror(at(col, row), CELL * u, -45f + 90f * turn, splitter, bolted)

private fun Stage.crystal(t: Float, col: Int, row: Int, lit: Boolean) = drawCrystal(at(col, row), CELL * u, lit, beamPulse(t.toDouble()))

/** The rings that spread from [crystals] when a board is solved, [since] seconds ago. */
private fun Stage.solved(since: Float, vararg crystals: Pair<Int, Int>) {
    val k = since / LumenState.SOLVE_PAUSE
    if (k in 0f..1f) for ((c, r) in crystals) drawFlare(at(c, r), CELL * u, k)
}

/** Boards work the same in both versions. */
private val boardSteps = listOf(
    TutorialStep(
        "Tap a mirror to turn it",
        "The laser shines in from the edge and bounces off mirrors. Tap a mirror to flip it between / and \\ and send " +
            "the beam the other way.",
        seconds = 3.5f,
    ) { t ->
        board()
        val k = ease(t, 1.2f, 1.5f)
        if (k < 0.5f) beam(t, listOf(-1f to 1f, 2f to 1f, 2f to -0.5f)) else beam(t, listOf(-1f to 1f, 2f to 1f, 2f to 3.5f))
        mirror(2, 1, k)
        crystal(t, 2, 3, lit = k >= 0.5f)
        solved(t - 1.4f, 2 to 3)
        finger(cx(2f) + 3f, cy(1f) + 3f, down = t in 1f..1.4f)
    },
    TutorialStep(
        "Light every crystal",
        "A board is solved when the beam passes through every crystal at once. It carries on through crystals, so one beam " +
            "can light several.",
        seconds = 4.5f,
    ) { t ->
        board()
        val a = ease(t, 0.9f, 1.2f)
        val b = ease(t, 2.2f, 2.5f)
        when {
            a < 0.5f -> beam(t, listOf(-1f to 0f, 1f to 0f, 1f to -0.5f))
            b < 0.5f -> beam(t, listOf(-1f to 0f, 1f to 0f, 1f to 3f, -0.5f to 3f))
            else -> beam(t, listOf(-1f to 0f, 1f to 0f, 1f to 3f, 4.5f to 3f))
        }
        mirror(1, 0, a); mirror(1, 3, b)
        crystal(t, 1, 1, lit = a >= 0.5f)
        crystal(t, 3, 3, lit = b >= 0.5f)
        solved(t - 2.4f, 1 to 1, 3 to 3)
        if (t < 1.6f) finger(cx(1f) + 3f, cy(0f) + 3f, down = t in 0.7f..1.1f)
        else if (t < 3f) finger(cx(1f) + 3f, cy(3f) + 3f, down = t in 2f..2.4f)
        else label("Solved!", cx(3f), cy(1f), 7f, Shout)
    },
    TutorialStep(
        "Keep off the mines",
        "Later boards add walls that stop the beam and mines that must stay dark. If the beam touches a mine, the board " +
            "isn't solved even when every crystal is lit.",
        seconds = 4f,
    ) { t ->
        board()
        val k = ease(t, 1.8f, 2.1f)
        val safe = k >= 0.5f
        // Both ways round reach the crystal, but only one misses the mine.
        if (safe) beam(t, listOf(-1f to 1f, 1f to 1f, 1f to 3f, 4.5f to 3f))
        else beam(t, listOf(-1f to 1f, 1f to 1f, 1f to 0f, 4f to 0f, 4f to 3.5f))
        drawWall(at(3, 2), CELL * u)
        mirror(1, 1, k); mirror(1, 0, 0f); mirror(1, 3, 1f); mirror(4, 0, 1f)
        drawMine(at(3, 0), CELL * u, lit = !safe, time = t.toDouble())
        crystal(t, 4, 3, lit = true)
        solved(t - 2f, 4 to 3)
        if (t < 2.4f) finger(cx(1f) + 3f, cy(1f) + 3f, down = t in 1.6f..2f)
    },
    TutorialStep(
        "Splitters and bolts",
        "A dashed mirror splits the beam: part goes straight on and part bounces off. Mirrors in a grey frame are bolted " +
            "down and can't be turned.",
        seconds = 4f,
    ) { t ->
        board(bolted = 4 to 1)
        beam(t, listOf(-1f to 1f, 4f to 1f, 4f to 3.5f), listOf(2f to 1f, 2f to 3.5f))
        mirror(2, 1, 1f, splitter = true)
        mirror(4, 1, 1f, bolted = true)
        crystal(t, 2, 3, true); crystal(t, 4, 3, true); crystal(t, 3, 1, true)
    },
)

internal val lumenTutorial = boardSteps + listOf(
    TutorialStep(
        "Beat the clock",
        "The clock starts on your first tap. Solving a board adds time. Par is the fewest moves it can take, and solving in par " +
            "scores double. Skipping costs ${LumenState.SKIP_COST.toInt()} seconds.",
        seconds = 4f,
    ) { t ->
        backdrop(Back)
        val solved = t > 2f
        val points = LumenState.points(1, true)
        val bonus = LumenState.timeBonus(2, true).toInt()
        val time = 31f - t + if (solved) bonus.toFloat() else 0f
        label(if (solved) "$points" else "0", 14f, 12f, 11f, fromLeft = true)
        label("${time.toInt()}s", 58f, 12f, 10f, Accent, fromLeft = true)
        // The clock is a bar that's full at a minute.
        box(10f, 24f, 80f, 2.4f, Color(0xFF263238), round = 1.2f)
        box(10f, 24f, 80f * time / 60f, 2.4f, Accent, round = 1.2f)
        if (solved) label("Perfect! +$points  +${bonus}s", 50f, 41f, 8f, Shout)
        else label("Moves ${if (t > 1f) 1 else 0}   Par 2", 50f, 41f, 6f, Color(0xFFCFD8DC))
    },
)

internal val lumenZenTutorial = boardSteps + listOf(
    TutorialStep(
        "Take your time",
        "There's no clock and no end, and you can skip any board for free. Every board you solve adds to a total that never goes down.",
        seconds = 4f,
    ) { t ->
        backdrop(Back)
        val solved = t > 1.6f
        label(if (solved) "8" else "7", 14f, 14f, 13f, fromLeft = true)
        label("Solved this run", 14f, 25f, 4.4f, Color(0xFFB0BEC5), fromLeft = true)
        label(if (solved) "43" else "42", 58f, 14f, 13f, Accent, fromLeft = true)
        label("Solved ever", 58f, 25f, 4.4f, Color(0xFFB0BEC5), fromLeft = true)
        if (solved) label("Solved!", 50f, 43f, 9f, Shout)
    },
)
