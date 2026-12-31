package com.thomasgleiforst.androidgame.tutorial

import androidx.compose.ui.graphics.Color
import com.thomasgleiforst.androidgame.overflow.OverflowState
import com.thomasgleiforst.androidgame.overflow.POUR_TILT
import com.thomasgleiforst.androidgame.overflow.TubeGlass
import com.thomasgleiforst.androidgame.overflow.blobRadius
import com.thomasgleiforst.androidgame.overflow.dangerOutline
import com.thomasgleiforst.androidgame.overflow.drawDraining
import com.thomasgleiforst.androidgame.overflow.drawNextBlob
import com.thomasgleiforst.androidgame.overflow.drawPipe
import com.thomasgleiforst.androidgame.overflow.drawSpill
import com.thomasgleiforst.androidgame.overflow.drawStream
import com.thomasgleiforst.androidgame.overflow.drawTube
import com.thomasgleiforst.androidgame.overflow.liquid
import com.thomasgleiforst.androidgame.overflow.pourSpot
import com.thomasgleiforst.androidgame.overflow.spoutBottom
import com.thomasgleiforst.androidgame.overflow.tipped
import com.thomasgleiforst.androidgame.overflow.tubeHeight
import com.thomasgleiforst.androidgame.overflow.tubeUnit

// The game's liquids, by number.
private const val RED = 0
private const val YELLOW = 1
private const val BLUE = 2
private const val GREEN = 3
private const val PURPLE = 4

private val Back = Color(0xFF12161F)
private val Teal = Color(0xFF26C6DA)
private val Points = Color(0xFFFFF59D)

/** A tube's width, the space each one gets, and where they all stand. */
private const val WIDE = 8f
private const val SLOT = WIDE / 0.68f
private const val BOTTOM = 57.5f
private val TOP = BOTTOM - tubeHeight(WIDE)
private val PIPE = TOP - SLOT * 1.05f

/** The game's own tube, centred on [x]. [blobs] go bottom to top. A [picked] tube is lifted, as in the game. */
private fun Stage.tube(x: Float, blobs: List<Int>, picked: Boolean = false, danger: Double? = null) {
    val top = if (picked) TOP - tubeUnit(WIDE) * 0.6f else TOP
    val at = px(x - WIDE / 2f, top)
    val outline = if (danger != null) dangerOutline(danger) else if (picked) Color.White else TubeGlass
    drawTube(WIDE * u, blobs, at.x, at.y, outline, bold = picked || danger != null)
}

/** How many of [amount] blobs have been poured, [k] of the way through [pouring]. */
private fun poured(k: Float, amount: Int) = (part(k, 0.25f, 0.8f) * amount).toInt()

/** The tube at [from] tipping over the one at [to], which holds [level] blobs, to pour [amount] blobs of [color]. */
private fun Stage.pouring(from: Float, to: Float, keep: List<Int>, color: Int, amount: Int, level: Int, k: Float) {
    val tip = ease(k, 0f, 0.25f) * (1f - ease(k, 0.8f, 1f))
    val target = px(to, TOP)
    val rest = px(from, TOP)
    val mouth = rest + (pourSpot(target, 1f, WIDE * u) - rest) * tip
    val stage = this
    tipped(rest, mouth, POUR_TILT * tip) { stage.tube(from, keep + List(amount - poured(k, amount)) { color }) }
    if (k in 0.25f..0.8f) drawStream(color, mouth, px(to, BOTTOM - tubeUnit(WIDE) * (level + poured(k, amount))), WIDE * u, k * 1.5)
}

private fun Stage.pipe(left: Float, right: Float, spout: Float) {
    val y = px(0f, PIPE).y
    drawPipe(px(left - SLOT / 2f, 0f).x, px(right + SLOT / 2f, 0f).x, y, px(spout, 0f).x, SLOT * u, WIDE * u)
}

/** Where a blob hangs under the spout. */
private val DRIP = spoutBottom(PIPE, SLOT) + blobRadius(WIDE)

private fun Stage.waiting(x: Float, color: Int, left: Float) = drawNextBlob(color, px(x, DRIP), WIDE * u, left)

/** A drip on its way down to a tube holding [level] blobs, [k] of the way there. */
private fun Stage.falling(x: Float, color: Int, level: Int, k: Float) {
    val end = BOTTOM - tubeUnit(WIDE) * level - blobRadius(WIDE)
    disc(x, mix(DRIP, end, k * k), blobRadius(WIDE), liquid(color))
}

private fun Stage.hearts(full: Int) {
    label("♥".repeat(full) + "♡".repeat(OverflowState.START_LIVES - full), 83f, 30f, 8f, Color(0xFFEF5350))
}

/** Filling tubes works the same in both versions. */
private val pouringSteps = listOf(
    TutorialStep(
        "Tap, then tap to pour",
        "Tap a tube to pick it up, then tap another to pour its top colour across. You can pour onto any colour as long " +
            "as there's room.",
        seconds = 4.5f,
    ) { t ->
        backdrop(Back)
        val k = part(t, 1.9f, 3.8f)
        tube(50f, listOf(GREEN, YELLOW))
        tube(74f, listOf(BLUE) + List(poured(k, 2)) { RED })
        if (t < 1.9f) tube(26f, listOf(BLUE, RED, RED), picked = t > 0.8f)
        else pouring(26f, 74f, listOf(BLUE), RED, 2, 1, k)
        if (t < 2.2f) finger(mix(28f, 76f, ease(t, 1f, 1.6f)), 44f, down = t in 0.6f..0.9f || t in 1.7f..2f)
    },
    TutorialStep(
        "Fill a tube with one colour",
        "Four blobs of the same colour clear the tube for points and leave it empty. Clear several quickly for a combo " +
            "worth up to x${OverflowState.MAX_COMBO}.",
        seconds = 4f,
    ) { t ->
        backdrop(Back)
        val k = part(t, 0.4f, 2.4f)
        val done = 0.4f + 2f * 0.8f
        tube(26f, listOf(GREEN, YELLOW, BLUE))
        tube(74f, if (t < done) List(3) { PURPLE } else emptyList())
        pouring(50f, 74f, listOf(RED), PURPLE, 1, 3, k)
        if (t > done) {
            val drain = part(t, done, done + OverflowState.EFFECT_TIME)
            val at = px(74f - WIDE / 2f, TOP)
            if (drain < 1f) drawDraining(PURPLE, WIDE * u, at.x, at.y, drain)
            label("+10", 74f, TOP - 4f - 5f * part(t, done, done + 1f), 6f, Points.fade(1f - part(t, 3.2f, 3.8f)))
        }
    },
)

internal val overflowTutorial = pouringSteps + listOf(
    TutorialStep(
        "Watch the pipe",
        "The pipe hangs over the tube it will drip into next and shows the colour. If that tube is full it spills, and " +
            "you lose one of ${OverflowState.START_LIVES} lives. Pour some out before the drip lands.",
        seconds = 4f,
    ) { t ->
        backdrop(Back)
        val land = 1.9f
        pipe(18f, 54f, mix(18f, 36f, ease(t, 2.1f, 2.4f)))
        tube(18f, listOf(RED, BLUE, BLUE, GREEN), danger = if (t < land) t.toDouble() else null)
        tube(36f, listOf(PURPLE)); tube(54f, listOf(YELLOW, GREEN))
        if (t < 1.6f) waiting(18f, YELLOW, 1f - t / 1.6f)
        else if (t < land) falling(18f, YELLOW, OverflowState.CAPACITY, part(t, 1.6f, land))
        else {
            val splash = part(t, land, land + 0.8f)
            if (splash < 1f) drawSpill(YELLOW, px(18f, TOP), WIDE * u, splash)
            if (t > 2.4f) waiting(36f, RED, 1f - (t - 2.4f) / 4f)
            label("Spill!", 83f, 42f, 6f, Color(0xFFFF8A80))
        }
        hearts(if (t > land) 2 else 3)
    },
    TutorialStep(
        "Keep up as it speeds up",
        "Every ${OverflowState.CLEARS_PER_LEVEL} clears is a new level, with faster drips, new colours and more tubes. Feeling " +
            "quick? Tap the pipe to drip early for a few bonus points.",
        seconds = 4f,
    ) { t ->
        backdrop(Back)
        pipe(23f, 77f, mix(23f, 41f, ease(t, 1.8f, 2.1f)))
        tube(23f, if (t > 1.6f) listOf(RED, RED) else listOf(RED))
        tube(41f, listOf(BLUE, GREEN)); tube(59f, listOf(YELLOW, PURPLE, PURPLE)); tube(77f, emptyList())
        if (t < 1.3f) waiting(23f, RED, 1f - t / 4f)
        else if (t < 1.6f) falling(23f, RED, 1, part(t, 1.3f, 1.6f))
        else if (t > 2.1f) waiting(41f, BLUE, 1f - (t - 2.1f) / 4f)
        if (t < 2.4f) finger(62f, PIPE + 1f, down = t in 1.1f..1.5f)
        if (t > 1.4f) label("+1", 74f, 14f - 4f * part(t, 1.4f, 2.4f), 6f, Points.fade(1f - part(t, 2.2f, 2.8f)))
    },
)

internal val overflowZenTutorial = pouringSteps + listOf(
    TutorialStep(
        "Let it drip",
        "The pipe hangs over the tube it will drip into next and shows the colour. A drip into a full tube just splashes. " +
            "There are no lives to lose, and it never speeds up.",
        seconds = 4f,
    ) { t ->
        backdrop(Back)
        val land = 1.9f
        pipe(18f, 54f, mix(18f, 36f, ease(t, 2.1f, 2.4f)))
        tube(18f, listOf(RED, BLUE, BLUE, GREEN)); tube(36f, listOf(PURPLE)); tube(54f, listOf(YELLOW, GREEN))
        if (t < 1.6f) waiting(18f, YELLOW, 1f - t / 1.6f)
        else if (t < land) falling(18f, YELLOW, OverflowState.CAPACITY, part(t, 1.6f, land))
        else {
            val splash = part(t, land, land + 0.8f)
            if (splash < 1f) drawSpill(YELLOW, px(18f, TOP), WIDE * u, splash)
            if (t > 2.4f) waiting(36f, RED, 1f - (t - 2.4f) / 4f)
            label("No harm done", 82f, 42f, 5f, Points)
        }
        label("∞", 83f, 30f, 11f, Teal)
    },
    TutorialStep(
        "Keep some room",
        "The run only ends when a drip finds every tube full. Clear a tube now and then and you can go on as long as you like.",
        seconds = 4f,
    ) { t ->
        backdrop(Back)
        val land = 1.9f
        pipe(18f, 54f, 36f)
        tube(18f, listOf(RED, BLUE, BLUE, GREEN)); tube(36f, listOf(PURPLE, YELLOW, RED, RED)); tube(54f, listOf(YELLOW, GREEN, PURPLE, BLUE))
        if (t < 1.6f) waiting(36f, YELLOW, 1f - t / 1.6f)
        else if (t < land) falling(36f, YELLOW, OverflowState.CAPACITY, part(t, 1.6f, land))
        else {
            val splash = part(t, land, land + 0.8f)
            if (splash < 1f) drawSpill(YELLOW, px(36f, TOP), WIDE * u, splash)
            label("All full!", 82f, 36f, 7f, Color(0xFFFF8A80))
        }
    },
)
