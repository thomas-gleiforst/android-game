package com.thomasgleiforst.androidgame.hillrider

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotateRad
import androidx.compose.ui.graphics.drawscope.translate
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

private val Outline = Color(0x55000000)
private val Skin = Color(0xFFFFCC80)
private val Helmet = Color(0xFFFFFFFF)
private val Metal = Color(0xFF90A4AE)

/**
 * Draws one non-wheel part centred on [c] (pixels), [s] pixels per grid square, upright.
 * Call inside a transform to lean it with the car.
 */
fun DrawScope.drawPart(placed: Placed, c: Offset, s: Float) {
    val part = placed.part
    val h = s / 2f
    val color = Color(part.color)
    val tl = Offset(c.x - h, c.y - h)
    val full = Size(s, s)
    when (part) {
        Part.BLOCK -> {
            drawRect(color, tl, full)
            drawRect(Outline, tl, full, style = Stroke(s * 0.06f))
            drawCircle(Color(0x33000000), s * 0.05f, c + Offset(-h * 0.6f, -h * 0.6f))
            drawCircle(Color(0x33000000), s * 0.05f, c + Offset(h * 0.6f, h * 0.6f))
        }
        Part.WEDGE -> {
            val path = Path()
            placed.wedgeCorners().forEachIndexed { i, p ->
                val o = Offset(c.x + p.x / Part.CELL * s, c.y - p.y / Part.CELL * s)
                if (i == 0) path.moveTo(o.x, o.y) else path.lineTo(o.x, o.y)
            }
            path.close()
            drawPath(path, color)
            drawPath(path, Outline, style = Stroke(s * 0.06f))
        }
        Part.STRUT -> {
            val w = s * 0.09f
            val a = tl + Offset(w, w)
            val b = Offset(c.x + h - w, c.y + h - w)
            drawRect(color, a, Size(b.x - a.x, b.y - a.y), style = Stroke(w))
            drawLine(color, a, b, w)
            drawLine(color, Offset(a.x, b.y), Offset(b.x, a.y), w)
        }
        Part.SEAT -> {
            // Seat base and back, then the driver.
            drawRect(color, Offset(c.x - h, c.y + h * 0.2f), Size(s, h * 0.8f))
            drawRect(color, Offset(c.x - h, c.y - h * 0.6f), Size(s * 0.22f, h * 1.6f))
            drawRect(Color(0xFF3949AB), Offset(c.x - h * 0.4f, c.y - h * 0.3f), Size(s * 0.5f, h * 0.6f))
            drawCircle(Skin, s * 0.24f, Offset(c.x + h * 0.05f, c.y - h * 0.65f))
            drawArc(Helmet, 180f, 180f, true, Offset(c.x + h * 0.05f - s * 0.26f, c.y - h * 0.65f - s * 0.26f), Size(s * 0.52f, s * 0.52f))
            drawCircle(Color(0xFF263238), s * 0.04f, Offset(c.x + h * 0.3f, c.y - h * 0.6f))
        }
        Part.ENGINE, Part.TURBO -> {
            drawRoundRect(color, tl, full, CornerRadius(s * 0.1f))
            for (i in 0 until 3) {
                val x = c.x - h * 0.6f + i * h * 0.6f
                drawLine(Color(0xFF37474F), Offset(x, c.y - h * 0.65f), Offset(x, c.y + h * 0.65f), s * 0.12f)
            }
            if (part == Part.TURBO) {
                drawCircle(Color(0xFFFFB300), s * 0.16f, c + Offset(h * 0.55f, -h * 0.55f))
                drawCircle(Color(0xFF6A1B9A), s * 0.08f, c + Offset(h * 0.55f, -h * 0.55f))
            }
        }
        Part.TANK -> {
            drawRoundRect(color, Offset(c.x - h * 0.9f, c.y - h * 0.75f), Size(s * 0.9f, s * 0.85f), CornerRadius(s * 0.15f))
            drawRect(Color(0xFFE65100), Offset(c.x - h * 0.9f, c.y - h * 0.1f), Size(s * 0.9f, s * 0.12f))
            drawRect(Color(0xFF424242), Offset(c.x + h * 0.25f, c.y - h * 0.98f), Size(s * 0.2f, s * 0.14f))
        }
        Part.THROTTLE -> {
            // A dial with a needle.
            drawRoundRect(Color(0xFF263238), tl, full, CornerRadius(s * 0.1f))
            drawArc(color, 180f, 180f, false, Offset(c.x - h * 0.7f, c.y - h * 0.5f), Size(s * 0.7f, s * 0.7f), style = Stroke(s * 0.1f))
            drawLine(Color.White, c + Offset(0f, h * 0.2f), c + Offset(h * 0.4f, -h * 0.35f), s * 0.07f)
            drawCircle(color, s * 0.08f, c + Offset(0f, h * 0.2f))
        }
        Part.SNOW_CHAINS -> {
            // A coil of chain links.
            drawRoundRect(Color(0xFF263238), tl, full, CornerRadius(s * 0.1f))
            for (i in 0 until 3) for (j in 0 until 2) {
                val o = c + Offset((j - 0.5f) * s * 0.36f, (i - 1) * s * 0.26f)
                val turned = (i + j) % 2 == 0
                val w = if (turned) s * 0.3f else s * 0.16f
                val hh = if (turned) s * 0.16f else s * 0.24f
                drawOval(color, Offset(o.x - w / 2f, o.y - hh / 2f), Size(w, hh), style = Stroke(s * 0.06f))
            }
        }
        Part.REVERSE_GEAR -> {
            // A gearbox: a cog with an R on it.
            drawRoundRect(Color(0xFF263238), tl, full, CornerRadius(s * 0.1f))
            for (i in 0 until 8) {
                val a = i * PI.toFloat() / 4f
                drawLine(color, c, c + Offset(cos(a), sin(a)) * (s * 0.42f), s * 0.12f)
            }
            drawCircle(color, s * 0.3f, c)
            val r = s * 0.11f
            drawLine(Color.White, c + Offset(-r * 0.7f, r * 1.2f), c + Offset(-r * 0.7f, -r * 1.2f), s * 0.06f)
            drawArc(Color.White, -90f, 180f, false, c + Offset(-r * 1.2f, -r * 1.2f), Size(r * 1.6f, r * 1.2f), style = Stroke(s * 0.06f))
            drawLine(Color.White, c + Offset(-r * 0.1f, 0f), c + Offset(r * 0.6f, r * 1.2f), s * 0.06f)
        }
        Part.DISC_BRAKES -> {
            // A drilled brake disc gripped by an orange caliper.
            drawRoundRect(Color(0xFF263238), tl, full, CornerRadius(s * 0.1f))
            drawCircle(Metal, s * 0.4f, c)
            drawCircle(Color(0xFF546E7A), s * 0.14f, c)
            for (i in 0 until 6) {
                val a = i * PI.toFloat() / 3f
                drawCircle(Color(0xFF455A64), s * 0.04f, c + Offset(cos(a), sin(a)) * (s * 0.27f))
            }
            drawRoundRect(color, Offset(c.x + h * 0.35f, c.y - h * 0.55f), Size(s * 0.24f, s * 0.55f), CornerRadius(s * 0.06f))
        }
        Part.GYRO -> {
            drawRoundRect(Color(0xFF263238), tl, full, CornerRadius(s * 0.1f))
            drawCircle(color, s * 0.34f, c, style = Stroke(s * 0.08f))
            drawCircle(color, s * 0.12f, c)
        }
        Part.FLEX -> {
            // Two plates joined by a pin, with a spring across the gap.
            drawRect(color, Offset(c.x - h, c.y - h * 0.6f), Size(s * 0.38f, s * 0.6f))
            drawRect(color, Offset(c.x + h * 0.24f, c.y - h * 0.6f), Size(s * 0.38f, s * 0.6f))
            drawCoil(Offset(c.x - h * 0.3f, c.y - h * 0.75f), Offset(c.x + h * 0.3f, c.y - h * 0.75f), s * 0.25f)
            drawCircle(Color(0xFF37474F), s * 0.2f, c)
            drawCircle(Metal, s * 0.1f, c)
            // Dots show the setting: one for floppy up to four for stiff.
            val dots = Blueprint.flex(placed).strength
            for (i in 0 until dots) {
                val x = c.x + (i - (dots - 1) / 2f) * s * 0.2f
                drawCircle(Color(0xFF37474F), s * 0.06f, Offset(x, c.y + h * 0.75f))
            }
        }
        Part.SPRING -> {
            drawRect(Color(0xFF455A64), Offset(c.x - h, c.y - h), Size(s, s * 0.18f))
            drawCoil(Offset(c.x, c.y - h), Offset(c.x, c.y + h), s * 0.5f)
        }
        else -> Unit
    }
}

/** A zigzag spring from [a] to [b], [width] pixels across. */
fun DrawScope.drawCoil(a: Offset, b: Offset, width: Float) {
    val dx = b.x - a.x
    val dy = b.y - a.y
    val len = hypot(dx, dy).coerceAtLeast(1f)
    val nx = -dy / len * width / 2f
    val ny = dx / len * width / 2f
    val turns = 6
    var prev = a
    for (i in 1..turns * 2) {
        val t = i / (turns * 2f + 1f)
        val side = if (i % 2 == 0) -1f else 1f
        val p = Offset(a.x + dx * t + nx * side, a.y + dy * t + ny * side)
        drawLine(Color(Part.SPRING.color), prev, p, width * 0.18f, cap = StrokeCap.Round)
        prev = p
    }
    drawLine(Color(Part.SPRING.color), prev, b, width * 0.18f, cap = StrokeCap.Round)
}

/** A wheel of [part] at [c], [r] pixels in radius, turned by [angle] radians. */
fun DrawScope.drawWheel(part: Part, c: Offset, r: Float, angle: Float, chained: Boolean = false) {
    val rubber = Color(part.color)
    if (part == Part.OFFROAD_WHEEL || part == Part.MONSTER_WHEEL) {
        // Chunky tread blocks around the rim.
        val n = if (part == Part.MONSTER_WHEEL) 14 else 10
        for (i in 0 until n) {
            val a = -angle + i * (2 * PI.toFloat() / n)
            drawCircle(rubber, radius = r * 0.15f, center = c + Offset(cos(a), sin(a)) * (r * 0.95f))
        }
    }
    drawCircle(rubber, radius = r, center = c)
    if (part == Part.TRACK_TIRE) {
        // A red stripe round the sidewall of a low-profile slick.
        drawCircle(Color(0xFFE53935), radius = r * 0.78f, center = c, style = Stroke(r * 0.07f))
    }
    val hub = if (part == Part.MONSTER_WHEEL) Color(0xFFFFC107) else Metal
    drawCircle(hub, radius = r * 0.45f, center = c)
    for (k in 0 until 2) {
        val a = -angle + k * (PI.toFloat() / 2)
        val spoke = Offset(cos(a), sin(a)) * (r * 0.8f)
        drawLine(hub, c - spoke, c + spoke, strokeWidth = r * 0.14f)
    }
    drawCircle(Color(0xFF37474F), radius = r * 0.12f, center = c)
    if (chained) {
        // Chain links across the tyre.
        val links = 8
        for (i in 0 until links) {
            val a = -angle + i * (2 * PI.toFloat() / links)
            val dir = Offset(cos(a), sin(a))
            drawLine(Color(Part.SNOW_CHAINS.color), c + dir * (r * 0.7f), c + dir * (r * 1.02f), r * 0.1f, cap = StrokeCap.Round)
        }
        drawCircle(Color(Part.SNOW_CHAINS.color), radius = r * 0.98f, center = c, style = Stroke(r * 0.06f))
    }
}

/** A run of tread squares: a belt around road wheels at [centres]. */
fun DrawScope.drawTread(centres: List<Offset>, r: Float, angle: Float) {
    if (centres.isEmpty()) return
    val first = centres.first()
    val last = centres.last()
    drawLine(Color(0xFF1B1B1B), first, last, r * 2f, cap = StrokeCap.Round)
    drawLine(Color(0xFF37474F), first, last, r * 1.4f, cap = StrokeCap.Round)
    for (c in centres) {
        drawCircle(Color(0xFF263238), r * 0.62f, c)
        val a = -angle
        val spoke = Offset(cos(a), sin(a)) * (r * 0.5f)
        drawLine(Metal, c - spoke, c + spoke, r * 0.16f)
        drawCircle(Metal, r * 0.18f, c)
    }
    // Lugs that run around the belt as it turns.
    val dx = last.x - first.x
    val dy = last.y - first.y
    val len = hypot(dx, dy)
    if (len > 1f) {
        val ux = dx / len
        val uy = dy / len
        val gap = r * 0.9f
        val shift = ((-angle * r) % gap + gap) % gap
        var d = shift
        while (d < len) {
            for (side in listOf(-1f, 1f)) {
                // Top runs forward, bottom backward.
                val along = if (side < 0) d else len - d
                val p = Offset(first.x + ux * along - uy * r * 0.85f * side, first.y + uy * along + ux * r * 0.85f * side)
                drawCircle(Color(0xFF616161), r * 0.14f, p)
            }
            d += gap
        }
    }
}

/** Runs of tread squares that sit side by side in a row, each as a list in order. */
fun treadRuns(parts: List<Placed>): List<List<Placed>> {
    val runs = mutableListOf<MutableList<Placed>>()
    for (p in parts.filter { it.part == Part.TREAD }.sortedWith(compareBy({ it.row }, { it.col }))) {
        val run = runs.lastOrNull()
        val prev = run?.lastOrNull()
        if (prev != null && prev.row == p.row && prev.col == p.col - 1) run.add(p) else runs += mutableListOf(p)
    }
    return runs
}

/**
 * Draws the car driving: body parts lean with the rigid body, sprung wheels hang on their
 * coils. [sx]/[sy] convert world metres to pixels; [ppm] is pixels per metre.
 */
fun DrawScope.drawCar(state: HillRiderState, sx: (Float) -> Float, sy: (Float) -> Float, ppm: Float) {
    val car = state.car
    val s = Part.CELL * ppm
    val hubOf = car.hubs.withIndex().associate { it.value.placed to it.index }
    fun hubAt(i: Int) = Offset(sx(state.hubX(i)), sy(state.hubY(i)))

    // Coils from each spring down to its wheel.
    val springsInUse = mutableSetOf<Pair<Int, Int>>()
    car.hubs.forEachIndexed { i, hub ->
        val axis = hub.axis ?: return@forEachIndexed
        val spring = P(hub.rest.x + axis.x * Part.CELL, hub.rest.y + axis.y * Part.CELL)
        springsInUse += (hub.placed.col + axis.x.toInt()) to (hub.placed.row + axis.y.toInt())
        drawCoil(Offset(sx(state.worldX(hub.seg, spring)), sy(state.worldY(hub.seg, spring))), hubAt(i), s * 0.5f)
    }

    // Each rigid segment leans on its own.
    car.segments.forEachIndexed { b, seg ->
        translate(sx(state.segmentX(b)), sy(state.segmentY(b))) {
            rotateRad(-state.segmentAngle(b), pivot = Offset.Zero) {
                for (contact in seg.body) {
                    val p = contact.placed
                    val c = Offset((p.center.x - seg.com.x) * ppm, -(p.center.y - seg.com.y) * ppm)
                    if (p.part == Part.SPRING && (p.col to p.row) in springsInUse) {
                        drawRect(Color(0xFF455A64), Offset(c.x - s / 2f, c.y - s / 2f), Size(s, s * 0.3f))
                    } else {
                        drawPart(p, c, s)
                    }
                }
            }
        }
    }
    // The flex joints' pins, over both sides.
    for (hinge in car.hinges) {
        val c = Offset(sx(state.worldX(hinge.a, hinge.pinA)), sy(state.worldY(hinge.a, hinge.pinA)))
        drawCircle(Color(0xFF37474F), s * 0.2f, c)
        drawCircle(Metal, s * 0.1f, c)
    }

    for (run in treadRuns(car.hubs.map { it.placed })) {
        val idx = run.mapNotNull { hubOf[it] }
        drawTread(idx.map(::hubAt), Part.TREAD.radius * ppm, idx.firstOrNull()?.let { state.hubSpin[it] } ?: 0f)
    }
    car.hubs.forEachIndexed { i, hub ->
        if (hub.part.isWheel) drawWheel(hub.part, hubAt(i), hub.radius * ppm, state.hubSpin[i], hub.chained)
    }
}

/**
 * Draws a design as built, [s] pixels per grid square, with the grid's bottom-left corner at
 * [origin]. [loose] parts are tinted red.
 */
fun DrawScope.drawDesign(design: Design, origin: Offset, s: Float, loose: Set<Placed> = emptySet()) {
    fun centre(p: Placed) = Offset(origin.x + (p.col + 0.5f) * s, origin.y - (p.row + 0.5f) * s)
    for (p in design.parts) if (!p.part.rolls) drawPart(p, centre(p), s)
    for (run in treadRuns(design.parts)) drawTread(run.map(::centre), Part.TREAD.radius / Part.CELL * s, 0f)
    for (p in design.parts) if (p.part.isWheel) drawWheel(p.part, centre(p), p.part.radius / Part.CELL * s, 0f, p.chained)
    for (p in loose) {
        val c = centre(p)
        drawRect(Color(0x88FF1744), Offset(c.x - s / 2f, c.y - s / 2f), Size(s, s))
    }
}
