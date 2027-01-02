package com.thomasgleiforst.androidgame.tutorial

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import com.thomasgleiforst.androidgame.shortcut.Angry
import com.thomasgleiforst.androidgame.shortcut.Meadow
import com.thomasgleiforst.androidgame.shortcut.ShortcutState
import com.thomasgleiforst.androidgame.shortcut.drawCar
import com.thomasgleiforst.androidgame.shortcut.drawCross
import com.thomasgleiforst.androidgame.shortcut.drawHeart
import com.thomasgleiforst.androidgame.shortcut.drawHome
import com.thomasgleiforst.androidgame.shortcut.drawPlace
import com.thomasgleiforst.androidgame.shortcut.drawRoad
import com.thomasgleiforst.androidgame.shortcut.drawRoadEdge
import com.thomasgleiforst.androidgame.shortcut.drawRoundabout
import com.thomasgleiforst.androidgame.shortcut.drawTrack
import com.thomasgleiforst.androidgame.shortcut.drawTrees
import kotlin.math.ceil

/** A square in these pictures, in stage units, and how far cars keep to the right of the middle. */
private const val CELL = 15f
private const val LANE = 2f

private fun Stage.road(vararg points: Pair<Float, Float>, bridge: Boolean = false) = roads(listOf(points.toList()), bridge)

/** Roads that join up where they meet. */
private fun Stage.roads(paths: List<List<Pair<Float, Float>>>, bridge: Boolean = false) {
    val links = paths.flatMap { path -> path.map { px(it.first, it.second) }.zipWithNext() }
    for ((a, b) in links) drawRoadEdge(a, b, CELL * u, bridge)
    for ((a, b) in links) drawRoad(a, b, CELL * u)
}

private fun Stage.home(x: Float, y: Float, color: Int) = drawHome(px(x, y), CELL * u, color)
private fun Stage.place(x: Float, y: Float, color: Int) = drawPlace(px(x, y), CELL * u, color)

private fun Stage.car(x: Float, y: Float, color: Int, dx: Float = 1f, dy: Float = 0f, temper: Float = 1f, left: Float = 9f, t: Float = 0f) =
    drawCar(px(x, y), Offset(dx, dy), CELL * u, color, temper, left, t)

/** A car going back to the start of [x1]..[x2] each time it arrives; [k] is how far it has got. */
private fun Stage.across(x1: Float, x2: Float, y: Float, color: Int, k: Float) = car(mix(x1, x2, k % 1f), y + LANE, color)

internal val shortcutTutorial = listOf(
    TutorialStep(
        "Drivers find their own way",
        "Cars leave home for the nearest place of their colour. Without a road they cut across the grass. That's slow, and it " +
            "wears a track that shows you where they want to go.",
        seconds = 6f,
    ) { t ->
        backdrop(Meadow)
        val worn = part(t, 0f, 5f)
        for (i in 0 until 4) drawTrack(px(20f + i * CELL, 30f), px(20f + (i + 1) * CELL, 30f), CELL * u, (worn * 1.6f - i * 0.15f).coerceIn(0f, 1f))
        for (i in 0..2) { val k = part(t, i * 1.4f, i * 1.4f + 3.2f); if (k > 0f && k < 1f) across(20f, 80f, 30f, 0, k) }
        home(20f, 30f, 0); place(80f, 30f, 0)
    },
    TutorialStep(
        "Drag to pave a road",
        "Roads are four times as fast as grass. Every square you pave uses asphalt. Arriving in a good mood is worth " +
            "2 points, and 1 if the trip took too long.",
        seconds = 5f,
    ) { t ->
        backdrop(Meadow)
        for (i in 0 until 4) drawTrack(px(20f + i * CELL, 30f), px(20f + (i + 1) * CELL, 30f), CELL * u, 1f)
        val drawn = ease(t, 0.5f, 2f) * 4f
        roads(listOf((0..drawn.toInt()).map { 20f + it * CELL to 30f }))
        if (t > 2.4f) for (i in 0..3) { val k = (t - 2.4f - i * 0.45f) / 0.9f; if (k > 0f && k < 1f) across(20f, 80f, 30f, 0, k) }
        home(20f, 30f, 0); place(80f, 30f, 0)
        if (t > 3.3f) label("+2", 80f, 30f - 10f - 6f * part(t, 3.3f, 4.5f), 6f, Color.White.fade(1f - part(t, 3.6f, 4.5f)))
        if (t < 2.3f) finger(20f + drawn * CELL, 31f, down = t > 0.4f && t < 2.1f)
    },
    TutorialStep(
        "Let them show you the way",
        "A square that's worn into a track costs ${ShortcutState.WORN_PRICE} asphalt. Fresh grass costs ${ShortcutState.GRASS_PRICE}. " +
            "You can also build through woods for ${ShortcutState.WOODS_PRICE} or over water for ${ShortcutState.WATER_PRICE}. Cars can't cross those on their own.",
        seconds = 4f,
    ) { t ->
        backdrop(Meadow)
        val columns = listOf("Track" to ShortcutState.WORN_PRICE, "Grass" to ShortcutState.GRASS_PRICE, "Woods" to ShortcutState.WOODS_PRICE, "Water" to ShortcutState.WATER_PRICE)
        val paved = t > 2f
        columns.forEachIndexed { i, (name, price) ->
            val x = 14f + i * 24f
            if (i == 3) box(x - 9f, 19f, 18f, 18f, Color(0xFF2F6C93), round = 4f)
            if (i == 0) drawTrack(px(x - 7.5f, 28f), px(x + 7.5f, 28f), CELL * u, 1f)
            if (i == 2) drawTrees(px(x, 28f), CELL * 1.3f * u, cleared = paved)
            if (paved) road(x - 6f to 28f, x + 6f to 28f, bridge = i == 3)
            label(name, x, 12f, 5.5f)
            label("$price", x, 47f, 9f, if (i == 0) Color(0xFFDCE775) else Color.White)
        }
    },
    TutorialStep(
        "Watch their temper",
        "A ring around a car runs down with the driver's patience. When it's gone they give up and you lose a heart. " +
            "The game ends when all ${ShortcutState.HEARTS} are gone. A day when nobody gives up earns one back.",
        seconds = 5f,
    ) { t ->
        backdrop(Meadow)
        val x = mix(16f, 62f, part(t, 0f, 3.6f))
        val left = 9f - t * 2.5f
        home(16f, 36f, 1); place(86f, 36f, 1)
        if (left > 0f) car(x, 36f, 1, temper = left / 12f, left = left, t = t)
        else {
            val k = part(t, 3.6f, 4.8f)
            disc(x, 36f, 4f + 12f * k, Angry.fade(0.5f * (1f - k)))
            drawCross(px(x, 36f), 3.3f * u, Color.White.fade(1f - k * k))
            label("Gave up!", x, 26f - 5f * k, 6f, Angry.fade(1f - k * k))
        }
        for (i in 0 until ShortcutState.HEARTS) {
            drawHeart(px(34f + i * 8f, 9f), 2.9f * u, if (i == ShortcutState.HEARTS - 1 && left <= 0f) Color(0xFF37424A) else Color(0xFFEF5350))
        }
    },
    TutorialStep(
        "Junctions slow traffic down",
        "Where three or more roads meet, cars go through one at a time. Give busy colours their own roads, or tap " +
            "Roundabout and then the junction to keep everyone rolling.",
        seconds = 5f,
    ) { t ->
        backdrop(Meadow)
        for ((cx, round) in listOf(26f to false, 74f to true)) {
            roads(listOf(listOf(cx - 20f to 30f, cx to 30f, cx + 20f to 30f), listOf(cx to 52f, cx to 30f)))
            if (round) drawRoundabout(px(cx, 30f), CELL * u)
            for (i in 0 until 9) {
                // At the junction one car gets through each second, at the roundabout they don't wait.
                val pass = if (round) i * 0.5f else i * 1f
                val fromSide = i % 2 == 0
                val queue = if (round) 0f else (pass - t).coerceAtLeast(0f).let { ceil(it) - 1f }.coerceAtLeast(0f)
                val waiting = t < pass
                val out = (t - pass) * 20f
                if (out > 18f) continue
                val back = if (round) (pass - t) * 20f else 6f + (queue / 2f).toInt() * 6.5f
                if (waiting && back > 19f) continue
                when {
                    !waiting -> car(cx + out, 30f + LANE, if (fromSide) 2 else 3)
                    fromSide -> car(cx - back, 30f + LANE, 2)
                    else -> car(cx + LANE, 30f + back, 3, dx = 0f, dy = -1f)
                }
            }
        }
        label("Junction", 26f, 11f, 5.5f); label("Roundabout", 74f, 11f, 5.5f)
    },
    TutorialStep(
        "The town keeps growing",
        "Each day brings more asphalt and an extra you pick, but also more cars and shorter tempers. Erase old roads to get " +
            "all their asphalt back. Press Stop to plan while the traffic waits.",
        seconds = 5f,
    ) { t ->
        backdrop(Meadow)
        val moved = t > 2.5f
        if (!moved) road(18f to 16f, 34f to 16f, 50f to 16f, 82f to 16f)
        if (t > 3f) road(18f to 16f, 34f to 30f, 50f to 44f)
        if (t > 3.4f) { val k = (t - 3.4f) / 1.2f; if (k < 1f) car(mix(18f, 50f, k) - 1.4f, mix(16f, 44f, k) + 1.4f, 4, dx = 32f, dy = 28f) }
        home(18f, 16f, 4); place(82f, 16f, 4)
        if (t > 0.8f) drawPlace(px(50f, 46f), CELL * u * (0.6f + 0.4f * ease(t, 0.8f, 1.1f)), 4)
        if (t in 1.5f..2.9f) finger(mix(30f, 70f, ease(t, 1.7f, 2.5f)), 17f, down = t in 1.7f..2.5f)
        if (moved) label("+6 asphalt", 62f, 15f, 5.5f, Color.White.fade(1f - part(t, 3.4f, 4.4f)))
    },
)
