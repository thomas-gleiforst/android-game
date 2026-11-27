package com.thomasgleiforst.androidgame.hillrider

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Draws a car from its four physics points, already converted to screen pixels.
 * [ppm] is pixels per metre.
 */
fun DrawScope.drawCar(
    spec: CarSpec,
    rearWheel: Offset,
    frontWheel: Offset,
    rearRoof: Offset,
    frontRoof: Offset,
    wheelAngle: Float,
    ppm: Float,
) {
    val ax = frontRoof.x - rearRoof.x
    val ay = frontRoof.y - rearRoof.y
    val len = sqrt(ax * ax + ay * ay).coerceAtLeast(1e-3f)
    // Roof frame in screen space: x along the roof, "up" perpendicular to it.
    val ux = Offset(ax / len, ay / len)
    val up = Offset(ay / len, -ax / len)
    fun roof(p: P) = rearRoof + ux * (p.x * ppm) + up * (p.y * ppm)

    val bodyColor = Color(spec.body.color)
    // Struts from the body down to each wheel, so the suspension is visible.
    val strut = Color(0xFF37474F)
    drawLine(strut, roof(P(0f, -0.5f)), rearWheel, strokeWidth = ppm * 0.12f)
    drawLine(strut, roof(P(len / ppm, -0.5f)), frontWheel, strokeWidth = ppm * 0.12f)

    // Driver, then the body over their lower half.
    drawCircle(Color(0xFFFFCC80), radius = ppm * 0.26f, center = roof(P(len / ppm * 0.45f, 0.3f)))
    val shape = Path().apply {
        spec.body.shape.forEachIndexed { i, p ->
            val o = roof(p)
            if (i == 0) moveTo(o.x, o.y) else lineTo(o.x, o.y)
        }
        close()
    }
    drawPath(shape, bodyColor)
    drawPath(shape, Color(0x33000000), style = Stroke(width = ppm * 0.05f))
    // A window.
    val window = Path().apply {
        val a = roof(P(len / ppm * 0.62f, -0.05f))
        val b = roof(P(len / ppm * 0.92f, -0.05f))
        val c = roof(P(len / ppm * 0.98f, -0.4f))
        val d = roof(P(len / ppm * 0.62f, -0.4f))
        moveTo(a.x, a.y); lineTo(b.x, b.y); lineTo(c.x, c.y); lineTo(d.x, d.y); close()
    }
    drawPath(window, Color(0xAAB3E5FC))

    val r = spec.wheelRadius * ppm
    for (c in listOf(rearWheel, frontWheel)) drawWheel(spec.tire, c, r, wheelAngle)
}

private fun DrawScope.drawWheel(tire: Tire, c: Offset, r: Float, angle: Float) {
    val rubber = Color(tire.color)
    if (tire == Tire.OFFROAD) {
        // Chunky tread blocks around the rim.
        for (i in 0 until 10) {
            val a = -angle + i * (2 * PI.toFloat() / 10)
            drawCircle(rubber, radius = r * 0.16f, center = c + Offset(cos(a), sin(a)) * (r * 0.95f))
        }
    }
    drawCircle(rubber, radius = r, center = c)
    if (tire == Tire.SLICKS) drawCircle(Color(0xFFFFEB3B), radius = r * 0.92f, center = c, style = Stroke(width = r * 0.06f))
    val hub = if (tire == Tire.BOUNCY) Color(0xFFFFE0B2) else Color(0xFF90A4AE)
    drawCircle(hub, radius = r * 0.45f, center = c)
    for (k in 0 until 2) {
        val a = -angle + k * (PI.toFloat() / 2)
        val spoke = Offset(cos(a), sin(a)) * (r * 0.8f)
        drawLine(hub, c - spoke, c + spoke, strokeWidth = r * 0.14f)
    }
}

/** Draws [spec] at rest, centred on [center], for the garage. */
fun DrawScope.drawCarPreview(spec: CarSpec, center: Offset, ppm: Float) {
    val body = spec.body
    val r = spec.wheelRadius
    val height = r + maxOf(body.rearRoof.y, body.frontRoof.y)
    // World (metres, y up) to screen, with the car's bounding box centred.
    val ox = center.x - body.wheelbase / 2f * ppm
    val oy = center.y + height / 2f * ppm
    fun s(x: Float, y: Float) = Offset(ox + x * ppm, oy - y * ppm)
    drawCar(
        spec,
        rearWheel = s(0f, r),
        frontWheel = s(body.wheelbase, r),
        rearRoof = s(body.rearRoof.x, r + body.rearRoof.y),
        frontRoof = s(body.frontRoof.x, r + body.frontRoof.y),
        wheelAngle = 0f,
        ppm = ppm,
    )
}
