package com.thomasgleiforst.androidgame.tutorial

import androidx.compose.ui.graphics.Color
import com.thomasgleiforst.androidgame.alchemy.AlchemyState
import com.thomasgleiforst.androidgame.alchemy.Move
import com.thomasgleiforst.androidgame.alchemy.WordGraph

private val Back = Color(0xFF15121C)
private val Violet = Color(0xFFB388FF)
private val Elixir = Color(0xFF4DD0B5)
private val Gold = Color(0xFFE8C25A)
private val Fill = Color(0xFF241F2E)
private val Edge = Color(0xFF443B55)
private val Match = Color(0xFF3FA372)
private val Dim = Color(0xFFA79FB5)
private val Warn = Color(0xFFE59A4C)

/** The words in the pictures. A test checks they're real words, one move apart. */
internal object AlchemyWords {
    val chain = listOf("cold", "cord", "chord")
    val moves = listOf("cold" to "cord", "cord" to "chord", "plate" to "late", "late" to "tale")
}

/** A row of the game's letter tiles, centred on [x], [y]. */
private fun Stage.word(
    word: String, x: Float, y: Float, size: Float, edge: (Int) -> Color = { Edge }, alpha: Float = 1f, ink: Color = Color.White, fill: (Int) -> Color = { Fill },
) {
    val step = size * 1.11f
    val left = x - (word.length * step - size * 0.11f) / 2f
    val round = size * 0.13f
    word.forEachIndexed { i, c ->
        box(left + i * step, y - size / 2f, size, size, fill(i).fade(alpha), round)
        box(left + i * step, y - size / 2f, size, size, edge(i).fade(alpha), round, outline = size * 0.045f)
        label(c.uppercase(), left + i * step + size / 2f, y, size * 0.5f, ink.fade(alpha))
    }
}

/** A word in the chain on the way to [goal]: letters already in the right place are green, and the [current] word has a violet edge. */
private fun Stage.link(word: String, goal: String, x: Float, y: Float, size: Float, current: Boolean) {
    word(word, x, y, size, edge = { if (current) Violet else Edge }, alpha = if (current || word == goal) 1f else 0.6f) {
        if (word == goal) Gold.copy(alpha = 0.85f) else if (it < goal.length && word[it] == goal[it]) Match else Fill
    }
}

/** The goal before it's reached. */
private fun Stage.goal(word: String, x: Float, y: Float, size: Float) = word(word, x, y, size, edge = { Gold }, ink = Gold)

private fun Stage.move(from: String, to: String, x: Float, y: Float, size: Float, color: Color = Dim) {
    val move = WordGraph.classify(from, to) ?: return
    label("${move.symbol}  ${move.label}", x, y, size, color, bold = false)
}

private fun Stage.flask(drops: Int, x: Float, y: Float, w: Float) {
    val h = w * 0.12f
    box(x, y, w, h, Fill, round = h / 2f)
    box(x, y, w * drops / AlchemyState.MAX_DROPS, h, if (drops <= 3) Warn else Elixir, round = h / 2f)
    box(x, y, w, h, Edge, round = h / 2f, outline = 0.4f)
}

internal val alchemyTutorial = listOf(
    TutorialStep(
        "Turn one word into another",
        "Get from the top word to the gold goal one step at a time. Every step has to be a real word of ${WordGraph.MIN_LENGTH} " +
            "to ${WordGraph.MAX_LENGTH} letters. Par is the fewest steps it can take.",
        seconds = 4.5f,
    ) { t ->
        backdrop(Back)
        val (start, middle, goal) = AlchemyWords.chain
        val size = 11f
        link(start, goal, 50f, 8f, size, current = t < 1f)
        if (t > 1f) { move(start, middle, 50f, 17f, 3.8f); link(middle, goal, 50f, 26f, size, current = t < 2.4f) }
        if (t > 2.4f) {
            move(middle, goal, 50f, 35f, 3.8f); link(goal, goal, 50f, 44f, size, current = true)
            label("Perfect!", 50f, 55f, 5.5f, Match)
        } else { label("goal", 50f, 42f, 4f, Gold, bold = false); goal(goal, 50f, 51.5f, size) }
    },
    TutorialStep(
        "Four kinds of move",
        "Change one letter, add one, drop one, or shuffle them all into a new word.",
        seconds = 6f,
    ) { t ->
        backdrop(Back)
        val i = (t / 1.5f).toInt().coerceIn(0, 3)
        val k = part(t - i * 1.5f, 0.3f, 0.6f)
        val (from, to) = AlchemyWords.moves[i]
        word(from, 50f, 14f, 13f)
        move(from, to, 50f, 30f, 6f, Violet)
        // Ring the letter that's new or different.
        val fresh = when (WordGraph.classify(from, to)) {
            Move.CHANGE -> to.indices.first { to[it] != from[it] }
            Move.ADD -> to.indices.first { it >= from.length || to[it] != from[it] }
            else -> -1
        }
        word(to, 50f, 46f, 13f, edge = { if (it == fresh) Violet else Edge }, alpha = k)
    },
    TutorialStep(
        "Mind your elixir",
        "Each word costs a drop of elixir, and finishing pours back as many drops as par. So a perfect chain is free, and " +
            "every extra step costs you. The run ends when the flask is dry.",
        seconds = 4.5f,
    ) { t ->
        backdrop(Back)
        val drops = if (t < 1f) 10 else if (t < 2f) 9 else if (t < 3f) 8 else 10
        label("$drops drops", 50f, 10f, 7.5f, Elixir)
        flask(drops, 22f, 17f, 56f)
        val step = t.toInt().coerceAtMost(2)
        link(AlchemyWords.chain[step], AlchemyWords.chain.last(), 37f, 42f, 11f, current = true)
        val note = if (t < 1f) "" else if (t < 3f) "−1 drop" else "+2 drops"
        label(note, 85f, 42f, 5.5f, if (t < 3f) Warn else Elixir)
    },
    TutorialStep(
        "Score more",
        "Finishing in par doubles your points. Using different kinds of move in one chain adds 25% for each extra kind.",
        seconds = 4f,
    ) { t ->
        backdrop(Back)
        val (start, middle, goal) = AlchemyWords.chain
        link(start, goal, 16f, 12f, 5.6f, current = false); link(middle, goal, 46f, 12f, 5.6f, current = false); link(goal, goal, 80f, 12f, 5.6f, current = true)
        move(start, middle, 31f, 21f, 3.6f); move(middle, goal, 63f, 21f, 3.6f)
        val par = part(t, 0.5f, 0.9f)
        val flair = part(t, 1.3f, 1.7f)
        label("In par", 32f, 31f, 5.5f, Color.White.fade(par)); label("×2", 76f, 31f, 7f, Gold.fade(par))
        label("Two kinds of move", 32f, 41f, 4.6f, Color.White.fade(flair)); label("flair ×1.25", 76f, 41f, 5.5f, Violet.fade(flair))
        label("Perfect! +500", 50f, 53f, 7f, Match.fade(part(t, 2.2f, 2.6f)))
    },
    TutorialStep(
        "Helpful buttons",
        "Edit copies your current word so you only change what you need. Undo goes back a word, but doesn't return its drop. " +
            "Hint shows a good next word for ${AlchemyState.HINT_COST} drop and half the points. Skip costs ${AlchemyState.SKIP_COST} drops.",
        seconds = 6f,
    ) { t ->
        backdrop(Back)
        val on = (t / 1.5f).toInt().coerceIn(0, 3)
        val word = AlchemyWords.chain[1]
        link(word, AlchemyWords.chain.last(), 50f, 13f, 12f, current = true)
        val notes = listOf("Start from ${word.uppercase()}", "Back to ${AlchemyWords.chain[0].uppercase()}", "−${AlchemyState.HINT_COST} drop, half points", "−${AlchemyState.SKIP_COST} drops")
        label(notes[on], 50f, 30f, 5.5f, Dim)
        var x = 3f
        listOf(Triple("Edit ${word.uppercase()}", 32f, Color.White), Triple("Undo", 18.6f, Color.White), Triple("Hint", 18.6f, Violet), Triple("Skip", 18.6f, Warn))
            .forEachIndexed { i, (name, w, ink) ->
                box(x, 41f, w, 11f, Fill, round = 5.5f)
                if (i == on) box(x, 41f, w, 11f, Color.White, round = 5.5f, outline = 0.7f)
                label(name, x + w / 2f, 46.5f, 4.8f, ink)
                x += w + 2.1f
            }
    },
)
