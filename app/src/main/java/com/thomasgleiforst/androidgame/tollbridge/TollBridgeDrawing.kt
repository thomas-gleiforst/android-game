package com.thomasgleiforst.androidgame.tollbridge

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

internal val SkyColor = Color(0xFF16242E)
private val Rock = Color(0xFF4E463F)
private val RockDark = Color(0xFF3B352F)
private val Grass = Color(0xFF6B9B4B)
private val Asphalt = Color(0xFF8A949B)
private val Water = Color(0xFF1F6F8B)
private val Plate = Color(0xFFFFD166)
private val Glass = Color(0xFFBFE6F5)
private val Tyre = Color(0xFF15191C)

private const val WATER_LINE = -3.4f

internal val Material.color
    get() = when (this) {
        Material.ROAD -> Color(0xFF9AA5AD)
        Material.HIGHWAY -> Color(0xFFE6ECEF)
        Material.WOOD -> Color(0xFFC98F55)
        Material.STEEL -> Color(0xFF7FA6D6)
        Material.CABLE -> Color(0xFFD9C7F2)
    }

private val Material.width
    get() = when (this) { Material.ROAD -> 0.17f; Material.HIGHWAY -> 0.21f; Material.CABLE -> 0.06f; else -> 0.13f }

/** Green while a piece is at ease, through yellow, to red at its limit. */
internal fun strainColor(strain: Float): Color {
    val s = abs(strain).coerceIn(0f, 1f)
    return if (s < 0.6f) lerp(Color(0xFF4CD07D), Color(0xFFFFD54F), s / 0.6f) else lerp(Color(0xFFFFD54F), Color(0xFFFF4D4D), (s - 0.6f) / 0.35f)
}

/** Turns grid cells into pixels: [u] pixels to a cell, with the left end of the road at [zero]. */
internal class View(val u: Float, val zero: Offset) {
    fun at(x: Float, y: Float) = Offset(zero.x + x * u, zero.y - y * u)
    fun at(s: Spot) = at(s.x.toFloat(), s.y.toFloat())
    fun x(px: Float) = (px - zero.x) / u
    fun y(py: Float) = (zero.y - py) / u

    companion object {
        /** Fits a [gap] with a bit of both banks into [size]. */
        fun fit(size: Size, gap: Int): View {
            val u = min(size.width / (gap + 1.7f), size.height / 7.7f)
            return View(u, Offset((size.width - gap * u) / 2f, size.height / 2f - 0.25f * u))
        }
    }
}

/** The sky, the rock on both sides, the water and whatever else the gorge offers. */
internal fun DrawScope.drawGorge(v: View, g: Gorge, time: Float, building: Boolean) {
    val u = v.u
    val bottom = size.height
    // The far side of the gorge.
    val far = Path().apply {
        moveTo(0f, v.at(0f, -1.1f).y)
        var x = 0f
        var k = 0
        while (x < size.width + u) { lineTo(x, v.at(0f, -1.1f - 0.5f * ((k * 7) % 5) / 4f).y); x += u * 0.8f; k++ }
        lineTo(size.width, bottom); lineTo(0f, bottom); close()
    }
    drawPath(far, Color(0xFF1D303B))

    val surface = v.at(0f, WATER_LINE).y
    g.island?.let {
        val top = v.at(it)
        val rock = Path().apply {
            moveTo(top.x - 0.42f * u, top.y); lineTo(top.x + 0.42f * u, top.y)
            lineTo(top.x + 0.75f * u, bottom); lineTo(top.x - 0.75f * u, bottom); close()
        }
        drawPath(rock, Rock)
        drawLine(Grass, top - Offset(0.4f * u, 0f), top + Offset(0.4f * u, 0f), 0.1f * u, StrokeCap.Round)
    }
    if (g.hasLane) drawShip(v, (g.laneFrom + g.laneTo) / 2f, time)
    val wave = Path().apply {
        moveTo(0f, bottom); lineTo(0f, surface)
        var x = 0f
        while (x <= size.width + u * 0.2f) { lineTo(x, surface + 0.05f * u * sin(x / u * 3f + time * 1.6f)); x += u * 0.2f }
        lineTo(size.width, bottom); close()
    }
    drawPath(wave, Water.copy(alpha = 0.85f))

    for (side in listOf(-1, 1)) {
        val edge = v.at(if (side < 0) 0f else g.gap.toFloat(), 0f)
        val end = if (side < 0) 0f else size.width
        val cliff = Path().apply {
            moveTo(end, edge.y); lineTo(edge.x, edge.y)
            // Rough rock that leans back a little.
            for (k in 1..12) lineTo(edge.x + side * (0.05f + 0.1f * ((k * 5) % 4) / 3f + 0.02f * k) * u, edge.y + k * 0.35f * u)
            lineTo(edge.x + side * 0.35f * u, maxOf(bottom, edge.y + 4.5f * u)); lineTo(end, maxOf(bottom, edge.y + 4.5f * u)); close()
        }
        drawPath(cliff, Rock)
        for (k in 0 until 3) {
            val y = edge.y + (0.8f + k * 1.1f) * u
            drawLine(RockDark, Offset(edge.x + side * 0.4f * u, y), Offset(end, y + 0.25f * u), 0.07f * u)
        }
        drawLine(Grass, Offset(end, edge.y + 0.1f * u), edge + Offset(side * 0.04f * u, 0.1f * u), 0.16f * u)
        drawLine(Asphalt, Offset(end, edge.y), edge, 0.1f * u)
        if (g.posts) drawLine(RockDark, edge, edge - Offset(0f, 2f * u), 0.26f * u)
    }

    if (g.hasLane && building) {
        val a = v.at(g.laneFrom.toFloat(), -Gorge.LANE_TOP)
        val b = v.at(g.laneTo.toFloat(), WATER_LINE)
        drawRect(Color(0xFFFF6B6B).copy(alpha = 0.10f), a, Size(b.x - a.x, b.y - a.y))
        drawRect(
            Color(0xFFFF6B6B).copy(alpha = 0.55f), a, Size(b.x - a.x, b.y - a.y),
            style = Stroke(0.035f * u, pathEffect = PathEffect.dashPathEffect(floatArrayOf(0.15f * u, 0.12f * u))),
        )
    }
    if (building) {
        for (x in 0..g.gap) for (y in TollBridgeState.LOW..TollBridgeState.HIGH) {
            drawCircle(Color.White.copy(alpha = 0.2f), 0.035f * u, v.at(x.toFloat(), y.toFloat()))
        }
    }
    for (a in g.anchors) drawAnchor(v, a)
}

/** A plate bolted to the rock: a joint that never moves. */
private fun DrawScope.drawAnchor(v: View, s: Spot) {
    val r = 0.15f * v.u
    val at = v.at(s)
    drawRoundRect(Tyre, at - Offset(r * 1.25f, r * 1.25f), Size(r * 2.5f, r * 2.5f), CornerRadius(r * 0.5f))
    drawRoundRect(Plate, at - Offset(r, r), Size(r * 2, r * 2), CornerRadius(r * 0.4f))
}

private fun DrawScope.drawShip(v: View, x: Float, time: Float) {
    val u = v.u
    val at = v.at(x + 0.15f * sin(time * 0.4f), WATER_LINE + 0.05f * sin(time * 1.3f))
    val hull = Path().apply {
        moveTo(at.x - 0.75f * u, at.y - 0.3f * u); lineTo(at.x + 0.85f * u, at.y - 0.3f * u)
        lineTo(at.x + 0.55f * u, at.y + 0.2f * u); lineTo(at.x - 0.6f * u, at.y + 0.2f * u); close()
    }
    val mast = v.at(0f, -0.75f).y
    drawLine(Color(0xFF8D6E55), Offset(at.x, at.y - 0.3f * u), Offset(at.x, mast), 0.07f * u)
    val sail = Path().apply { moveTo(at.x + 0.08f * u, mast + 0.1f * u); lineTo(at.x + 0.08f * u, at.y - 0.5f * u); lineTo(at.x + 0.75f * u, at.y - 0.5f * u); close() }
    val jib = Path().apply { moveTo(at.x - 0.08f * u, mast + 0.3f * u); lineTo(at.x - 0.08f * u, at.y - 0.5f * u); lineTo(at.x - 0.6f * u, at.y - 0.5f * u); close() }
    drawPath(sail, Color(0xFFE8E2D4))
    drawPath(jib, Color(0xFFCFC7B5))
    drawPath(hull, Color(0xFFA94E3B))
}

/** A piece from [a] to [b] in pixels. With a [strain] its core shows how close it is to snapping. */
internal fun DrawScope.drawPiece(v: View, material: Material, a: Offset, b: Offset, strain: Float?, alpha: Float = 1f) {
    val w = material.width * v.u
    drawLine(Tyre.copy(alpha = alpha), a, b, w * 1.45f, StrokeCap.Round)
    drawLine(material.color.copy(alpha = alpha), a, b, w, StrokeCap.Round)
    when {
        strain != null -> drawLine(strainColor(strain).copy(alpha = alpha), a, b, w * 0.55f, StrokeCap.Round)
        material == Material.HIGHWAY -> drawLine(
            Color(0xFF5B666D).copy(alpha = alpha), a, b, w * 0.2f,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(0.16f * v.u, 0.12f * v.u)),
        )
    }
}

internal fun DrawScope.drawJoint(v: View, at: Offset) {
    drawCircle(Tyre, 0.11f * v.u, at)
    drawCircle(Color(0xFFCFD8DC), 0.07f * v.u, at)
}

/** Roads go last, so they stay visible. */
private val Material.layer get() = if (isRoad) 1 else 0

/** The bridge as built. Pieces that have been under load show how close they came. */
internal fun DrawScope.drawBridge(v: View, pieces: List<Piece>, anchors: Set<Spot>) {
    for (p in pieces.sortedBy { it.material.layer }) drawPiece(v, p.material, v.at(p.a), v.at(p.b), p.peak.takeIf { it > 0f })
    pieces.flatMap { listOf(it.a, it.b) }.distinct().filter { it !in anchors }.forEach { drawJoint(v, v.at(it)) }
}

/** The bridge under load, with what snapped dangling from its joints, and the vehicle. */
internal fun DrawScope.drawCrossing(v: View, run: Crossing) {
    val anchors = run.gorge.anchors
    for (layer in 0..1) for (s in run.struts) {
        val m = s.piece.material
        if (m.layer != layer) continue
        val a = v.at(run.x[s.a], run.y[s.a])
        val b = v.at(run.x[s.b], run.y[s.b])
        if (!s.broken) drawPiece(v, m, a, b, s.strain) else {
            val swing = ((run.time - s.brokeAt) * 2.2f).coerceIn(0f, 1f)
            val half = s.piece.length * v.u * 0.42f
            for ((from, to) in listOf(a to b, b to a)) {
                val d = (to - from) / (to - from).getDistance().coerceAtLeast(1f)
                val dir = Offset(d.x * (1f - swing), d.y * (1f - swing) + swing)
                drawPiece(v, m, from, from + dir * half, null)
            }
            val flash = 1f - (run.time - s.brokeAt) * 3f
            if (flash > 0f) drawCircle(Color(0xFFFFE082).copy(alpha = flash), (0.15f + 0.5f * (1f - flash)) * v.u, (a + b) / 2f, style = Stroke(0.08f * v.u * flash))
        }
    }
    val joints = run.struts.flatMap { listOf(it.a to it.piece.a, it.b to it.piece.b) }.distinct()
    for ((i, spot) in joints) if (spot !in anchors) drawJoint(v, v.at(run.x[i], run.y[i]))
    drawVehicle(v, run.vehicle, run.carX, run.carY, run.carAngle)
    if (run.carY < WATER_LINE + 0.6f) {
        val deep = ((WATER_LINE + 0.6f - run.carY) / 2f).coerceIn(0f, 1f)
        for (k in -3..3) {
            val at = v.at(run.carX + k * (0.2f + deep * 0.35f), WATER_LINE + (1.3f - abs(k) * 0.3f) * 4f * deep * (1f - deep))
            drawCircle(Color(0xFFCDEFFA).copy(alpha = 1f - deep), 0.13f * v.u, at)
        }
    }
}

/** [kind] with its middle at [x], [y] in cells, turned by [angle]. */
internal fun DrawScope.drawVehicle(v: View, kind: Vehicle, x: Float, y: Float, angle: Float) {
    val u = v.u
    val at = v.at(x, y)
    val l = kind.length
    val h = kind.height
    fun p(px: Float, py: Float) = Offset(at.x + px * u, at.y - py * u)
    // A box with its lower left corner at px, py, measured from the middle.
    fun box(px: Float, py: Float, w: Float, t: Float, c: Color, round: Float = 0.06f) =
        drawRoundRect(c, p(px, py + t), Size(w * u, t * u), CornerRadius(round * u))
    rotate(-angle * 180f / PI.toFloat(), at) {
        val lo = -h / 2f
        val left = -l / 2f
        when (kind) {
            Vehicle.CAR -> {
                box(left + 0.22f, 0f, 0.62f, h / 2f, Color(0xFFE85D4A), 0.12f)
                box(left + 0.3f, 0.02f, 0.2f, h / 2f - 0.07f, Glass); box(left + 0.55f, 0.02f, 0.2f, h / 2f - 0.07f, Glass)
                box(left, lo, l, h * 0.55f, Color(0xFFE85D4A), 0.09f)
            }
            Vehicle.VAN -> {
                box(left, lo, l, h, Color(0xFFF7C6D9), 0.1f)
                box(left, lo, l, h * 0.35f, Color(0xFFF48FB1), 0.06f)
                box(left + 0.15f, 0f, 0.5f, 0.24f, Glass); box(left + l - 0.32f, 0f, 0.28f, 0.24f, Glass)
                // A giant cone on the roof.
                val cone = Path().apply { p(-0.35f, h / 2f + 0.02f).let { moveTo(it.x, it.y) }; p(-0.5f, h / 2f + 0.28f).let { lineTo(it.x, it.y) }; p(-0.2f, h / 2f + 0.28f).let { lineTo(it.x, it.y) }; close() }
                drawPath(cone, Color(0xFFD9A05B))
                drawCircle(Color.White, 0.16f * u, p(-0.35f, h / 2f + 0.34f))
            }
            Vehicle.BUS -> {
                box(left, lo, l, h, Color(0xFFF2B134), 0.1f)
                for (k in 0 until 5) box(left + 0.12f + k * 0.42f, 0.02f, 0.32f, 0.26f, Glass)
                box(left, lo + 0.14f, l, 0.07f, Color(0xFFB97F12), 0f)
            }
            Vehicle.ELEPHANT -> {
                box(left, lo, l, 0.16f, Color(0xFF6D7B84))
                box(l / 2f - 0.62f, lo, 0.62f, h * 0.8f, Color(0xFF3FA796), 0.1f)
                box(l / 2f - 0.3f, lo + 0.36f, 0.26f, 0.24f, Glass)
                val skin = Color(0xFFA3AEB8)
                box(left + 0.3f, lo + 0.16f, 0.2f, 0.4f, skin); box(left + 0.95f, lo + 0.16f, 0.2f, 0.4f, skin)
                box(left + 0.22f, lo + 0.42f, 1.05f, 0.6f, skin, 0.28f)
                drawCircle(skin, 0.27f * u, p(left + 1.3f, lo + 0.9f))
                drawCircle(Color(0xFF8793A0), 0.19f * u, p(left + 1.17f, lo + 0.9f))
                drawCircle(Tyre, 0.035f * u, p(left + 1.42f, lo + 0.97f))
                drawLine(skin, p(left + 1.5f, lo + 0.85f), p(left + 1.62f, lo + 0.42f), 0.12f * u, StrokeCap.Round)
                // Bars, not that they would help.
                for (k in 0..3) drawLine(Color(0x99CFD8DC), p(left + 0.1f + k * 0.55f, lo + 0.1f), p(left + 0.1f + k * 0.55f, lo + 1.25f), 0.03f * u)
                drawLine(Color(0xFFCFD8DC), p(left + 0.1f, lo + 1.25f), p(left + 1.75f, lo + 1.25f), 0.05f * u)
            }
            Vehicle.TANKER -> {
                box(left, lo, l, 0.14f, Color(0xFF546069))
                box(left, lo + 0.14f, l - 0.85f, h - 0.16f, Color(0xFFD5DCE0), 0.32f)
                box(left + 0.12f, -0.03f, l - 1.1f, 0.12f, Color(0xFF4A90C2), 0.03f)
                box(l / 2f - 0.72f, lo, 0.72f, h * 0.9f, Color(0xFF4A90C2), 0.1f)
                box(l / 2f - 0.34f, lo + 0.4f, 0.3f, 0.26f, Glass)
            }
            Vehicle.DUMPER -> {
                val load = Path().apply { p(left + 0.15f, 0.35f).let { moveTo(it.x, it.y) }; p(left + 0.9f, h / 2f + 0.25f).let { lineTo(it.x, it.y) }; p(l / 2f - 0.8f, 0.4f).let { lineTo(it.x, it.y) }; close() }
                drawPath(load, Color(0xFF8D7965))
                val bed = Path().apply {
                    p(left - 0.05f, 0.45f).let { moveTo(it.x, it.y) }; p(l / 2f - 0.75f, 0.45f).let { lineTo(it.x, it.y) }
                    p(l / 2f - 0.9f, lo + 0.25f).let { lineTo(it.x, it.y) }; p(left + 0.35f, lo + 0.25f).let { lineTo(it.x, it.y) }; close()
                }
                drawPath(bed, Color(0xFFF2A01F))
                box(left + 0.3f, lo + 0.05f, l - 0.35f, 0.25f, Color(0xFF6B5320))
                box(l / 2f - 0.7f, lo + 0.25f, 0.68f, 0.72f, Color(0xFFF2A01F))
                box(l / 2f - 0.36f, lo + 0.58f, 0.3f, 0.28f, Glass)
            }
            Vehicle.ROCKET -> {
                box(left, lo, l, 0.2f, Color(0xFF5D6A73))
                box(l / 2f - 0.55f, lo, 0.55f, 0.75f, Color(0xFFCF4B4B), 0.1f)
                box(l / 2f - 0.28f, lo + 0.36f, 0.24f, 0.24f, Glass)
                box(left + 0.3f, lo + 0.26f, 2.6f, 0.62f, Color(0xFFF1F3F4), 0.08f)
                box(left + 0.8f, lo + 0.26f, 0.14f, 0.62f, Color(0xFFCF4B4B), 0f)
                val nose = Path().apply { p(left + 2.85f, lo + 0.26f).let { moveTo(it.x, it.y) }; p(left + 3.65f, lo + 0.57f).let { lineTo(it.x, it.y) }; p(left + 2.85f, lo + 0.88f).let { lineTo(it.x, it.y) }; close() }
                drawPath(nose, Color(0xFFCF4B4B))
                val fin = Path().apply { p(left + 0.75f, lo + 0.86f).let { moveTo(it.x, it.y) }; p(left + 0.15f, lo + 1.2f).let { lineTo(it.x, it.y) }; p(left + 0.3f, lo + 0.86f).let { lineTo(it.x, it.y) }; close() }
                drawPath(fin, Color(0xFFCF4B4B))
            }
        }
        for (ox in kind.axles) {
            val hub = p(ox, lo)
            drawCircle(Tyre, kind.wheel * u, hub)
            drawCircle(Color(0xFF9EA7AD), kind.wheel * 0.5f * u, hub)
            // Turns with the distance driven.
            val a = -x / kind.wheel
            drawLine(Tyre, hub, hub + Offset(cos(-a), sin(-a)) * (kind.wheel * 0.45f * u), 0.04f * u)
        }
    }
}

/** Where a drag would build: a see-through line, red when it can't be. */
internal fun DrawScope.drawPlan(v: View, plan: TollBridgeState.Plan, material: Material, from: Spot, to: Spot) {
    if (plan.problem == null) for (p in plan.pieces) drawPiece(v, p.material, v.at(p.a), v.at(p.b), null, alpha = 0.65f)
    else if (from != to) drawLine(
        Color(0xFFFF6B6B), v.at(from), v.at(to), material.width * v.u,
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(0.2f * v.u, 0.15f * v.u)),
    )
    for (s in listOf(from, to)) drawCircle(Color.White, 0.24f * v.u, v.at(s), style = Stroke(0.05f * v.u))
}

/** Halfway along, in cells. */
internal fun Piece.middle() = Offset((a.x + b.x) / 2f, (a.y + b.y) / 2f)
