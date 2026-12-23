package com.thomasgleiforst.androidgame.tutorial

import androidx.compose.ui.graphics.Color
import com.thomasgleiforst.androidgame.boomtown.BoomtownState

private val You = Color(0xFF4FC3F7)
private val Rival = Color(0xFFFF8A65)
private val Tile = Color(0xFF2C3345)
private val Gold = Color(0xFFFFD54F)
private val Good = Color(0xFF69F0AE)
private val Pink = Color(0xFFEC407A)
private val Muted = Color(0xFFB0BEC5)

private fun money(v: Int) = "\$" + "%,d".format(v)

/** Neon Strip: the pair of lots the pictures use, with the game's own prices and rents. */
private const val LOT = 11
private val PRICE = BoomtownState.price(LOT)
private val RENT = BoomtownState.baseRent(LOT)

private fun Stage.die(x: Float, y: Float, size: Float, value: Int) {
    box(x - size / 2f, y - size / 2f, size, size, Color.White)
    val a = size * 0.27f
    val spots = when (value) {
        1 -> listOf(0 to 0)
        2 -> listOf(-1 to -1, 1 to 1)
        3 -> listOf(-1 to -1, 0 to 0, 1 to 1)
        4 -> listOf(-1 to -1, 1 to -1, -1 to 1, 1 to 1)
        5 -> listOf(-1 to -1, 1 to -1, 0 to 0, -1 to 1, 1 to 1)
        else -> listOf(-1 to -1, 1 to -1, -1 to 0, 1 to 0, -1 to 1, 1 to 1)
    }
    for ((dx, dy) in spots) disc(x + dx * a, y + dy * a, size * 0.1f, Color(0xFF101418))
}

/** A lot: its colour along the top, the [owner]'s colour around it and [stars] built on it. */
private fun Stage.lot(x: Float, y: Float, w: Float, h: Float, color: Color, owner: Color? = null, stars: Int = 0) {
    box(x, y, w, h, Tile)
    box(x, y, w, h * 0.22f, color)
    if (owner != null) box(x, y, w, h, owner, outline = 0.9f)
    if (stars > 0) label("★".repeat(stars), x + w / 2f, y + h * 0.6f, h * 0.24f, Gold)
}

private fun Stage.token(x: Float, y: Float, color: Color = You) {
    disc(x, y, 3f, color)
    disc(x, y, 3f, Color.White, outline = 0.6f)
}

private fun spaceX(i: Float) = 10f + 11.4f * i

/** Eight spaces in a row, starting from Start. */
private fun Stage.street(y: Float) {
    val colors = listOf(null, Color(0xFF8D6E63), Color(0xFF8D6E63), null, Color(0xFF7CB342), null, Color(0xFF7CB342), null)
    colors.forEachIndexed { i, c ->
        if (c != null) lot(spaceX(i.toFloat()) - 5.2f, y, 10.4f, 14f, c) else box(spaceX(i.toFloat()) - 5.2f, y, 10.4f, 14f, Tile)
    }
    label("Start", spaceX(0f), y + 4f, 3.4f, Muted)
    label("?", spaceX(3f), y + 4f, 5f, Muted)
    label("Café", spaceX(5f), y + 4f, 3.4f, Muted)
}

/** Position part-way along a run of hops, with a little bounce on each one. */
private fun hops(from: Int, count: Int, k: Float): Pair<Float, Float> {
    val at = k * count
    val step = at - at.toInt()
    return from + at to 4f * 4f * step * (1f - step) * 0.5f
}

private fun Stage.button(text: String, x: Float, y: Float, w: Float, color: Color) {
    box(x - w / 2f, y - 5f, w, 10f, color, round = 2.5f)
    label(text, x, y, 4.4f, Color(0xFF101418))
}

internal val boomtownTutorial = listOf(
    TutorialStep(
        "Roll and move",
        "You and your rivals take turns to roll two dice and move their total around town. Everyone starts with " +
            "${money(BoomtownState.START_CASH)}, and passing Start pays ${money(BoomtownState.PAYDAY)}.",
        seconds = 4.5f,
    ) { t ->
        val rolled = t > 1f
        val tumble = (t * 12f).toInt()
        die(42f, 16f, 13f, if (rolled) 2 else 1 + tumble % 6)
        die(58f, 16f, 13f, if (rolled) 4 else 1 + (tumble * 5 + 2) % 6)
        street(38f)
        val (at, up) = hops(0, 6, part(t, 1.4f, 3.2f))
        token(spaceX(at), 47.5f - up)
    },
    TutorialStep(
        "Steer when it matters",
        "After a roll, tap where to go. A steer token lets you move by just one of the dice, to reach a lot you want or miss a high " +
            "rent. You start with ${BoomtownState.START_STEER}. Landing exactly on Start or the Café earns another.",
        seconds = 4.5f,
    ) { t ->
        die(42f, 15f, 13f, 2); die(58f, 15f, 13f, 4)
        if (t > 1.2f) box(34.4f, 7.4f, 15.2f, 15.2f, You, outline = 1f)
        street(38f)
        for (i in listOf(2, 4, 6)) if (t < 1.6f) box(spaceX(i.toFloat()) - 5.2f, 38f, 10.4f, 14f, if (i == 6) Color.White else You, outline = 0.8f)
        val (at, up) = hops(0, 2, part(t, 1.8f, 2.6f))
        token(spaceX(at), 47.5f - up)
        if (t < 1.8f) finger(spaceX(2f) + 1f, 48f, down = t in 1f..1.4f)
        label(if (t > 1.2f) "-1 steer token" else "2, 4 or 6?", 50f, 30f, 4.6f, if (t > 1.2f) You else Muted)
    },
    TutorialStep(
        "Buy lots, collect rent",
        "Land on a lot that's for sale and you can buy it. Rivals who land there pay you rent. Own both lots of a colour " +
            "and their rent doubles.",
        seconds = 5f,
    ) { t ->
        val both = t > 2.4f
        lot(22f, 10f, 24f, 30f, Pink, owner = You)
        lot(54f, 10f, 24f, 30f, Pink, owner = if (both) You else null)
        val rent = if (both) RENT * 2 else RENT
        label("Rent", 34f, 23f, 4f, Muted); label(money(rent), 34f, 30f, 6f, if (both) Good else Color.White)
        if (both) { label("Rent", 66f, 23f, 4f, Muted); label(money(rent), 66f, 30f, 6f, Good) }
        else label(money(PRICE), 66f, 27f, 6f, Gold)
        if (!both) button("Buy", 66f, 50f, 22f, Good) else label("A pair: rent x2!", 50f, 50f, 6f, Gold)
        if (t < 2.4f) finger(71f, 52f, down = t in 1.9f..2.3f)
    },
    TutorialStep(
        "Build it up",
        "Before you roll, you can build one star on a lot you own, up to ${BoomtownState.MAX_LEVEL}. Rent shoots up with each " +
            "one. If you land on your own lot, the next star is half price.",
        seconds = 5f,
    ) { t ->
        val stars = (t / 1.2f).toInt().coerceAtMost(3)
        lot(36f, 8f, 28f, 34f, Pink, owner = You, stars = stars)
        label("Rent ${money(RENT * BoomtownState.LEVEL_MULT[stars])}", 50f, 50f, 7f, if (stars > 0) Good else Color.White)
    },
    TutorialStep(
        "Make a deal",
        "Tap a rival's lot before you roll to buy it from them, one a turn. They'll make offers for yours too. If you " +
            "can't pay a bill, you choose what to sell.",
        seconds = 4.5f,
    ) { t ->
        val mine = t > 3f
        lot(20f, 8f, 24f, 30f, Pink, owner = You)
        lot(56f, 8f, 24f, 30f, Pink, owner = if (mine) You else Rival)
        if (t > 1.2f && !mine) button("Buy it for ${money(PRICE * 2)}", 50f, 50f, 48f, Good)
        if (mine) label("Yours! That's the pair.", 50f, 50f, 6f, Gold)
        val k = ease(t, 1.5f, 2.3f)
        if (!mine) finger(mix(70f, 62f, k), mix(27f, 52f, k), down = t in 0.8f..1.2f || t > 2.6f)
        if (t < 1.2f) label("Rex", 68f, 24f, 5f, Rival)
    },
    TutorialStep(
        "Finish the richest",
        "Your net worth is your cash plus what your lots and stars cost. The highest after the last round wins. In Endless, " +
            "rents keep climbing until only one player is left.",
        seconds = 4f,
    ) { t ->
        val k = ease(t, 0.3f, 1.8f)
        listOf(Triple("You", 36f, You), Triple("Penny", 27f, Rival), Triple("Rex", 18f, Color(0xFFBA68C8))).forEachIndexed { i, (name, h, color) ->
            val x = 20f + i * 23f
            box(x, 50f - h * k, 15f, h * k, color)
            label(name, x + 7.5f, 55f, 4.5f)
        }
        if (t > 1.8f) label("You win!", 27.5f, 8f, 6f, Gold)
    },
)
