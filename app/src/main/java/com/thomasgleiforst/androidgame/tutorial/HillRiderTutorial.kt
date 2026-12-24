package com.thomasgleiforst.androidgame.tutorial

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import com.thomasgleiforst.androidgame.hillrider.Design
import com.thomasgleiforst.androidgame.hillrider.GridGeometry
import com.thomasgleiforst.androidgame.hillrider.HillMap
import com.thomasgleiforst.androidgame.hillrider.Part
import com.thomasgleiforst.androidgame.hillrider.Placed
import com.thomasgleiforst.androidgame.hillrider.drawCoin
import com.thomasgleiforst.androidgame.hillrider.drawDesign
import com.thomasgleiforst.androidgame.hillrider.drawFuelCan
import com.thomasgleiforst.androidgame.hillrider.drawGrid
import com.thomasgleiforst.androidgame.hillrider.drawPart
import com.thomasgleiforst.androidgame.hillrider.drawPartIcon
import com.thomasgleiforst.androidgame.hillrider.skyAt
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.sin

private val Dirt = Color(HillMap.MEADOW.ground)
private val Grass = Color(HillMap.MEADOW.top)
private val Fuel = Color(0xFFFFB300)

/** The size of a car's grid squares, and the metre that goes with it. */
private const val SQUARE = 4f
private const val METRE = SQUARE / Part.CELL

/** Rolling ground: its height on the stage at world position [x]. */
private fun hill(x: Float) = 44f + 3f * sin(x * 0.075f)
private fun hillTilt(x: Float) = atan(3f * 0.075f * cos(x * 0.075f)) * 180f / PI.toFloat()

private fun Stage.ground(height: (Float) -> Float) {
    val (sky, horizon) = skyAt(HillMap.MEADOW, 0f)
    drawRect(Brush.verticalGradient(listOf(sky, horizon)))
    val top = Path()
    for (x in 0..100 step 2) px(x.toFloat(), height(x.toFloat())).let { if (x == 0) top.moveTo(it.x, it.y) else top.lineTo(it.x, it.y) }
    val end = px(100f, 60f)
    val start = px(0f, 60f)
    top.lineTo(end.x, end.y); top.lineTo(start.x, start.y); top.close()
    drawPath(top, Dirt)
    for (x in 0 until 100 step 2) line(x.toFloat(), height(x.toFloat()), x + 2f, height(x + 2f), Grass, METRE * 0.35f)
}

/** The starter car with its wheels resting on [x], [y], turned [angle] degrees clockwise. */
private fun Stage.car(x: Float, y: Float, angle: Float) {
    val cell = SQUARE
    turned(angle, x, y - 5f) {
        drawDesign(Design.STARTER, px(x - 3 * cell, y + 0.6f), cell * u)
    }
}

private fun Stage.pedals(brake: Boolean, gas: Boolean) {
    box(4f, 48f, 20f, 9f, Color.White.copy(alpha = if (brake) 0.53f else 0.27f))
    box(76f, 48f, 20f, 9f, Color.White.copy(alpha = if (gas) 0.53f else 0.27f))
    label("Brake", 14f, 52.5f, 4f)
    label("Gas", 86f, 52.5f, 4f)
}

private fun Stage.fuelCan(x: Float, y: Float) = drawFuelCan(px(x, y), METRE * u)

private fun Stage.coin(x: Float, y: Float) = drawCoin(px(x, y), METRE * u)

internal val hillRiderTutorial = listOf(
    TutorialStep(
        "Hold to drive",
        "Hold the right side of the screen for gas and the left side to brake. Keep holding brake to back up. " +
            "Drive as far as you can.",
        seconds = 6f,
    ) { t ->
        val gas = t < 4f
        // Speeds up on the gas, then brakes to a stop.
        val x = if (gas) 5f * t * t else 80f + 40f * (t - 4f) - 10f * (t - 4f) * (t - 4f)
        ground { hill(it + x) }
        car(38f, hill(38f + x), hillTilt(38f + x))
        pedals(brake = !gas, gas = gas)
        finger(if (gas) 91f else 20f, 54f, down = true)
    },
    TutorialStep(
        "Tilt in the air",
        "Off the ground, gas lifts the nose and brake drops it. Land on your wheels: if the driver's head hits the " +
            "ground, you crash and the run ends.",
        seconds = 4f,
    ) { t ->
        val k = part(t, 0.4f, 3.2f)
        val x = mix(8f, 88f, k)
        val air = 4f * k * (1f - k)
        ground { g -> if (g < 26f) 46f - 0.25f * g else if (g < 74f) 60f else 39.5f + 0.25f * (g - 74f) }
        // Nose up off the ramp, held there with gas, then brake brings it level with the slope.
        val gas = k in 0.15f..0.5f
        val brake = k in 0.55f..0.85f
        val angle = if (k < 0.5f) mix(-14f, -34f, ease(k, 0.15f, 0.5f)) else mix(-34f, 14f, ease(k, 0.55f, 0.85f))
        car(x, 42f - 24f * air, angle)
        pedals(brake, gas)
        if (gas) finger(91f, 54f, true) else if (brake) finger(20f, 54f, true)
    },
    TutorialStep(
        "Watch your fuel",
        "Holding the gas burns fuel, and an empty tank ends the run. Drive through the orange cans to fill up again.",
        seconds = 4f,
    ) { t ->
        val x = t * 22f
        ground { hill(it + x) }
        val can = 98f - (x - 4f)
        if (can > 44f) fuelCan(can, hill(can + x))
        car(34f, hill(34f + x), hillTilt(34f + x))
        val got = (x - 58f) / 22f
        val level = if (got < 0f) mix(0.5f, 0.12f, x / 58f) else mix(0.12f, 1f, ease(got, 0f, 0.4f))
        box(6f, 6f, 40f, 5f, Color(0x55000000), round = 2.5f)
        box(6f, 6f, 40f * level, 5f, if (level > 0.25f) Fuel else Color(0xFFE53935), round = 2.5f)
        label("Fuel", 6f, 14f, 4f, bold = false, fromLeft = true)
    },
    TutorialStep(
        "Build a better car",
        "Tap \"Build your car\" before a run. Drag parts onto the grid, and spend coins on new parts and a higher build " +
            "limit. Every run pays the coins you pick up and extra for how far you drove.",
        seconds = 4.5f,
    ) { t ->
        val cell = 7f
        backdrop(Color(0xFF101418))
        drawGrid(GridGeometry(px(18.5f, 43f), cell * u, cols = 8, rows = 5))
        box(0f, 51f, 100f, 2.5f, Color(0xFF101418), round = 0f) // The tray goes where the grid's ground line is.
        val target = Placed(1, 2, Part.BLOCK)
        val placed = t > 2.6f
        val design = if (placed) Design.STARTER.with(target) else Design.STARTER
        drawDesign(design, px(25.5f, 43f), cell * u)
        val parts = listOf(Part.BLOCK, Part.ENGINE, Part.TANK, Part.SMALL_WHEEL)
        parts.forEachIndexed { i, p ->
            box(23.5f + i * 14f, 47f, 11f, 11f, Color(0xFF263238), round = 2f)
            drawPartIcon(p, 0, px(29f + i * 14f, 52.5f), 9f * u, fit = true)
        }
        // The block is dragged from the parts tray to just behind the driver.
        val k = ease(t, 0.9f, 2.4f)
        val fx = mix(29f, 36f, k)
        val fy = mix(52f, 25.5f, k)
        if (t in 0.6f..2.6f) drawPart(target, px(fx, fy), cell * u)
        if (t < 3.2f) finger(fx + 1f, fy + 2f, down = t in 0.6f..2.6f)
        coin(83f, 13f)
        label("120", 91f, 13f, 5f, Color(0xFFFFE082))
    },
    TutorialStep(
        "Unlock new maps",
        "Reach ${HillMap.UNLOCK_DISTANCE} m on a map to open the next one. There's mud, ice and even the Moon. Each map has " +
            "its own coins, parts and cars. Switch with the Map button before a run.",
        seconds = 4f,
    ) { t ->
        backdrop(Color(0xFF101418))
        HillMap.ORDER.take(4).forEachIndexed { i, m ->
            val open = i == 0 || (i == 1 && t > 2f)
            val x = 6f + i * 22.6f
            box(x, 14f, 20f, 26f, Color(m.sky).copy(alpha = if (open) 1f else 0.35f))
            box(x, 31f, 20f, 9f, Color(m.ground).copy(alpha = if (open) 1f else 0.35f))
            box(x, 30f, 20f, 2f, Color(m.top).copy(alpha = if (open) 1f else 0.35f), round = 0.5f)
            label(m.title, x + 10f, 45f, 3.6f, if (open) Color.White else Color(0xFF78909C))
            if (!open) {
                box(x + 7f, 21f, 6f, 5f, Color(0xFFECEFF1), round = 0.8f)
                disc(x + 10f, 20.5f, 2f, Color(0xFFECEFF1), outline = 0.9f)
            }
        }
        val run = part(t, 0.2f, 2f)
        box(6f, 5f, 88f, 4f, Color(0x55000000), round = 2f)
        box(6f, 5f, 88f * run, 4f, Grass, round = 2f)
        label("${(run * HillMap.UNLOCK_DISTANCE).toInt()} m", 50f, 53f, 5f, Color(0xFFFFE082))
    },
)
