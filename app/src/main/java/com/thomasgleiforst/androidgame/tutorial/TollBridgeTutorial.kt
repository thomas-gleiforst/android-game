package com.thomasgleiforst.androidgame.tutorial

import androidx.compose.ui.graphics.Color
import com.thomasgleiforst.androidgame.tollbridge.Crossing
import com.thomasgleiforst.androidgame.tollbridge.Gorge
import com.thomasgleiforst.androidgame.tollbridge.Material
import com.thomasgleiforst.androidgame.tollbridge.Piece
import com.thomasgleiforst.androidgame.tollbridge.SkyColor
import com.thomasgleiforst.androidgame.tollbridge.Spot
import com.thomasgleiforst.androidgame.tollbridge.TollBridgeState
import com.thomasgleiforst.androidgame.tollbridge.Vehicle
import com.thomasgleiforst.androidgame.tollbridge.View
import com.thomasgleiforst.androidgame.tollbridge.drawBridge
import com.thomasgleiforst.androidgame.tollbridge.drawCrossing
import com.thomasgleiforst.androidgame.tollbridge.drawGorge
import com.thomasgleiforst.androidgame.tollbridge.drawPlan
import com.thomasgleiforst.androidgame.tollbridge.drawVehicle

/** The bridges in the pictures. They're really driven over, so TutorialsTest checks how that goes. */
internal object TollBridges {
    val gorge = Gorge(4, cliff = 1)
    private fun p(ax: Int, ay: Int, bx: Int, by: Int, m: Material) = Piece(Spot(ax, ay), Spot(bx, by), m)

    val road = (0 until 4).map { p(it, 0, it + 1, 0, Material.ROAD) }
    val props = listOf(p(0, -1, 1, 0, Material.WOOD), p(4, -1, 3, 0, Material.WOOD))
    val truss = props + (0 until 4).map { p(it, -1, it + 1, -1, Material.WOOD) } + (1..3).map { p(it, -1, it, 0, Material.WOOD) } +
        listOf(p(1, -1, 2, 0, Material.WOOD), p(3, -1, 2, 0, Material.WOOD))

    val harbour = Gorge(6, posts = true, laneFrom = 1, laneTo = 5)
    val harbourRoad = (0 until 6).map { p(it, 0, it + 1, 0, Material.ROAD) }
    val cables = listOf(p(0, 2, 1, 0, Material.CABLE), p(6, 2, 5, 0, Material.CABLE), p(0, 2, 3, 0, Material.CABLE), p(6, 2, 3, 0, Material.CABLE))

    const val LIGHT = 3.4f
    const val HEAVY = 17f
}

/** A crossing that follows the picture's clock, starting over when the picture does. */
private class Clip(val pieces: List<Piece>, val tonnes: Float) {
    private var run: Crossing? = null
    private var at = 0f

    fun at(t: Float): Crossing {
        val now = run?.takeIf { t >= at } ?: Crossing(TollBridges.gorge, pieces, tonnes).also { run = it; at = 0f }
        now.advance(t - at)
        at = t
        return now
    }
}

private val safe = Clip(TollBridges.road + TollBridges.truss, TollBridges.LIGHT)
private val doomed = Clip(TollBridges.road + TollBridges.truss, TollBridges.HEAVY)
private val Money = Color(0xFFFFE08A)

private fun Stage.view(gorge: Gorge, t: Float, building: Boolean): View {
    backdrop(SkyColor)
    val v = View(10f * u, px(50f - gorge.gap * 5f, 23f))
    drawGorge(v, gorge, t, building)
    return v
}

/** A finger dragging [material] from [from] to [to] between seconds [start] and [end]. */
private fun Stage.dragging(v: View, t: Float, start: Float, end: Float, pieces: List<Piece>, material: Material, from: Spot, to: Spot) {
    if (t < start || t > end) return
    val k = ease(t, start + 0.2f, end - 0.3f)
    val x = mix(from.x.toFloat(), to.x.toFloat(), k)
    val y = mix(from.y.toFloat(), to.y.toFloat(), k)
    if (k > 0.5f) drawPlan(v, TollBridgeState.Plan(pieces, 0, null), material, from, to)
    val at = v.at(x, y)
    val zero = px(0f, 0f)
    finger((at.x - zero.x) / u, (at.y - zero.y) / u, down = true)
}

internal val tollBridgeTutorial = listOf(
    TutorialStep(
        "Drag to build the road",
        "Pick a material and drag from a yellow plate or a joint to another dot. One long drag lays a whole row of pieces. " +
            "The road has to reach both banks.",
        seconds = 3.6f,
    ) { t ->
        val g = TollBridges.gorge
        val v = view(g, t, building = true)
        if (t > 2.2f) drawBridge(v, TollBridges.road, g.anchors)
        // The road follows the finger, one piece at a time.
        val done = (4.01f * ease(t, 0.6f, 1.9f)).toInt()
        if (t in 0.4f..2.2f) {
            if (done > 0) drawPlan(v, TollBridgeState.Plan(TollBridges.road.take(done), 0, null), Material.ROAD, Spot(0, 0), Spot(done, 0))
            val x = 30f + 40f * ease(t, 0.6f, 1.9f)
            finger(x, 23f, down = true)
        }
    },
    TutorialStep(
        "Hold it up with triangles",
        "Road alone snaps under weight. Brace it with wood, steel or cable. Triangles are stiff, squares fold up. With Mirror " +
            "on, the other side is built for you.",
        seconds = 4.4f,
    ) { t ->
        val g = TollBridges.gorge
        val v = view(g, t, building = true)
        val rest = TollBridges.truss - TollBridges.props.toSet()
        val count = ((t - 2f) / 0.14f).toInt().coerceIn(0, rest.size)
        drawBridge(v, TollBridges.road + (if (t > 1.6f) TollBridges.props else emptyList()) + rest.take(count), g.anchors)
        dragging(v, t, 0.4f, 1.6f, TollBridges.props, Material.WOOD, Spot(0, -1), Spot(1, 0))
    },
    TutorialStep(
        "Send the traffic",
        "Each vehicle that makes it over pays a toll. Tolls are your score, and also money for building. Money you don't spend " +
            "goes with you to the next gorge.",
        seconds = 5.2f,
    ) { t ->
        val v = view(TollBridges.gorge, t, building = false)
        val run = safe.at(t)
        drawCrossing(v, run)
        if (run.result == Crossing.Result.CROSSED) label("+\$200", 82f, 9f, 6f, Money)
    },
    TutorialStep(
        "Watch the colours",
        "Pieces turn from green to red as they near their limit. After a crossing the number shows how close the worst one " +
            "came. Tap a piece to make it from the chosen material.",
        seconds = 5f,
    ) { t ->
        val v = view(TollBridges.gorge, t, building = false)
        drawCrossing(v, doomed.at(t))
    },
    TutorialStep(
        "Move on or push your luck",
        "Every vehicle is heavier than the last. After ${TollBridgeState.NEED} you can go to the next gorge, or stay for bigger tolls. " +
            "A collapse costs one of your ${TollBridgeState.LIVES} hearts.",
        seconds = 4.5f,
    ) { t ->
        backdrop(SkyColor)
        val shown = listOf(Vehicle.CAR to "2 t", Vehicle.VAN to "5 t", Vehicle.BUS to "10 t", Vehicle.ELEPHANT to "20 t")
        line(0f, 40f, 100f, 40f, Color(0xFF8A949B), 1.6f)
        shown.forEachIndexed { i, (kind, weight) ->
            val k = ease(t, 0.3f + i * 0.7f, 0.9f + i * 0.7f)
            if (k > 0f) {
                val x = listOf(11f, 30f, 54f, 84f)[i] - (1f - k) * 30f
                val cell = 10.5f
                drawVehicle(View(cell * u, px(x, 39f - kind.wheel * cell)), kind, 0f, kind.height / 2f, 0f)
                label(weight, x, 49f, 6f, Color.White.fade(k))
                label("\$" + listOf(100, 150, 200, 250)[i], x, 17f - i, 4.5f + i * 0.8f, Money.fade(k))
            }
        }
    },
    TutorialStep(
        "Use what each gorge offers",
        "Yellow plates never move, so build from them. Cables only pull, but they reach far from a tall post. Keep the red box " +
            "clear so ships can pass.",
        seconds = 4f,
    ) { t ->
        val g = TollBridges.harbour
        val v = view(g, t, building = true)
        val count = ((t - 0.5f) / 0.45f).toInt().coerceIn(0, TollBridges.cables.size)
        drawBridge(v, TollBridges.harbourRoad + TollBridges.cables.take(count), g.anchors)
    },
)
