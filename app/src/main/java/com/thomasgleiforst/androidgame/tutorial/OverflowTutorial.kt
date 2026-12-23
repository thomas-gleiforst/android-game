package com.thomasgleiforst.androidgame.tutorial

import androidx.compose.ui.graphics.Color
import com.thomasgleiforst.androidgame.overflow.OverflowState

private val Teal = Color(0xFF26C6DA)
private val Red = Color(0xFFEF5350)
private val Blue = Color(0xFF42A5F5)
private val Green = Color(0xFF66BB6A)
private val Yellow = Color(0xFFFFD54F)
private val Glass = Color(0xCCB0BEC5)

private const val TUBE = 9f
private const val BLOB = 7f
private const val TALL = OverflowState.CAPACITY * BLOB + 3f

/** A tube with its base at [bottom], centred on [x]. [blobs] go bottom to top; the top one can be part full. */
private fun Stage.tube(x: Float, blobs: List<Color>, bottom: Float = 56f, topFill: Float = 1f, outline: Color = Glass) {
    box(x - TUBE / 2f, bottom - TALL, TUBE, TALL, Color(0x22FFFFFF), round = 2f)
    blobs.forEachIndexed { i, c ->
        val h = BLOB * if (i == blobs.lastIndex) topFill else 1f
        box(x - TUBE / 2f + 0.7f, bottom - 0.7f - i * BLOB - h, TUBE - 1.4f, h, c, round = 0.6f)
    }
    box(x - TUBE / 2f, bottom - TALL, TUBE, TALL, outline, round = 2f, outline = 0.7f)
}

private fun Stage.pipe(x: Float, drip: Color, left: Float, right: Float) {
    line(left, 5f, right, 5f, Color(0xFF546E7A), 2.6f)
    box(x - 2.5f, 4f, 5f, 5.5f, Color(0xFF78909C), round = 0.8f)
    if (drip.alpha > 0f) disc(x, 12f, 2.4f, drip)
}

private fun Stage.hearts(full: Int) {
    for (i in 0 until OverflowState.START_LIVES) label(if (i < full) "♥" else "♡", 80f + i * 6f, 30f, 7f, Red)
}

/** A tube tipping over [to] from [from] and pouring one [color] blob at a time. */
private fun Stage.pouring(from: Float, to: Float, keep: List<Color>, color: Color, amount: Int, k: Float) {
    val tip = ease(k, 0f, 0.25f) * (1f - ease(k, 0.8f, 1f))
    val flow = part(k, 0.25f, 0.8f) * amount
    val x = mix(from, to - 13f, tip)
    if (k in 0.25f..0.8f) line(to - 1f, 20f, to, 54f, color, 1.6f)
    turned(62f * tip, x, 40f - 14f * tip) {
        val left = amount - flow
        val whole = kotlin.math.ceil(left).toInt()
        val fill = if (whole == 0) 1f else (left - (whole - 1)).coerceIn(0.05f, 1f)
        tube(x, keep + List(whole) { color }, bottom = 56f - 14f * tip, topFill = if (whole == 0) 1f else fill)
    }
}

private fun poured(k: Float, amount: Int) = part(k, 0.25f, 0.8f) * amount

internal val overflowTutorial = listOf(
    TutorialStep(
        "Tap, then tap to pour",
        "Tap a tube to pick it up, then tap another to pour its top colour across. You can pour onto any colour, as long " +
            "as there's room.",
        seconds = 4.5f,
    ) { t ->
        val k = part(t, 1.9f, 3.8f)
        val got = poured(k, 2)
        val whole = kotlin.math.ceil(got).toInt()
        tube(50f, listOf(Green, Yellow))
        tube(74f, listOf(Blue) + List(whole) { Red }, topFill = if (whole == 0) 1f else got - (whole - 1))
        if (t < 1.9f) tube(26f, listOf(Blue, Red, Red), bottom = if (t > 0.8f) 51f else 56f, outline = if (t > 0.8f) Color.White else Glass)
        else pouring(26f, 74f, listOf(Blue), Red, 2, k)
        if (t < 2.2f) finger(mix(28f, 76f, ease(t, 1f, 1.6f)), 44f, down = t in 0.6f..0.9f || t in 1.7f..2f)
    },
    TutorialStep(
        "Fill a tube with one colour",
        "Four blobs of the same colour clear the tube for points and leave it empty. Clear several quickly for a combo " +
            "worth up to x${OverflowState.MAX_COMBO}.",
        seconds = 4f,
    ) { t ->
        val k = part(t, 0.4f, 2.2f)
        val got = poured(k, 1)
        val cleared = t > 2.2f
        tube(26f, listOf(Green, Yellow, Blue))
        if (!cleared) {
            tube(74f, List(3) { Teal } + (if (got > 0f) listOf(Teal) else emptyList()), topFill = if (got > 0f) got else 1f)
        } else {
            tube(74f, emptyList())
            val fade = part(t, 2.2f, 2.8f)
            box(70.2f, 27f, 7.6f, 28f, Teal.fade(1f - fade), round = 1f)
            label("+10", 74f, 20f - 6f * part(t, 2.2f, 3.4f), 7f, Yellow.fade(1f - part(t, 3.2f, 3.8f)))
        }
        pouring(50f, 74f, listOf(Red), Teal, 1, k)
    },
    TutorialStep(
        "Watch the pipe",
        "The pipe hangs over the tube it will drip into next and shows the colour. If that tube is full it spills, and " +
            "you lose one of ${OverflowState.START_LIVES} lives. Pour some out before the drip lands.",
        seconds = 4f,
    ) { t ->
        pipe(26f, if (t < 1.6f) Yellow else Color.Transparent, 12f, 72f)
        val danger = t < 1.9f && (t * 4f).toInt() % 2 == 0
        tube(26f, listOf(Red, Blue, Blue, Green), outline = if (danger) Color(0xFFFF5252) else Glass)
        tube(58f, listOf(Teal))
        if (t in 1.6f..1.9f) disc(26f, mix(12f, 24f, part(t, 1.6f, 1.9f)), 2.4f, Yellow)
        if (t > 1.9f) {
            val k = part(t, 1.9f, 2.7f)
            for (i in -2..2) disc(26f + i * 5f * k, 24f - 8f * k + 20f * k * k + kotlin.math.abs(i) * 2f, 1.3f, Yellow.fade(1f - k))
            label("Spill!", 42f, 18f, 6f, Color(0xFFFF8A80).fade(1f - part(t, 3.2f, 3.8f)))
        }
        hearts(if (t > 1.9f) 2 else 3)
    },
    TutorialStep(
        "Keep up as it speeds up",
        "Every ${OverflowState.CLEARS_PER_LEVEL} clears is a new level, with faster drips, new colours and more tubes. Feeling " +
            "quick? Tap the pipe to drip early for a few bonus points.",
        seconds = 4f,
    ) { t ->
        val fall = part(t, 1.3f, 1.6f)
        pipe(26f, if (t < 1.3f) Red else Color.Transparent, 12f, 88f)
        tube(26f, if (t > 1.6f) listOf(Red, Red) else listOf(Red))
        tube(50f, listOf(Blue, Green)); tube(74f, listOf(Yellow, Teal, Teal))
        if (fall in 0.01f..0.99f) disc(26f, mix(12f, 40f, fall), 2.4f, Red)
        finger(44f, 7f, down = t in 1.1f..1.5f)
        if (t > 1.4f) label("+1", 58f, 16f - 4f * part(t, 1.4f, 2.4f), 6f, Yellow.fade(1f - part(t, 2.2f, 2.8f)))
    },
    TutorialStep(
        "Or relax in Zen",
        "Pick Zen before your first pour for no lives and no speed-up. It only ends when a drip finds every tube full.",
        seconds = 4f,
    ) { t ->
        val zen = t > 1.6f
        box(18f, 22f, 32f, 13f, if (zen) Color(0xFF263238) else Teal, round = 6f)
        box(54f, 22f, 26f, 13f, if (zen) Teal else Color(0xFF263238), round = 6f)
        label("Classic", 34f, 28.5f, 6f, if (zen) Color(0xFFCFD8DC) else Color(0xFF12161F))
        label("Zen", 67f, 28.5f, 6f, if (zen) Color(0xFF12161F) else Color(0xFFCFD8DC))
        val k = ease(t, 0.6f, 1.4f)
        finger(mix(40f, 72f, k), mix(48f, 33f, k), down = t in 1.5f..1.9f)
    },
)
