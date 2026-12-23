package com.thomasgleiforst.androidgame.tutorial

import androidx.compose.ui.graphics.Color
import com.thomasgleiforst.androidgame.boomtown.BoomtownState
import com.thomasgleiforst.androidgame.boomtown.districtColors
import com.thomasgleiforst.androidgame.boomtown.drawDie
import com.thomasgleiforst.androidgame.boomtown.icon
import com.thomasgleiforst.androidgame.boomtown.playerColors

private val Back = Color(0xFF14161F)
private val Tile = Color(0xFF232836)
private val Gold = Color(0xFFFFD54F)
private val Muted = Color(0xFFB0BEC5)
private val Ink = Color(0xFF101418)

private const val YOU = 0
private const val REX = 2

private fun money(v: Int) = "\$" + "%,d".format(v)

/** The pair of lots the pictures use, with the game's own names, prices and rents. */
private const val LOT = 11
private val PARTNER = BoomtownState.partner(LOT)
private val PRICE = BoomtownState.price(LOT)
private val RENT = BoomtownState.baseRent(LOT)

private fun Stage.die(x: Float, y: Float, size: Float, value: Int) = drawDie(value, px(x - size / 2f, y - size / 2f), size * u)

/**
 * Space [i] of the board, laid out like the game's. A lot shows its price, or its [rent] in its [owner]'s colour, and any
 * [stars]. [step] marks somewhere you can move to.
 */
private fun Stage.space(i: Int, x: Float, y: Float, w: Float, h: Float, owner: Int = -1, stars: Int = 0, rent: Int = 0, step: Int? = null) {
    val small = minOf(w * 0.14f, h * 0.16f)
    val round = w * 0.09f
    box(x, y, w, h, Tile, round)
    if (owner >= 0) box(x, y, w, h, playerColors[owner].copy(alpha = 0.16f), round)
    val name = BoomtownState.NAMES[i]
    if (BoomtownState.KIND[i] == BoomtownState.LOT) {
        box(x, y, w, h * 0.17f, districtColors[BoomtownState.DISTRICT[i]], round)
        if (stars > 0) label("★".repeat(stars), x + w / 2f, y + h * 0.085f, small)
        label(name, x + w / 2f, y + h * 0.17f + small * 0.85f, small, bold = false)
        label(money(if (owner < 0) BoomtownState.price(i) else rent), x + w / 2f, y + h - small * 0.95f, small, if (owner < 0) Muted else playerColors[owner])
    } else {
        label(icon(BoomtownState.KIND[i]), x + w / 2f, y + h * 0.17f, h * 0.22f)
        label(name, x + w / 2f, y + h - small * 0.95f, small, Muted, bold = false)
    }
    if (step != null) {
        box(x, y, w, h, Color.White, round, outline = 0.7f)
        disc(x + w - small * 0.9f, y + small * 0.9f, small * 0.8f, Color.White)
        label("$step", x + w - small * 0.9f, y + small * 0.9f, small, Ink)
    } else if (owner >= 0) box(x, y, w, h, playerColors[owner], round, outline = 0.6f)
}

private const val SPACE_W = 15.6f
private const val SPACE_H = 17f
private const val STREET = 40f

/** The left edge of a space in the bottom row, where play runs from right to left. */
private fun spaceX(i: Float) = 2.4f + 15.95f * (5f - i)

/** The first six spaces, with Start on the right as on the board. */
private fun Stage.street(steps: List<Int> = emptyList()) {
    for (i in 0..5) space(i, spaceX(i.toFloat()), STREET, SPACE_W, SPACE_H, step = i.takeIf { it in steps })
}

/** Your token, [at] spaces from Start. */
private fun Stage.token(at: Float) {
    val x = spaceX(at) + SPACE_W / 2f
    val y = STREET + SPACE_H * 0.56f
    disc(x, y, 2.5f, playerColors[YOU])
    disc(x, y, 2.5f, Color.White, outline = 0.45f)
    label("Y", x, y, 2.8f, Ink)
}

/** A run of [count] hops, one space at a time. */
private fun hops(count: Int, k: Float): Float {
    val at = k * count
    return at.toInt() + ease(at - at.toInt(), 0f, 0.8f)
}

private fun Stage.button(text: String, x: Float, y: Float, w: Float) {
    box(x - w / 2f, y - 5.5f, w, 11f, Gold, round = 5.5f)
    label(text, x, y, 4.8f, Ink)
}

private const val BIG_W = 30f
private const val BIG_H = 32f

/** One of the pair of lots, big enough to read. */
private fun Stage.bigLot(i: Int, x: Float, owner: Int = -1, stars: Int = 0, rent: Int = RENT) = space(i, x, 6f, BIG_W, BIG_H, owner, stars, rent)

internal val boomtownTutorial = listOf(
    TutorialStep(
        "Roll and move",
        "You and your rivals take turns to roll two dice and move their total around town. Everyone starts with " +
            "${money(BoomtownState.START_CASH)}, and passing Start pays ${money(BoomtownState.PAYDAY)}.",
        seconds = 4.5f,
    ) { t ->
        backdrop(Back)
        val rolled = t > 1f
        val tumble = (t * 12f).toInt()
        die(41f, 18f, 14f, if (rolled) 1 else 1 + tumble % 6)
        die(59f, 18f, 14f, if (rolled) 3 else 1 + (tumble * 5 + 2) % 6)
        street()
        token(hops(4, part(t, 1.4f, 3f)))
    },
    TutorialStep(
        "Steer when it matters",
        "After a roll, tap where to go. You can spend a steer token to move by just one of the dice. Use it to reach a lot you " +
            "want or avoid a high rent. You start with ${BoomtownState.START_STEER} and earn another by landing exactly on Start or the Café.",
        seconds = 4.5f,
    ) { t ->
        backdrop(Back)
        die(41f, 14f, 14f, 1); die(59f, 14f, 14f, 3)
        val chosen = t > 1.4f
        street(if (chosen) emptyList() else listOf(1, 3, 4))
        token(hops(1, part(t, 1.6f, 2f)))
        if (t < 1.8f) finger(spaceX(1f) + SPACE_W / 2f + 1f, STREET + 11f, down = t in 1f..1.4f)
        label(if (chosen) "🧭 1 steer token left" else "Move 1, 3 or 4?", 50f, 30f, 5f, if (chosen) playerColors[YOU] else Muted)
    },
    TutorialStep(
        "Buy lots, collect rent",
        "Land on a lot that's for sale and you can buy it. Rivals who land there pay you rent. Own both lots of a colour " +
            "and their rent doubles.",
        seconds = 5f,
    ) { t ->
        backdrop(Back)
        val both = t > 2.4f
        val rent = if (both) RENT * 2 else RENT
        bigLot(LOT, 17f, owner = YOU, rent = rent)
        bigLot(PARTNER, 53f, owner = if (both) YOU else -1, rent = rent)
        if (!both) button("Buy for ${money(PRICE)}", 68f, 49f, 42f) else label("You own the pair: rent ×2!", 50f, 49f, 6f, Gold)
        if (t < 2.4f) finger(80f, 51f, down = t in 1.9f..2.3f)
    },
    TutorialStep(
        "Build it up",
        "Before you roll, you can build one star on a lot you own. Each lot holds up to ${BoomtownState.MAX_LEVEL}, and every " +
            "star makes the rent shoot up. If you land on your own lot, the next star is half price.",
        seconds = 5f,
    ) { t ->
        backdrop(Back)
        val stars = (t / 1.2f).toInt().coerceAtMost(3)
        val rent = RENT * BoomtownState.LEVEL_MULT[stars]
        bigLot(LOT, 35f, owner = YOU, stars = stars, rent = rent)
        label("Rent ${money(rent)}", 50f, 49f, 7f, if (stars > 0) Gold else Color.White)
    },
    TutorialStep(
        "Make a deal",
        "Before you roll, you can tap a rival's lot to buy it from them. You can do that once a turn. Rivals will make offers for " +
            "your lots too. If you can't pay a bill, you choose what to sell.",
        seconds = 4.5f,
    ) { t ->
        backdrop(Back)
        val mine = t > 3f
        bigLot(LOT, 17f, owner = YOU, rent = if (mine) RENT * 2 else RENT)
        bigLot(PARTNER, 53f, owner = if (mine) YOU else REX, rent = if (mine) RENT * 2 else RENT)
        if (mine) label("Yours! That's the pair.", 50f, 49f, 6f, Gold)
        else if (t > 1.2f) button("Buy it for ${money(PRICE * 2)}", 50f, 49f, 60f)
        else label("Rex's lot", 68f, 45f, 5f, playerColors[REX])
        val k = ease(t, 1.5f, 2.3f)
        if (!mine) finger(mix(70f, 68f, k), mix(27f, 51f, k), down = t in 0.8f..1.2f || t > 2.6f)
    },
    TutorialStep(
        "Finish the richest",
        "Your net worth is your cash plus what your lots and stars cost. The highest after the last round wins. In Endless, " +
            "rents keep climbing until only one player is left.",
        seconds = 4f,
    ) { t ->
        backdrop(Back)
        val k = ease(t, 0.3f, 1.8f)
        listOf(36f, 27f, 18f).forEachIndexed { p, h ->
            val x = 20f + p * 23f
            box(x, 50f - h * k, 15f, h * k, playerColors[p])
            label(BoomtownState.PLAYER_NAMES[p], x + 7.5f, 55f, 4.5f)
        }
        if (t > 1.8f) label("You win! 🎉", 27.5f, 8f, 6f, Gold)
    },
)
