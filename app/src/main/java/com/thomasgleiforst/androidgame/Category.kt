package com.thomasgleiforst.androidgame

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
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
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** The groups on the main menu. The [dynamic] ones fill themselves and are hidden while empty. */
enum class Category(val title: String, val accent: Color, val dynamic: Boolean = false) {
    IN_PROGRESS("In progress", Color(0xFF81C784), dynamic = true),
    NEW("New", Color(0xFFFFF176), dynamic = true),
    /** Real-time games of quick hands and timing. */
    ARCADE("Arcade", Color(0xFFFF8A65)),
    PUZZLE("Puzzle", Color(0xFF4DD0E1)),
    WORD("Word", Color(0xFFE0B354)),
    BOARD("Board & cards", Color(0xFFF06292));

    fun games(today: LocalDate, inProgress: (Game) -> Boolean): List<Game> = when (this) {
        IN_PROGRESS -> Game.entries.filter(inProgress)
        NEW -> Game.entries.filter { it.isNew(today) }.sortedByDescending { it.added }
        else -> Game.entries.filter { it.category == this }
    }
}

/** How long a game counts as new after it was added to the app. */
const val NEW_DAYS = 14L

fun Game.isNew(today: LocalDate) = ChronoUnit.DAYS.between(added, today) < NEW_DAYS

/** [category]'s picture, drawn on a 24 by 24 grid. */
@Composable
fun CategoryIcon(category: Category, modifier: Modifier) = Canvas(modifier) {
    val u = size.width / 24f
    val color = category.accent
    when (category) {
        Category.IN_PROGRESS -> {
            // A ring most of the way round, with a play sign inside.
            drawArc(color, -90f, 270f, false, Offset(3 * u, 3 * u), Size(18 * u, 18 * u), style = line(u))
            shape(u, color, 10f to 8f, 16.5f to 12f, 10f to 16f)
        }
        Category.NEW -> {
            sparkle(10f, 13f, 8f, u, color)
            sparkle(19f, 5.5f, 4f, u, color)
        }
        Category.ARCADE -> {
            // A joystick on its base.
            drawLine(color, Offset(12 * u, 9 * u), Offset(12 * u, 16 * u), 2.4f * u)
            drawCircle(color, 4 * u, Offset(12 * u, 6.5f * u))
            drawRoundRect(color, Offset(3 * u, 15.5f * u), Size(18 * u, 5.5f * u), CornerRadius(2 * u))
            drawCircle(Dark, 1.2f * u, Offset(17.5f * u, 18.2f * u))
        }
        Category.PUZZLE -> {
            // A jigsaw piece: knobs on top and right, a hole on the left.
            drawRoundRect(color, Offset(3 * u, 7 * u), Size(14 * u, 14 * u), CornerRadius(1.5f * u))
            drawCircle(color, 2.9f * u, Offset(10 * u, 5.4f * u))
            drawCircle(color, 2.9f * u, Offset(18.6f * u, 14 * u))
            drawCircle(Dark, 2.6f * u, Offset(4.4f * u, 14 * u))
        }
        Category.WORD -> {
            // A letter tile.
            drawRoundRect(color, Offset(3 * u, 3 * u), Size(18 * u, 18 * u), CornerRadius(3.5f * u))
            val a = Path().apply { moveTo(7.8f * u, 17 * u); lineTo(12 * u, 7 * u); lineTo(16.2f * u, 17 * u) }
            drawPath(a, Dark, style = line(u))
            drawLine(Dark, Offset(9.6f * u, 13.6f * u), Offset(14.4f * u, 13.6f * u), 2 * u)
        }
        Category.BOARD -> {
            // A playing card behind a die.
            rotate(-14f, Offset(8 * u, 11 * u)) {
                drawRoundRect(color, Offset(3 * u, 3 * u), Size(10 * u, 15 * u), CornerRadius(1.8f * u), style = line(u, 1.8f))
            }
            drawRoundRect(Dark, Offset(9 * u, 9 * u), Size(14 * u, 14 * u), CornerRadius(3.4f * u))
            drawRoundRect(color, Offset(10.2f * u, 10.2f * u), Size(11.6f * u, 11.6f * u), CornerRadius(2.6f * u))
            for ((x, y) in listOf(13.2f to 13.2f, 16f to 16f, 18.8f to 18.8f)) drawCircle(Dark, 1.25f * u, Offset(x * u, y * u))
        }
    }
}

/** The colour of the tile behind an icon, for its cut-outs. */
private val Dark = Color(0xFF1C2329)

private fun line(u: Float, width: Float = 2f) = Stroke(width * u, cap = StrokeCap.Round, join = StrokeJoin.Round)

private fun DrawScope.shape(u: Float, color: Color, vararg points: Pair<Float, Float>) = drawPath(
    Path().apply {
        points.forEachIndexed { i, (x, y) -> if (i == 0) moveTo(x * u, y * u) else lineTo(x * u, y * u) }
        close()
    },
    color,
)

/** A four-pointed star reaching [r] from its middle. */
private fun DrawScope.sparkle(x: Float, y: Float, r: Float, u: Float, color: Color) = drawPath(
    Path().apply {
        moveTo(x * u, (y - r) * u)
        for ((dx, dy) in listOf(1f to 0f, 0f to 1f, -1f to 0f, 0f to -1f)) quadraticTo(x * u, y * u, (x + dx * r) * u, (y + dy * r) * u)
        close()
    },
    color,
)
