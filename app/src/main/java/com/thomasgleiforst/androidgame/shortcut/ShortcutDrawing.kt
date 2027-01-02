package com.thomasgleiforst.androidgame.shortcut

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.thomasgleiforst.androidgame.shortcut.ShortcutState.Companion.CELLS
import com.thomasgleiforst.androidgame.shortcut.ShortcutState.Companion.COLS
import com.thomasgleiforst.androidgame.shortcut.ShortcutState.Companion.ROWS
import com.thomasgleiforst.androidgame.shortcut.ShortcutState.Companion.col
import com.thomasgleiforst.androidgame.shortcut.ShortcutState.Companion.neighbour
import com.thomasgleiforst.androidgame.shortcut.ShortcutState.Companion.row
import com.thomasgleiforst.androidgame.shortcut.ShortcutState.Ground
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

internal val ShortcutBack = Color(0xFF101418)
internal val Meadow = Color(0xFF4F7A52)
private val MeadowLight = Color(0xFF557F57)
private val Water = Color(0xFF2F6C93)
private val Shore = Color(0xFF6E9C8A)
private val TreeDark = Color(0xFF28502F)
private val TreeLight = Color(0xFF3B6B3E)
private val Dirt = Color(0xFF8A6A45)
private val Tarmac = Color(0xFF2A2F37)
private val Kerb = Color(0xFFB9C0C4)
private val BridgeEdge = Color(0xFFE0B97D)
private val Dash = Color(0xCCFFFFFF)
private val Ink = Color(0xFF1B2126)
internal val Uneasy = Color(0xFFFFB74D)
internal val Angry = Color(0xFFFF5252)

internal val TownColors = listOf(
    Color(0xFFFF6B5E), Color(0xFF64B5F6), Color(0xFFFFD54F),
    Color(0xFFCE93D8), Color(0xFFFF9F45), Color(0xFFF5F5F5),
)

/**
 * Turns squares into pixels. The town is tall, so on a wide screen it lies on its side. It's
 * turned rather than mirrored, so everyone still drives on the right.
 */
internal class TownView(size: Size, val wide: Boolean) {
    val cell = if (wide) min(size.width / ROWS, size.height / COLS) else min(size.width / COLS, size.height / ROWS)
    private val across = cell * if (wide) ROWS else COLS
    private val down = cell * if (wide) COLS else ROWS
    private val left = (size.width - across) / 2f
    private val top = (size.height - down) / 2f
    val topLeft = Offset(left, top)
    val area = Size(across, down)

    fun at(x: Float, y: Float) = if (wide) Offset(left + y * cell, top + (COLS - x) * cell) else Offset(left + x * cell, top + y * cell)
    fun middle(square: Int) = at(col(square) + 0.5f, row(square) + 0.5f)

    /** The town position under a point on the screen, in squares. */
    fun town(p: Offset) = if (wide) Offset(COLS - (p.y - top) / cell, (p.x - left) / cell) else Offset((p.x - left) / cell, (p.y - top) / cell)

    /** The square under a point, or -1 outside the town. */
    fun square(p: Offset): Int {
        val t = town(p)
        return if (t.x < 0f || t.y < 0f || t.x >= COLS || t.y >= ROWS) -1 else ShortcutState.index(t.x.toInt(), t.y.toInt())
    }
}

/** The land, tracks, roads and buildings, but not the cars. */
internal fun DrawScope.drawTown(state: ShortcutState, view: TownView, measurer: TextMeasurer) {
    val cell = view.cell
    drawRoundRect(Meadow, view.topLeft, view.area, CornerRadius(cell * 0.3f))
    for (s in 0 until CELLS) if ((col(s) + row(s)) % 2 == 0 && state.groundAt(s) == Ground.GRASS) {
        drawCircle(MeadowLight, cell * 0.36f, view.middle(s))
    }
    fun each(kind: Ground, draw: (Int) -> Unit) { for (s in 0 until CELLS) if (state.groundAt(s) == kind) draw(s) }
    fun lake(color: Color, grow: Float) = each(Ground.WATER) { s ->
        val half = cell * (0.5f + grow)
        drawRoundRect(color, view.middle(s) - Offset(half, half), Size(half * 2, half * 2), CornerRadius(cell * 0.28f))
        // Fills the gaps between rounded corners where lake squares touch.
        for (d in intArrayOf(2, 4)) {
            val n = neighbour(s, d)
            if (n >= 0 && state.groundAt(n) == Ground.WATER) {
                drawLine(color, view.middle(s), view.middle(n), half * 2)
            }
        }
        // And the hole in the middle of four.
        val corner = neighbour(s, 3)
        if (corner >= 0 && listOf(neighbour(s, 2), corner, neighbour(s, 4)).all { state.groundAt(it) == Ground.WATER }) {
            drawCircle(color, cell * 0.3f, (view.middle(s) + view.middle(corner)) / 2f)
        }
    }
    lake(Shore, 0.05f)
    lake(Water, -0.03f)
    each(Ground.WOODS) { drawTrees(view.middle(it), cell, cleared = state.hasRoad(it)) }

    for (s in 0 until CELLS) for (d in 0 until 4) {
        val k = state.track(s, d)
        if (k > 0f) drawTrack(view.middle(s), view.middle(neighbour(s, d)), cell, k)
    }
    fun links(draw: (Offset, Offset, Boolean) -> Unit) {
        for (s in 0 until CELLS) for (d in 0 until 4) if (state.linked(s, d)) {
            val n = neighbour(s, d)
            draw(view.middle(s), view.middle(n), state.groundAt(s) == Ground.WATER || state.groundAt(n) == Ground.WATER)
        }
    }
    links { a, b, bridge -> drawRoadEdge(a, b, cell, bridge) }
    links { a, b, _ -> drawRoad(a, b, cell) }
    for (s in 0 until CELLS) if (state.hasRoundabout(s)) drawRoundabout(view.middle(s), cell)
    for (b in state.buildings) {
        // New buildings pop up.
        val pop = (b.age / 0.35f).coerceIn(0f, 1f).let { 1f + 0.25f * sin(it * PI.toFloat()) - (1f - it) }
        if (b.isPlace) drawPlace(view.middle(b.cell), cell * pop, b.color) else drawHome(view.middle(b.cell), cell * pop, b.color)
    }
    // Drivers who can't get out yet, in the colour of the most impatient one's mood.
    for (b in state.buildings) if (!b.isPlace) {
        val waiting = state.cars.filter { it.to < 0 && it.from == b.cell }
        if (waiting.size > 1) {
            val at = view.middle(b.cell) + Offset(cell * 0.34f, -cell * 0.34f)
            drawCircle(moodColor(waiting.minOf { it.temper }, waiting.minOf { it.left }), cell * 0.2f, at)
            drawWords(measurer, "${waiting.size}", at, cell * 0.26f, Ink)
        }
    }
}

internal fun DrawScope.drawTrees(at: Offset, cell: Float, cleared: Boolean) {
    val r = cell * if (cleared) 0.13f else 0.25f
    val out = cell * if (cleared) 0.38f else 0.2f
    for ((x, y) in listOf(-1f to -0.8f, 0.9f to -0.5f, -0.3f to 0.9f)) {
        val c = at + Offset(x * out, y * out)
        drawCircle(TreeDark, r, c + Offset(0f, r * 0.2f))
        drawCircle(TreeLight, r * 0.72f, c - Offset(r * 0.14f, r * 0.14f))
    }
}

/** Two wheel ruts, darker the more they're used ([worn] 0 to 1). Once fully worn they're wide. */
internal fun DrawScope.drawTrack(a: Offset, b: Offset, cell: Float, worn: Float) {
    val d = (b - a) / (b - a).getDistance()
    val side = Offset(-d.y, d.x) * (cell * 0.09f)
    val color = Dirt.copy(alpha = 0.25f + 0.65f * worn)
    if (worn >= 1f) drawLine(Dirt.copy(alpha = 0.45f), a, b, cell * 0.34f, StrokeCap.Round)
    drawLine(color, a + side, b + side, cell * 0.07f, StrokeCap.Round)
    drawLine(color, a - side, b - side, cell * 0.07f, StrokeCap.Round)
}

internal fun DrawScope.drawRoadEdge(a: Offset, b: Offset, cell: Float, bridge: Boolean = false) =
    drawLine(if (bridge) BridgeEdge else Kerb, a, b, cell * if (bridge) 0.64f else 0.56f, StrokeCap.Round)

internal fun DrawScope.drawRoad(a: Offset, b: Offset, cell: Float) {
    drawLine(Tarmac, a, b, cell * 0.49f, StrokeCap.Round)
    val dash = (b - a).getDistance() / 6f
    drawLine(Dash, a, b, cell * 0.03f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash, dash), -dash / 2f))
}

internal fun DrawScope.drawRoundabout(at: Offset, cell: Float) {
    drawCircle(Kerb, cell * 0.46f, at)
    drawCircle(Tarmac, cell * 0.425f, at)
    drawCircle(Kerb, cell * 0.16f, at)
    drawCircle(Color(0xFF66BB6A), cell * 0.125f, at)
}

/** A house with its colour on the roof. */
internal fun DrawScope.drawHome(at: Offset, cell: Float, color: Int) {
    val s = cell * 0.33f
    drawOval(Color(0x40000000), at + Offset(-s * 1.1f, s * 0.6f), Size(s * 2.2f, s * 0.7f))
    drawRoundRect(Color(0xFFF3EBDD), at + Offset(-s * 0.85f, -s * 0.2f), Size(s * 1.7f, s * 1.2f), CornerRadius(s * 0.15f))
    drawRoundRect(Color(0xFF6D5A4A), at + Offset(-s * 0.22f, s * 0.35f), Size(s * 0.44f, s * 0.65f), CornerRadius(s * 0.08f))
    val roof = Path().apply { moveTo(at.x - s * 1.08f, at.y); lineTo(at.x, at.y - s * 1.05f); lineTo(at.x + s * 1.08f, at.y); close() }
    drawPath(roof, TownColors[color])
    drawPath(roof, Ink, style = Stroke(cell * 0.04f, join = StrokeJoin.Round))
}

/** Where drivers of [color] want to go: a big sign with the colour's own shape on it. */
internal fun DrawScope.drawPlace(at: Offset, cell: Float, color: Int) {
    val s = cell * 0.47f
    drawRoundRect(Color(0x40000000), at + Offset(-s, -s * 0.8f), Size(s * 2, s * 2), CornerRadius(s * 0.45f))
    drawRoundRect(TownColors[color], at - Offset(s, s), Size(s * 2, s * 2), CornerRadius(s * 0.45f))
    drawRoundRect(Ink, at - Offset(s, s), Size(s * 2, s * 2), CornerRadius(s * 0.45f), style = Stroke(cell * 0.05f))
    drawSymbol(at, s * 0.6f, color, Ink)
}

/** Each colour's shape, so places can be told apart without the colours. */
private fun DrawScope.drawSymbol(at: Offset, r: Float, color: Int, ink: Color) {
    fun shape(points: Int, turn: Float, inner: Float = 1f) = drawPath(Path().apply {
        for (i in 0 until points) {
            val a = turn + 2 * PI.toFloat() * i / points
            val k = if (i % 2 == 1) inner else 1f
            val p = at + Offset(cos(a), sin(a)) * (r * k)
            if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y)
        }
        close()
    }, ink)
    val up = -PI.toFloat() / 2f
    when (color) {
        0 -> shape(10, up, 0.45f)
        1 -> drawCircle(ink, r * 0.8f, at)
        2 -> shape(3, up)
        3 -> shape(4, up)
        4 -> { drawLine(ink, at - Offset(r * 0.8f, 0f), at + Offset(r * 0.8f, 0f), r * 0.55f); drawLine(ink, at - Offset(0f, r * 0.8f), at + Offset(0f, r * 0.8f), r * 0.55f) }
        else -> drawCircle(ink, r * 0.62f, at, style = Stroke(r * 0.42f))
    }
}

/** A happy driver's car has no ring; an uneasy one's is amber, and red when they're about to give up. */
internal fun moodColor(temper: Float, left: Float) = when {
    left < 3f -> Angry
    temper < ShortcutState.HAPPY -> Uneasy
    else -> Color.White
}

internal fun DrawScope.drawCar(state: ShortcutState, car: ShortcutState.Car, view: TownView, time: Float) {
    if (car.to < 0) return // Still at home.
    val spot = state.spot(car)
    val at = view.at(spot.x, spot.y)
    val ahead = view.at(spot.x + spot.dx, spot.y + spot.dy) - at
    drawCar(at, ahead, view.cell, car.color, car.temper, car.left, time)
}

/** A car at [at] pointing along [ahead], with its driver's mood around it. */
internal fun DrawScope.drawCar(at: Offset, ahead: Offset, cell: Float, color: Int, temper: Float, left: Float, time: Float) {
    if (temper < ShortcutState.HAPPY) {
        val r = cell * if (left < 3f) 0.29f + 0.04f * sin(time * 12f) else 0.26f
        val mood = moodColor(temper, left)
        drawCircle(mood.copy(alpha = 0.25f), r, at)
        // The ring runs down as patience does.
        drawArc(mood, -90f, 360f * temper / ShortcutState.HAPPY, false, at - Offset(r, r), Size(r * 2, r * 2), style = Stroke(cell * 0.05f, cap = StrokeCap.Round))
    }
    rotate(atan2(ahead.y, ahead.x) * 180f / PI.toFloat(), at) {
        val l = cell * 0.34f
        val w = cell * 0.19f
        val corner = CornerRadius(w * 0.35f)
        drawRoundRect(Ink, at - Offset(l / 2 + cell * 0.02f, w / 2 + cell * 0.02f), Size(l + cell * 0.04f, w + cell * 0.04f), corner)
        drawRoundRect(TownColors[color], at - Offset(l / 2, w / 2), Size(l, w), corner)
        drawRoundRect(Ink.copy(alpha = 0.75f), at + Offset(l * 0.06f, -w * 0.36f), Size(l * 0.2f, w * 0.72f), CornerRadius(w * 0.12f))
        drawRoundRect(Ink.copy(alpha = 0.5f), at + Offset(-l * 0.36f, -w * 0.34f), Size(l * 0.12f, w * 0.68f), CornerRadius(w * 0.1f))
    }
}

internal fun DrawScope.drawEffect(e: ShortcutState.Effect, view: TownView, measurer: TextMeasurer) {
    val k = (e.age / ShortcutState.EFFECT_TIME).coerceIn(0f, 1f)
    val at = view.at(e.x, e.y)
    val cell = view.cell
    when (e.kind) {
        ShortcutState.EffectKind.ARRIVED ->
            drawWords(measurer, "+${e.points}", at - Offset(0f, cell * (0.5f + 0.6f * k)), cell * 0.38f, (if (e.points > 1) Color.White else Uneasy).copy(alpha = 1f - k))
        ShortcutState.EffectKind.HONK -> if (k < 0.7f)
            drawWords(measurer, "Honk!", at - Offset(0f, cell * (0.45f + 0.2f * k)), cell * 0.34f, Angry)
        ShortcutState.EffectKind.GAVE_UP -> {
            drawCircle(Angry.copy(alpha = 0.5f * (1f - k)), cell * (0.3f + 0.9f * k), at)
            drawCross(at, cell * 0.22f, Color.White.copy(alpha = 1f - k * k))
            drawWords(measurer, "Gave up!", at - Offset(0f, cell * (0.6f + 0.5f * k)), cell * 0.4f, Angry.copy(alpha = 1f - k * k))
        }
    }
}

internal fun DrawScope.drawCross(at: Offset, r: Float, color: Color) {
    drawLine(color, at - Offset(r, r), at + Offset(r, r), r * 0.45f, StrokeCap.Round)
    drawLine(color, at + Offset(-r, r), at + Offset(r, -r), r * 0.45f, StrokeCap.Round)
}

/** Text [size] pixels tall centred on [at], with a dark copy underneath to stay readable on grass. */
internal fun DrawScope.drawWords(measurer: TextMeasurer, text: String, at: Offset, size: Float, color: Color) {
    if (color.alpha < 0.02f) return
    fun measure(c: Color) = measurer.measure(text, TextStyle(color = c, fontSize = (size / density / fontScale).sp, fontWeight = FontWeight.Bold))
    val layout = measure(color)
    val p = at - Offset(layout.size.width / 2f, layout.size.height / 2f)
    if (color != Ink) drawText(measure(Color.Black.copy(alpha = 0.6f * color.alpha)), topLeft = p + Offset(size * 0.06f, size * 0.06f))
    drawText(layout, topLeft = p)
}

internal fun DrawScope.drawHeart(at: Offset, r: Float, color: Color) = drawPath(
    Path().apply {
        moveTo(at.x, at.y + r)
        cubicTo(at.x - r * 2f, at.y - r * 0.2f, at.x - r * 0.9f, at.y - r * 1.5f, at.x, at.y - r * 0.4f)
        cubicTo(at.x + r * 0.9f, at.y - r * 1.5f, at.x + r * 2f, at.y - r * 0.2f, at.x, at.y + r)
        close()
    },
    color,
)
