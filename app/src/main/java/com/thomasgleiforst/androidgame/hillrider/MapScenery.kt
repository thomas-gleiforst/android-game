package com.thomasgleiforst.androidgame.hillrider

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Drawing for the newer maps: moon sky, fairground, coaster track, cave roof and darkness. */

/** Sky colours at [x]: on a combination map they fade from one section's to the next. */
internal fun skyAt(map: HillMap, x: Float): Pair<Color, Color> {
    val zones = map.zones(x - SKY_FADE, x + SKY_FADE)
    val a = zones.first().map
    if (zones.size == 1) return Color(a.sky) to Color(a.horizon)
    val b = zones[1].map
    val t = ((x - zones[1].from + SKY_FADE) / (2 * SKY_FADE)).coerceIn(0f, 1f)
    return lerp(Color(a.sky), Color(b.sky), t) to lerp(Color(a.horizon), Color(b.horizon), t)
}

private const val SKY_FADE = 25f

/** Stars and a far-off Earth over the moon. */
internal fun DrawScope.drawMoonSky(camX: Float, ppm: Float) {
    val shift = camX * ppm * 0.02f
    for (i in 0 until 90) {
        val seed = i * 7919
        val fx = ((seed % 997) / 997f * size.width * 1.5f - shift).mod(size.width)
        val fy = (seed % 787) / 787f * size.height * 0.7f
        drawCircle(Color(if (seed % 3 == 0) 0xFFFFFFFF else 0x99FFFFFF), radius = 1.2f + (seed % 3), center = Offset(fx, fy))
    }
    val earth = Offset(size.width * 0.8f, size.height * 0.16f)
    val r = min(size.width, size.height) * 0.07f
    drawCircle(Color(0xFF2F6FD6), r, earth)
    drawCircle(Color(0xFF4CAF50), r * 0.45f, earth + Offset(-r * 0.25f, -r * 0.2f))
    drawCircle(Color(0xFF4CAF50), r * 0.3f, earth + Offset(r * 0.4f, r * 0.35f))
    drawCircle(Color(0x66FFFFFF), r * 0.5f, earth + Offset(r * 0.1f, r * 0.55f))
    // The night side.
    drawArc(Color(0x88000000), 300f, 180f, useCenter = true, topLeft = earth - Offset(r, r), size = Size(2 * r, 2 * r))
}

/** Ferris wheels and strings of lights behind the roller coaster. */
internal fun DrawScope.drawFairground(camX: Float, ppm: Float) {
    val t = (System.nanoTime() / 1_000_000L % 1_000_000L) / 1000f
    val base = size.height * 0.68f
    val unit = ppm * 9f
    val shift = camX * ppm * 0.12f
    val first = floor(shift / unit).toInt() - 1
    for (i in first until first + (size.width / unit).toInt() + 3) {
        val seed = ((i * 2654435761L) ushr 9).toInt() and 0x7FFF
        val cx = i * unit - shift + unit * 0.5f
        if (seed % 3 == 0) {
            // A Ferris wheel, turning slowly.
            val r = unit * 0.42f
            val hub = Offset(cx, base - r - unit * 0.08f)
            val frame = Color(0xFF6A4C93)
            drawLine(frame, Offset(cx - r * 0.5f, base), hub, strokeWidth = ppm * 0.12f)
            drawLine(frame, Offset(cx + r * 0.5f, base), hub, strokeWidth = ppm * 0.12f)
            drawCircle(frame, r, hub, style = Stroke(ppm * 0.1f))
            for (k in 0 until 8) {
                val a = t * 0.2f + k * PI.toFloat() / 4f
                val end = hub + Offset(cos(a) * r, sin(a) * r)
                drawLine(frame, hub, end, strokeWidth = ppm * 0.05f)
                drawCircle(Color(LIGHTS[(k + seed) % LIGHTS.size]), ppm * 0.16f, end)
            }
        } else {
            // A striped tent.
            val w = unit * 0.5f
            val h = unit * 0.3f
            val tent = Path().apply {
                moveTo(cx - w / 2, base); lineTo(cx - w / 2, base - h * 0.5f); lineTo(cx, base - h)
                lineTo(cx + w / 2, base - h * 0.5f); lineTo(cx + w / 2, base); close()
            }
            drawPath(tent, Color(if (seed % 2 == 0) 0xFF8E3B5E else 0xFF3B5E8E))
            drawLine(Color(0x55FFFFFF), Offset(cx, base - h), Offset(cx, base), strokeWidth = ppm * 0.15f)
        }
    }
    drawRect(Color(0xFF3A2A55), Offset(0f, base), Size(size.width, size.height - base))
    // A string of twinkling lights along the horizon.
    for (k in 0..(size.width / (ppm * 0.8f)).toInt()) {
        val on = ((t * 3f).toInt() + k) % 3 != 0
        if (on) drawCircle(Color(LIGHTS[k % LIGHTS.size]), ppm * 0.07f, Offset(k * ppm * 0.8f - (shift * 2f) % (ppm * 0.8f), base - ppm * 0.15f))
    }
}

private val LIGHTS = longArrayOf(0xFFFFEB3B, 0xFFFF5252, 0xFF69F0AE, 0xFF40C4FF, 0xFFFF80AB)

/**
 * Coaster track from [from] to [to]: white scaffolding under red rails with sleepers, and a
 * chain up each lift.
 */
internal fun DrawScope.drawCoasterTrack(map: HillMap, from: Float, to: Float, ppm: Float, sx: (Float) -> Float, sy: (Float) -> Float) {
    val scaffold = Color(0x55FFFFFF)
    var x = ceil(from / 2f) * 2f
    while (x <= to) {
        // Which way each brace slants is fixed to the post's place in the world, not its place
        // on screen; otherwise the whole zigzag flipped every 2 m the camera moved.
        val up = floor(x / 2f + 0.5f).toInt() % 2 == 0
        val h = map.height(x)
        drawLine(scaffold, Offset(sx(x), sy(h - 0.3f)), Offset(sx(x), size.height), strokeWidth = ppm * 0.06f)
        val next = x + 2f
        if (next <= to) {
            val hn = map.height(next)
            val a = if (up) h - 3f else h - 0.6f
            val b = if (up) hn - 0.6f else hn - 3f
            drawLine(scaffold, Offset(sx(x), sy(a)), Offset(sx(next), sy(b)), strokeWidth = ppm * 0.04f)
        }
        x = next
    }
    // Sleepers.
    x = ceil(from / 0.7f) * 0.7f
    while (x <= to) {
        val h = map.height(x)
        drawLine(Color(0xFF4E342E), Offset(sx(x), sy(h + 0.1f)), Offset(sx(x), sy(h - 0.35f)), strokeWidth = ppm * 0.12f)
        x += 0.7f
    }
}

/**
 * What goes over the coaster's rails from [from] to [to]: lift hills in steel grey with
 * yellow and black sleepers and a crawling chain, so they stand out from the hills you drive,
 * and the loops.
 */
internal fun DrawScope.drawCoasterRide(map: HillMap, from: Float, to: Float, ppm: Float, sx: (Float) -> Float, sy: (Float) -> Float) {
    val t = (System.nanoTime() / 1_000_000L % 100_000L) / 1000f
    var x = floor(from / 0.25f) * 0.25f
    while (x <= to) {
        if (map.liftAt(x)) {
            val h = map.height(x)
            val h2 = map.height(x + 0.25f)
            drawLine(Color(0xFF90A4AE), Offset(sx(x), sy(h)), Offset(sx(x + 0.25f), sy(h2)), strokeWidth = ppm * 0.4f)
            // Hazard-striped sleepers every half metre, fixed to the world.
            val k = floor(x / 0.5f + 0.5f).toInt()
            if (abs(x - k * 0.5f) < 0.01f) {
                drawLine(
                    Color(if (k % 2 == 0) 0xFFFFC107 else 0xFF212121),
                    Offset(sx(x), sy(h + 0.15f)), Offset(sx(x), sy(h - 0.45f)), strokeWidth = ppm * 0.16f,
                )
            }
        }
        x += 0.25f
    }
    // The chain: dark links that crawl uphill at the lift's speed.
    val crawl = (t * HillRiderState.LIFT_SPEED) % 0.5f
    x = floor(from / 0.5f) * 0.5f + crawl
    while (x <= to) {
        if (map.liftAt(x)) {
            drawLine(
                Color(0xFF263238),
                Offset(sx(x - 0.15f), sy(map.height(x - 0.15f) + 0.14f)), Offset(sx(x + 0.15f), sy(map.height(x + 0.15f) + 0.14f)),
                strokeWidth = ppm * 0.1f,
            )
        }
        x += 0.5f
    }
    for (l in map.loops(from - 10f, to + 10f)) {
        val c = Offset(sx(l.cx), sy(l.cy))
        val ground = map.height(l.cx)
        // Two legs holding the loop up.
        for (side in listOf(-1f, 1f)) {
            drawLine(
                Color(0x88FFFFFF), Offset(sx(l.cx + side * l.r * 0.7f), sy(l.cy)),
                Offset(sx(l.cx + side * l.r * 1.1f), sy(ground)), strokeWidth = ppm * 0.12f,
            )
        }
        // Sleepers round the loop, then the rails on the inside where the wheels run.
        for (k in 0 until 32) {
            val a = k * PI.toFloat() / 16f
            val ca = cos(a)
            val sa = sin(a)
            drawLine(
                Color(0xFF4E342E),
                c + Offset(ca * l.r * ppm, -sa * l.r * ppm), c + Offset(ca * (l.r + 0.45f) * ppm, -sa * (l.r + 0.45f) * ppm),
                strokeWidth = ppm * 0.12f,
            )
        }
        drawCircle(Color(0xFFE53935), radius = l.r * ppm, center = c, style = Stroke(ppm * 0.3f))
        drawCircle(Color(0xFFFF8A80), radius = (l.r + 0.2f) * ppm, center = c, style = Stroke(ppm * 0.06f))
    }
}

/** The rocky cave roof from [from] to [to], with a few glowing crystals. */
internal fun DrawScope.drawCaveRoof(map: HillMap, from: Float, to: Float, ppm: Float, sx: (Float) -> Float, sy: (Float) -> Float) {
    val step = 0.25f
    val end = to - 0.01f
    if (end <= from) return
    val roof = Path()
    roof.moveTo(sx(from), sy(map.ceiling(from)))
    var x = (floor(from / step) + 1f) * step
    while (x < end) {
        roof.lineTo(sx(x), sy(map.ceiling(x)))
        x += step
    }
    roof.lineTo(sx(end), sy(map.ceiling(end)))
    val edge = Path().apply { addPath(roof) }
    roof.lineTo(sx(end), 0f)
    roof.lineTo(sx(from), 0f)
    roof.close()
    drawPath(roof, Color(0xFF2B211B))
    drawPath(edge, Color(0xFF5D4E42), style = Stroke(width = ppm * 0.3f))
    // Crystals hanging from the roof here and there.
    var c = floor(from / 6f) * 6f
    while (c < end) {
        val seed = ((c.toInt() * 2654435761L) ushr 9).toInt() and 0x7FFF
        if (seed % 3 == 0 && c > from) {
            val top = map.ceiling(c)
            val gem = ppm * (0.18f + (seed % 4) * 0.05f)
            val shape = Path().apply {
                moveTo(sx(c), sy(top) - ppm * 0.05f)
                lineTo(sx(c) + gem * 0.5f, sy(top) + gem)
                lineTo(sx(c), sy(top) + gem * 2.2f)
                lineTo(sx(c) - gem * 0.5f, sy(top) + gem)
                close()
            }
            drawPath(shape, Color(if (seed % 2 == 0) 0xFF4DD0E1 else 0xFFB388FF))
        }
        c += 6f
    }
}

/** Darkness around the car's headlights, deeper the further into a cave it is. */
internal fun DrawScope.drawCaveDark(state: HillRiderState, ppm: Float, sx: (Float) -> Float, sy: (Float) -> Float) {
    val x = state.carX
    if (!state.map.ceiling(x).isFinite()) return
    val zone = state.map.zones(x, x).first()
    val depth = min((x - zone.from) / 25f, (zone.to - x) / 25f).coerceIn(0f, 1f)
    if (depth <= 0f) return
    val centre = Offset(sx(x + 1.5f), sy(state.carY))
    val radius = max(size.width, size.height) * 0.75f
    val dark = Color.Black.copy(alpha = 0.85f * depth)
    drawRect(
        Brush.radialGradient(
            0f to Color.Transparent,
            (ppm * 4f / radius).coerceAtMost(0.9f) to Color.Transparent,
            (ppm * 9f / radius).coerceAtMost(0.95f) to dark,
            1f to dark,
            center = centre,
            radius = radius,
        ),
    )
}

/** A signpost where each section of a combination map starts, naming the ground ahead. */
internal fun DrawScope.drawSectionSigns(
    map: HillMap,
    measurer: TextMeasurer,
    left: Float,
    right: Float,
    ppm: Float,
    sx: (Float) -> Float,
    sy: (Float) -> Float,
) {
    if (!map.mixed) return
    // The sign stands before the section it names, so look past the right edge for sections
    // starting just off screen: otherwise the sign would pop in late.
    for (z in map.zones(left, right + SIGN_LEAD + SIGN_MARGIN)) {
        val post = z.from - SIGN_LEAD
        if (z.from <= 0f || post < left - SIGN_MARGIN || post > right + SIGN_MARGIN) continue
        val gy = map.height(post)
        drawLine(Color(0xFF5D4037), Offset(sx(post), sy(gy)), Offset(sx(post), sy(gy + 2.4f)), strokeWidth = ppm * 0.12f)
        val text = measurer.measure(
            z.map.title,
            TextStyle(color = Color.White, fontSize = (ppm * 0.42f).toSp(), fontWeight = FontWeight.Bold),
        )
        val w = text.size.width + ppm * 0.4f
        val h = text.size.height + ppm * 0.2f
        val topLeft = Offset(sx(post) - w / 2f, sy(gy + 2.4f) - h)
        drawRoundRect(Color(z.map.top), topLeft, Size(w, h), CornerRadius(ppm * 0.12f))
        drawRoundRect(Color(0xCC263238), topLeft + Offset(ppm * 0.06f, ppm * 0.06f), Size(w - ppm * 0.12f, h - ppm * 0.12f), CornerRadius(ppm * 0.1f))
        drawText(text, topLeft = topLeft + Offset(ppm * 0.2f, ppm * 0.1f))
    }
}

/** How far before a section its sign stands. */
private const val SIGN_LEAD = 6f
/** Half a sign's width and more, so it slides in from off screen rather than appearing. */
private const val SIGN_MARGIN = 4f
