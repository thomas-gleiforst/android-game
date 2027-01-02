package com.thomasgleiforst.androidgame.underline

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import com.thomasgleiforst.androidgame.underline.UnderlineState.Kind
import kotlin.math.atan2
import kotlin.math.hypot

internal val UnderlineBack = Color(0xFF14171C)
internal val UnderlineGround = Color(0xFF1E232B)
internal val RiverColor = Color(0xFF29465B)
private val Ink = Color(0xFF1B2027)

/** Each line's colour. Strong, so they stand apart from the pale station colours. */
internal val lineColors = listOf(
    Color(0xFFE53950), Color(0xFF2F7DF6), Color(0xFF21A35B), Color(0xFFFF8A1F), Color(0xFF9B51E0), Color(0xFF12A5B5),
)

/** A kind's pale colour, on its stations and on the people who want to go there. */
internal fun kindColor(kind: Kind) = when (kind) {
    Kind.HOME -> Color(0xFFFFE08A)
    Kind.OFFICE -> Color(0xFFA9D0FF)
    Kind.SHOP -> Color(0xFFFFB3D1)
    Kind.PARK -> Color(0xFFB4E8A4)
}

/** A kind's shape, [r] pixels from its middle to its edge: house, tower block, shopping bag or tree. */
internal fun DrawScope.drawKind(kind: Kind, at: Offset, r: Float, color: Color) {
    when (kind) {
        Kind.HOME -> drawPath(
            Path().apply {
                moveTo(at.x, at.y - r); lineTo(at.x + r, at.y - r * 0.1f); lineTo(at.x + r * 0.72f, at.y - r * 0.1f)
                lineTo(at.x + r * 0.72f, at.y + r * 0.85f); lineTo(at.x - r * 0.72f, at.y + r * 0.85f)
                lineTo(at.x - r * 0.72f, at.y - r * 0.1f); lineTo(at.x - r, at.y - r * 0.1f); close()
            },
            color,
        )
        Kind.OFFICE -> drawRect(color, at - Offset(r * 0.52f, r * 0.95f), Size(r * 1.04f, r * 1.9f))
        Kind.SHOP -> {
            drawRoundRect(color, at + Offset(-r * 0.8f, -r * 0.35f), Size(r * 1.6f, r * 1.25f), CornerRadius(r * 0.2f))
            drawArc(color, 180f, 180f, false, at + Offset(-r * 0.4f, -r * 0.9f), Size(r * 0.8f, r), style = Stroke(r * 0.25f))
        }
        Kind.PARK -> {
            drawRect(color, at + Offset(-r * 0.15f, 0f), Size(r * 0.3f, r * 0.95f))
            drawCircle(color, r * 0.66f, at - Offset(0f, r * 0.3f))
        }
    }
}

/** A station [cell] pixels to a grid step. [ring] outlines it, to show where a line can be pulled from. */
internal fun DrawScope.drawStation(kind: Kind, at: Offset, cell: Float, ring: Color? = null) {
    if (ring != null) drawCircle(ring, cell * 0.46f, at, style = Stroke(cell * 0.06f))
    drawCircle(Ink, cell * 0.37f, at)
    drawCircle(kindColor(kind), cell * 0.33f, at)
    drawKind(kind, at, cell * 0.19f, Ink)
}

/** Track through [path], in pixels. */
internal fun DrawScope.drawTrack(path: List<Offset>, color: Color, cell: Float, width: Float = 0.16f) {
    if (path.size < 2) return
    val p = Path().apply { path.forEachIndexed { i, o -> if (i == 0) moveTo(o.x, o.y) else lineTo(o.x, o.y) } }
    drawPath(p, color, style = Stroke(cell * width, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

internal fun DrawScope.drawRiver(path: List<Offset>, cell: Float) = drawTrack(path, RiverColor, cell, 0.62f)

/** People waiting under a station at [at], each in the shape and colour of where they want to go. */
internal fun DrawScope.drawCrowd(kinds: List<Int>, at: Offset, cell: Float, stuck: (Int) -> Boolean = { false }) {
    val shown = kinds.take(CROWD_ROW * 3)
    if (shown.isEmpty()) return
    val step = cell * 0.25f
    // A dark plate keeps them readable on top of track.
    val wide = (minOf(CROWD_ROW, shown.size) + 0.3f) * step
    val tall = ((shown.size - 1) / CROWD_ROW * 1.1f + 1.25f) * step
    drawRoundRect(UnderlineGround.copy(alpha = 0.85f), at + Offset(-wide / 2f, cell * 0.56f - step * 0.62f), Size(wide, tall), CornerRadius(step * 0.4f))
    shown.forEachIndexed { i, k ->
        val row = i / CROWD_ROW
        val inRow = minOf(CROWD_ROW, shown.size - row * CROWD_ROW)
        val p = at + Offset((i % CROWD_ROW - (inRow - 1) / 2f) * step, cell * 0.56f + row * step * 1.1f)
        if (stuck(k)) drawCircle(Color(0xFFC62839), step * 0.54f, p)
        drawKind(Kind.entries[k], p, step * (if (stuck(k)) 0.34f else 0.42f), kindColor(Kind.entries[k]))
    }
}

internal const val CROWD_ROW = 6

/** A train heading along [dir] with its [riders] on board. */
internal fun DrawScope.drawTrain(color: Color, at: Offset, dir: Offset, riders: List<Int>, seats: Int, cell: Float, glow: Boolean = false) {
    val across = (seats + 1) / 2
    val long = cell * (0.16f + across * 0.2f)
    val wide = cell * 0.48f
    var angle = Math.toDegrees(atan2(dir.y.toDouble(), dir.x.toDouble())).toFloat()
    // Never upside down, so the people stay upright-ish.
    if (angle > 90f) angle -= 180f
    if (angle <= -90f) angle += 180f
    rotate(angle, at) {
        val corner = at - Offset(long / 2f, wide / 2f)
        if (glow) drawRoundRect(Color(0x66FFF59D), corner - Offset(cell * 0.1f, cell * 0.1f), Size(long + cell * 0.2f, wide + cell * 0.2f), CornerRadius(cell * 0.2f))
        drawRoundRect(color, corner, Size(long, wide), CornerRadius(cell * 0.12f))
        drawRoundRect(Color.White, corner, Size(long, wide), CornerRadius(cell * 0.12f), style = Stroke(cell * 0.045f))
        riders.take(seats).forEachIndexed { i, k ->
            val p = at + Offset((i / 2 - (across - 1) / 2f) * cell * 0.2f, (i % 2 - 0.5f) * cell * 0.2f)
            drawKind(Kind.entries[k], p, cell * 0.085f, kindColor(Kind.entries[k]))
        }
    }
}

/** Moves a path sideways by [by], keeping its corners sharp, so lines that share track run side by side. */
internal fun shift(path: List<Offset>, by: Float): List<Offset> {
    if (by == 0f || path.size < 2) return path
    val normals = path.zipWithNext().map { (a, b) ->
        val d = b - a
        val length = hypot(d.x, d.y)
        if (length == 0f) Offset.Zero else Offset(-d.y / length, d.x / length)
    }
    return path.mapIndexed { i, p ->
        val before = normals[maxOf(0, i - 1)]
        val after = normals[minOf(normals.lastIndex, i)]
        val sum = before + after
        p + sum * (2f * by / (sum.x * sum.x + sum.y * sum.y).coerceAtLeast(0.5f))
    }
}

/** The point [far] along [path] and the way it's heading there. */
internal fun along(path: List<Offset>, far: Float): Pair<Offset, Offset> {
    var left = far
    path.zipWithNext().forEachIndexed { i, (a, b) ->
        val length = (b - a).getDistance()
        if (left <= length || i == path.size - 2) {
            val k = if (length == 0f) 0f else (left / length).coerceIn(0f, 1f)
            return a + (b - a) * k to (b - a)
        }
        left -= length
    }
    return path.first() to Offset(1f, 0f)
}
