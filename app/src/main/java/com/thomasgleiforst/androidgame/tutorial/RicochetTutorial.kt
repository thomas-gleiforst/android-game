package com.thomasgleiforst.androidgame.tutorial

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import com.thomasgleiforst.androidgame.ricochet.RicochetBack
import com.thomasgleiforst.androidgame.ricochet.RicochetField
import com.thomasgleiforst.androidgame.ricochet.RicochetState
import com.thomasgleiforst.androidgame.ricochet.RicochetState.Kind
import com.thomasgleiforst.androidgame.ricochet.drawAim
import com.thomasgleiforst.androidgame.ricochet.drawBall
import com.thomasgleiforst.androidgame.ricochet.drawBlast
import com.thomasgleiforst.androidgame.ricochet.drawBreak
import com.thomasgleiforst.androidgame.ricochet.drawBrick
import com.thomasgleiforst.androidgame.ricochet.drawLaser
import com.thomasgleiforst.androidgame.ricochet.drawPickup
import com.thomasgleiforst.androidgame.ricochet.heatColor

/** A cell in these pictures, and the floor the balls leave from. */
private const val CELL = 12f
private const val FLOOR = 56f
private const val R = CELL * RicochetState.RADIUS
private const val REST = FLOOR - R
private val Points = Color(0xFFFFF59D)
private val Green = Color(0xFF69F0AE)

private fun Stage.field() {
    backdrop(RicochetBack)
    box(4f, 3f, 92f, FLOOR - 3f, RicochetField)
}

/** A brick with its top left corner at [x], [y]. [full] is what a normal brick has in this picture. */
private fun Stage.brick(x: Float, y: Float, hp: Int, kind: Kind = Kind.BRICK, full: Int = 6) =
    drawBrick(measurer, kind, hp, hp / (2f * full), px(x, y), CELL * u)

private fun Stage.pickup(kind: Kind, x: Float, y: Float, t: Float, used: Boolean = false) = drawPickup(kind, px(x, y), CELL * u, t.toDouble(), used)

private fun Stage.ball(x: Float, y: Float) = drawBall(px(x, y), CELL * u)

private fun Stage.burst(x: Float, y: Float, points: Int, t: Float, hp: Int = 6) {
    val k = part(t, 0f, RicochetState.EFFECT_TIME)
    if (t < 0f || k >= 1f) return
    drawBreak(px(x, y), CELL * u, heatColor(hp / 12f), k)
    label("+$points", x, y - 5f * k, 5f, Points.fade(1f - k))
}

/** Where a ball is [far] units along [path], or null before it starts and after it ends. */
private fun along(path: List<Offset>, far: Float): Offset? {
    if (far < 0f) return null
    var left = far
    path.zipWithNext().forEach { (a, b) ->
        val length = (b - a).getDistance()
        if (left <= length) return a + (b - a) * (left / length)
        left -= length
    }
    return null
}

/** How far along [path] its corner number [corner] is. */
private fun lengthTo(path: List<Offset>, corner: Int) = path.take(corner + 1).zipWithNext().sumOf { (a, b) -> (b - a).getDistance().toDouble() }.toFloat()

private const val PACE = 65f
private const val GAP = 0.13f

/** When ball number [n], leaving after [start], reaches corner [corner] of [path]. */
private fun reaches(path: List<Offset>, corner: Int, n: Int, start: Float) = start + n * GAP + lengthTo(path, corner) / PACE

private fun Stage.stream(path: List<Offset>, count: Int, start: Float, t: Float) {
    for (n in 0 until count) along(path, (t - start - n * GAP) * PACE)?.let { ball(it.x, it.y) }
}

// Up into the underside of a brick, off its face, and back down.
private val bounce = listOf(Offset(50f, REST), Offset(72f, 21f + R), Offset(94.4f - R * 0.1f, REST))
// Past the extra ball, off a brick and down on the other side.
private val pathOver = listOf(Offset(26f, REST), Offset(50f, 21f + R), Offset(74f, REST))
// Up into a half brick's slope, across to the bomb, and back the same way.
private val angled = listOf(Offset(26f, REST), Offset(26f, 38.55f), Offset(68f - R, 38.55f), Offset(26f, 38.55f), Offset(26f, REST))
private val straight = listOf(Offset(50f, REST), Offset(50f, 33f + R), Offset(50f, REST))

internal val ricochetTutorial = listOf(
    TutorialStep(
        "Drag to aim, let go to launch",
        "Drag anywhere on the field. The dotted line shows where your balls will go and how they bounce first. Drag back " +
            "down to the balls to cancel.",
        seconds = 4f,
    ) { t ->
        field()
        val launch = 1.9f
        val hits = (0 until 3).count { t >= reaches(bounce, 1, it, launch) }
        brick(66f, 9f, 6 - hits); brick(54f, 9f, 6); brick(18f, 9f, 6)
        if (t < launch) {
            // The line ends where the finger points; the real aim settles on the brick.
            val x = mix(58f, 72f, ease(t, 0.5f, 1.3f))
            val hit = Offset(x, 21f + R)
            val out = hit + Offset(hit.x - 50f, REST - hit.y) * 0.55f
            if (t > 0.3f) drawAim(listOf(px(50f, REST), px(hit.x, hit.y), px(out.x, out.y)), CELL * u)
            ball(50f, REST)
            finger(mix(56f, 66f, ease(t, 0.5f, 1.3f)), 33f, down = t in 0.3f..1.8f)
        } else {
            if (t < launch + 2 * GAP) ball(50f, REST)
            stream(bounce, 3, launch, t)
        }
    },
    TutorialStep(
        "Break the bricks",
        "The number on a brick is how many hits it needs. Each brick you break in the same volley is worth more than the " +
            "last, up to ${RicochetState.MAX_STREAK} times as much.",
        seconds = 3.6f,
    ) { t ->
        field()
        val start = 0.4f
        val hits = (0 until 5).count { t >= reaches(straight, 1, it, start) }
        val broke = reaches(straight, 1, 2, start)
        brick(20f, 21f, 4, full = 4); brick(68f, 21f, 8, full = 4)
        if (hits < 3) brick(44f, 21f, 3 - hits, full = 4)
        burst(50f, 27f, 10, t - broke, hp = 3)
        stream(straight, 3, start, t)
        if (t < start + 2 * GAP) ball(50f, REST)
    },
    TutorialStep(
        "Don't let them reach you",
        "Bricks move down a row after every volley and a new row arrives. If a brick crosses the line above your balls the " +
            "run ends. New bricks get tougher each round.",
        seconds = 3.6f,
    ) { t ->
        field()
        val down = CELL * (ease(t, 0.8f, 1.1f) + ease(t, 2f, 2.3f))
        val near = t > 2.3f
        line(4.5f, 45f, 95.5f, 45f, if (near) Color(0xFFFF5252) else Color(0xFF39405A), if (near) 0.8f else 0.4f)
        brick(20f, 9f + down, 5); brick(56f, 9f + down, 4); brick(68f, 9f + down, 6)
        if (t > 1.1f) brick(32f, 9f + down - CELL, 7)
        if (t > 2.3f) brick(56f, 9f, 8)
        ball(50f, REST)
    },
    TutorialStep(
        "Pick up more balls",
        "Every row brings a green plus. Touch it with any ball to add one to every volley from then on. Your next shot " +
            "leaves from where the first ball lands.",
        seconds = 3.8f,
    ) { t ->
        field()
        val start = 0.4f
        val got = start + (lengthTo(pathOver, 1) / 2f - 5f) / PACE
        brick(44f, 9f, 6); brick(80f, 30f, 6)
        if (t < got) pickup(Kind.EXTRA_BALL, 38f, 38.5f, t)
        else label("+1 ball", 30f, 36f - 6f * part(t, got, got + 0.8f), 5f, Green.fade(1f - part(t, got, got + 0.9f)))
        stream(pathOver, 2, start, t)
        val home = reaches(pathOver, 2, 0, start)
        if (t < start + GAP) ball(26f, REST)
        if (t > home) ball(74f, REST)
        label(if (t > home + 0.5f) "x3" else "x2", if (t > home) 81f else 19f, REST - 1f, 4.5f)
    },
    TutorialStep(
        "Use the special bricks",
        "Half bricks bounce balls off at an angle. A brick with a burst on it is a bomb. Break it and it damages every " +
            "brick around it.",
        seconds = 3.8f,
    ) { t ->
        field()
        val start = 0.4f
        val boom = reaches(angled, 2, 2, start)
        val hits = (0 until 3).sumOf { n -> listOf(1, 3).count { t >= reaches(angled, it, n, start) } }
        brick(20f, 30f, 8 - hits, Kind.WEDGE_TL)
        if (t < boom) {
            brick(68f, 30f, 3 - (0 until 3).count { t >= reaches(angled, 2, it, start) }, Kind.BOMB)
            brick(68f, 18f, 3); brick(80f, 30f, 2); brick(80f, 18f, 3)
        }
        burst(74f, 36f, 10, t - boom); burst(74f, 24f, 20, t - boom); burst(86f, 24f, 30, t - boom); burst(86f, 36f, 40, t - boom)
        val k = part(t, boom, boom + RicochetState.EFFECT_TIME)
        if (t > boom && k < 1f) drawBlast(px(74f, 36f), CELL * u, k)
        stream(angled, 3, start, t)
    },
    TutorialStep(
        "Lasers and splitters",
        "Blue arrows fire a laser along the whole row or column each time a ball passes through. The splitter turns one " +
            "ball into two. Both go away after the volley.",
        seconds = 3.6f,
    ) { t ->
        field()
        val start = 0.4f
        val up = listOf(Offset(26f, REST), Offset(26f, -10f))
        val zaps = (0 until 3).map { start + it * GAP * 3 + (REST - 22f) / PACE }
        val hits = zaps.count { t >= it }
        listOf(44f to 7, 56f to 5, 80f to 6).forEach { (x, hp) -> brick(x, 9f, hp - hits) }
        for (n in 0 until 3) along(up, (t - start - n * GAP * 3) * PACE)?.let { if (it.y > 5f) ball(it.x, it.y) }
        pickup(Kind.LASER_ROW, 26f, 15f, t, used = hits > 0)
        zaps.lastOrNull { t >= it }?.let { drawLaser(px(4f, 15f), px(96f, 15f), CELL * u, part(t, it, it + RicochetState.EFFECT_TIME)) }
        pickup(Kind.SPLIT, 68f, 42f, t)
        val far = (t - 1.8f) * PACE
        if (far in 0f..(REST - 42f)) ball(68f, REST - far)
        else if (far > 0f && far < 32f) { val d = far - (REST - 42f); ball(68f - d * 0.5f, 42f - d * 0.86f); ball(68f + d * 0.5f, 42f - d * 0.86f) }
    },
)
