package com.thomasgleiforst.androidgame.tutorial

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * One page of a game's tutorial: a short animated picture with a title and a few words.
 * [draw] paints the picture [t] seconds into a loop that lasts [seconds].
 */
class TutorialStep(
    val title: String,
    val text: String,
    val seconds: Float = 4f,
    val draw: Stage.(t: Float) -> Unit,
)

/**
 * The little stage tutorial pictures are drawn on. Positions and sizes are in units: the stage
 * is [W] units wide and [H] tall whatever the screen size. [px] and [u] convert to pixels for
 * the games' own drawing functions.
 */
class Stage(private val scope: DrawScope, val measurer: TextMeasurer) : DrawScope by scope {
    /** Pixels per unit. */
    val u = minOf(scope.size.width / W, scope.size.height / H)
    private val left = (scope.size.width - W * u) / 2f
    private val top = (scope.size.height - H * u) / 2f

    fun px(x: Float, y: Float) = Offset(left + x * u, top + y * u)

    /** A rounded box with its top left corner at [x], [y]. Outlined when [outline] is above 0. */
    fun box(x: Float, y: Float, w: Float, h: Float, color: Color, round: Float = 1.5f, outline: Float = 0f) {
        val r = CornerRadius(round * u)
        if (outline > 0f) drawRoundRect(color, px(x, y), Size(w * u, h * u), r, style = Stroke(outline * u))
        else drawRoundRect(color, px(x, y), Size(w * u, h * u), r)
    }

    fun disc(x: Float, y: Float, r: Float, color: Color, outline: Float = 0f) {
        if (outline > 0f) drawCircle(color, r * u, px(x, y), style = Stroke(outline * u))
        else drawCircle(color, r * u, px(x, y))
    }

    fun line(x1: Float, y1: Float, x2: Float, y2: Float, color: Color, width: Float = 1f) =
        drawLine(color, px(x1, y1), px(x2, y2), width * u, StrokeCap.Round)

    /** Draws [block] turned [degrees] clockwise about [x], [y]. */
    fun turned(degrees: Float, x: Float, y: Float, block: Stage.() -> Unit) {
        val stage = this
        scope.rotate(degrees, px(x, y)) { stage.block() }
    }

    /** Fills the picture with the game's own background colour. */
    fun backdrop(color: Color) = drawRect(color)

    /** Text centred on [x], [y], [size] units tall whatever the phone's font size setting. [fromLeft] starts it at [x] instead. */
    fun label(text: String, x: Float, y: Float, size: Float, color: Color = Color.White, bold: Boolean = true, fromLeft: Boolean = false) {
        val alpha = color.alpha
        if (alpha <= 0.01f) return
        val layout = measurer.measure(
            text,
            TextStyle(
                color = color,
                fontSize = (size * u / density / fontScale).sp,
                fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
            ),
        )
        drawText(layout, topLeft = px(x, y) - Offset(if (fromLeft) 0f else layout.size.width / 2f, layout.size.height / 2f))
    }

    /** A fingertip at [x], [y]. While [down] it's solid with a ring around it. */
    fun finger(x: Float, y: Float, down: Boolean) {
        if (down) disc(x, y, 5.2f, Color(0x99FFFFFF), outline = 0.7f)
        disc(x, y, 3.4f, Color.White.copy(alpha = if (down) 0.85f else 0.4f))
        disc(x, y, 3.4f, Color(0x99000000), outline = 0.4f)
    }

    companion object {
        const val W = 100f
        const val H = 60f
    }
}

/** How far [t] has got from [from] to [to], as 0 to 1. */
internal fun part(t: Float, from: Float, to: Float) = ((t - from) / (to - from)).coerceIn(0f, 1f)

/** Like [part], but starting and stopping gently. */
internal fun ease(t: Float, from: Float, to: Float) = part(t, from, to).let { it * it * (3f - 2f * it) }

internal fun mix(a: Float, b: Float, k: Float) = a + (b - a) * k

internal fun Color.fade(k: Float) = copy(alpha = alpha * k.coerceIn(0f, 1f))
