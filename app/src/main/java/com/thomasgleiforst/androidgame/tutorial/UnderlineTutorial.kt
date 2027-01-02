package com.thomasgleiforst.androidgame.tutorial

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import com.thomasgleiforst.androidgame.underline.UnderlineBack
import com.thomasgleiforst.androidgame.underline.UnderlineGround
import com.thomasgleiforst.androidgame.underline.UnderlineState
import com.thomasgleiforst.androidgame.underline.UnderlineState.Kind
import com.thomasgleiforst.androidgame.underline.along
import com.thomasgleiforst.androidgame.underline.drawCrowd
import com.thomasgleiforst.androidgame.underline.drawKind
import com.thomasgleiforst.androidgame.underline.drawRiver
import com.thomasgleiforst.androidgame.underline.drawStation
import com.thomasgleiforst.androidgame.underline.drawTrack
import com.thomasgleiforst.androidgame.underline.drawTrain
import com.thomasgleiforst.androidgame.underline.kindColor
import com.thomasgleiforst.androidgame.underline.lineColors

private const val CELL = 15f
private val Red = lineColors[0]
private val Blue = lineColors[1]
private val Boost = Color(0xFFFFF176)
private val HomeK = Kind.HOME.ordinal
private val OfficeK = Kind.OFFICE.ordinal
private val ShopK = Kind.SHOP.ordinal
private val ParkK = Kind.PARK.ordinal

private fun Stage.ground() {
    backdrop(UnderlineBack)
    box(3f, 3f, 94f, 54f, UnderlineGround, 3f)
}

private fun Stage.station(kind: Kind, p: Offset, people: List<Int> = emptyList(), ring: Color? = null) {
    drawStation(kind, px(p.x, p.y), CELL * u, ring)
    drawCrowd(people, px(p.x, p.y), CELL * u)
}

private fun Stage.track(color: Color, points: List<Offset>) = drawTrack(points.map { px(it.x, it.y) }, color, CELL * u, 0.18f)

/** A train [far] units along [points]. */
private fun Stage.train(color: Color, points: List<Offset>, far: Float, riders: List<Int>, glow: Boolean = false) {
    val (at, dir) = along(points, far)
    drawTrain(color, px(at.x, at.y), dir, riders, UnderlineState.START_SEATS, CELL * u, glow)
}

private val left = Offset(18f, 20f)
private val bend = Offset(34f, 36f)
private val middle = Offset(50f, 36f)
private val right = Offset(82f, 36f)
private val top = Offset(82f, 16f)
private val stretch = listOf(left, bend, middle, right)

internal val underlineTutorial = listOf(
    TutorialStep(
        "See who travels tomorrow",
        "The small shapes under a station are people. Each one wants to reach any station with the same shape. At night you " +
            "see everyone who will travel the next day.",
        seconds = 4f,
    ) { t ->
        ground()
        station(Kind.HOME, Offset(20f, 20f), listOf(OfficeK, OfficeK, OfficeK, ShopK))
        station(Kind.OFFICE, Offset(50f, 38f), listOf(HomeK, HomeK))
        station(Kind.SHOP, Offset(80f, 20f), listOf(HomeK, ParkK))
        station(Kind.PARK, Offset(18f, 45f))
        // One person from the first home sets off to the office.
        val k = ease(t, 0.8f, 2.4f)
        if (k > 0f && t < 3.4f) {
            if (k < 1f) drawKind(Kind.OFFICE, px(mix(15f, 50f, k), mix(28f, 38f, k)), 2.6f * u, kindColor(Kind.OFFICE))
            if (k >= 1f) disc(50f, 38f, 8.5f, Color.White.fade(1f - part(t, 2.4f, 3.4f)), outline = 0.8f)
        }
    },
    TutorialStep(
        "Drag to lay track",
        "Drag from station to station. Pull from a ringed end to go further, or tap a station to add it or take it off. " +
            "Moving track is free at night, so try things out.",
        seconds = 4.4f,
    ) { t ->
        ground()
        val a = ease(t, 0.5f, 1.6f)
        val b = ease(t, 1.8f, 2.8f)
        val done = t > 2.8f
        if (a >= 1f) track(Red, listOf(left, bend, middle))
        if (b >= 1f) track(Red, listOf(middle, right))
        val at = if (b > 0f) Offset(mix(50f, 82f, b), 36f) else Offset(mix(18f, 50f, a), mix(20f, 36f, a))
        if (!done && t > 0.4f) track(Red.copy(alpha = 0.55f), listOf(if (a < 1f) left else middle, at))
        station(Kind.HOME, left, listOf(OfficeK, ShopK), if (a >= 1f) Red else null)
        station(Kind.OFFICE, middle, listOf(ShopK), if (a >= 1f && b < 1f) Red else null)
        station(Kind.SHOP, right, listOf(HomeK), if (b >= 1f) Red else null)
        if (t < 3.4f) finger(at.x, at.y, t in 0.4f..3f)
    },
    TutorialStep(
        "Make it fit your track",
        "All your lines share the same kilometres of track. Crossing the river costs ${UnderlineState.RIVER_COST} km extra each time. " +
            "Each new station brings ${UnderlineState.STATION_TRACK} km more.",
        seconds = 4f,
    ) { t ->
        ground()
        drawRiver(listOf(px(8f, 34f), px(40f, 34f), px(52f, 30f), px(92f, 30f)), CELL * u * 0.9f)
        val near = Offset(22f, 15f)
        val far = Offset(78f, 15f)
        val over = Offset(50f, 48f)
        track(Red, listOf(near, far))
        val k = ease(t, 1f, 2f)
        if (k > 0f) track(Blue, listOf(near, Offset(mix(22f, 50f, k), mix(15f, 48f, k))))
        station(Kind.HOME, near); station(Kind.SHOP, far); station(Kind.OFFICE, over)
        label("4 km", 50f, 9.5f, 5f)
        if (k >= 1f) label("3 + 3 km", 24f, 46f, 5f, Color(0xFF9CC4FF))
    },
    TutorialStep(
        "Change lines",
        "People find their own way and change trains where your lines meet. They show up red if no line can take them where " +
            "they want to go.",
        seconds = 5f,
    ) { t ->
        ground()
        val down = listOf(top, Offset(82f, 44f))
        val across = listOf(Offset(16f, 44f), Offset(82f, 44f))
        track(Blue, down); track(Red, across)
        val aboard = t < 2.2f
        station(Kind.HOME, across[0]); station(Kind.SHOP, across[1]); station(Kind.PARK, top)
        train(Red, across, mix(0f, 66f, ease(t, 0.3f, 2.2f)), if (aboard) listOf(ParkK, ParkK, ShopK) else emptyList())
        if (t > 2.2f) train(Blue, down.reversed(), mix(0f, 28f, ease(t, 2.8f, 4.2f)), if (t in 2.5f..4.2f) listOf(ParkK, ParkK) else emptyList())
        else train(Blue, down, mix(0f, 28f, ease(t, 0.3f, 2f)), emptyList())
        if (t > 4.2f) label("+2", 70f, 16f - 4f * part(t, 4.2f, 5f), 5f)
    },
    TutorialStep(
        "Hold a line to boost it",
        "By day your trains run on their own. Press and hold a line or its button to double its speed until the battery runs " +
            "out. Save it for the last minute.",
        seconds = 4f,
    ) { t ->
        ground()
        val path = listOf(Offset(16f, 24f), Offset(84f, 24f))
        val held = t > 1.6f
        if (held) drawTrack(path.map { px(it.x, it.y) }, Boost.copy(alpha = 0.5f), CELL * u, 0.34f)
        track(Red, path)
        station(Kind.HOME, path[0], listOf(OfficeK, OfficeK)); station(Kind.OFFICE, path[1])
        train(Red, path, if (held) 20f + (t - 1.6f) * 26f else t * 12.5f, listOf(OfficeK, OfficeK, OfficeK, OfficeK), held)
        box(20f, 47f, 60f, 3f, Color(0xFF2A313B))
        box(20f, 47f, 60f * (1f - 0.5f * part(t, 1.6f, 4f)), 3f, Boost)
        finger(50f, 27f, held)
    },
    TutorialStep(
        "Keep the city happy",
        "Anyone still travelling at closing time is angry. ${UnderlineState.MAX_ANGRY} angry people end the run. Get everyone there for a " +
            "bonus and ${UnderlineState.PERFECT_HEALS} fewer angry people. Every evening you pick an upgrade.",
        seconds = 4f,
    ) { t ->
        backdrop(UnderlineBack)
        label("Pick an upgrade", 50f, 8f, 5f, Color(0xFFB0BEC5))
        val picked = t > 2f
        listOf(UnderlineState.Reward.TRACK, UnderlineState.Reward.TRAIN, UnderlineState.Reward.SEATS).forEachIndexed { i, r ->
            val y = 14f + i * 14.5f
            box(14f, y, 72f, 12.5f, Color(0xFF2A313B).fade(if (picked && i != 1) 0.4f else 1f), 2.5f)
            label(r.title, 18f, y + 4.2f, 4.6f, Color(0xFFFF6F7D), fromLeft = true)
            label(r.text, 18f, y + 9f, 3.6f, bold = false, fromLeft = true)
            if (picked && i == 1) box(14f, y, 72f, 12.5f, Color.White, 2.5f, outline = 0.7f)
        }
        finger(74f, mix(54f, 36f, ease(t, 0.8f, 1.8f)), t in 1.8f..2.4f)
    },
)
