package com.thomasgleiforst.androidgame.tutorial

import androidx.compose.ui.graphics.Color
import com.thomasgleiforst.androidgame.alchemy.AlchemyState
import com.thomasgleiforst.androidgame.alchemy.Move
import com.thomasgleiforst.androidgame.alchemy.WordGraph

private val Violet = Color(0xFFB388FF)
private val Elixir = Color(0xFF4DD0B5)
private val Gold = Color(0xFFE8C25A)
private val Fill = Color(0xFF2B2538)
private val Edge = Color(0xFF443B55)
private val Match = Color(0xFF3FA372)
private val Dim = Color(0xFFA79FB5)

/** The words in the pictures. A test checks they're real words, one move apart. */
internal object AlchemyWords {
    val chain = listOf("cold", "cord", "chord")
    val moves = listOf("cold" to "cord", "cord" to "chord", "plate" to "late", "late" to "tale")
}

private fun Stage.word(word: String, x: Float, y: Float, size: Float, edge: Color = Edge, alpha: Float = 1f, fill: (Int) -> Color = { Fill }) {
    val step = size + 1f
    val left = x - (word.length * step - 1f) / 2f
    word.forEachIndexed { i, c ->
        box(left + i * step, y - size / 2f, size, size, fill(i).fade(alpha))
        box(left + i * step, y - size / 2f, size, size, edge.fade(alpha), outline = 0.5f)
        label(c.uppercase(), left + i * step + size / 2f, y, size * 0.55f, Color.White.fade(alpha))
    }
}

private fun Stage.flask(drops: Float, x: Float, y: Float, w: Float) {
    box(x, y, w, 5f, Color(0xFF241F2E), round = 2.5f)
    box(x, y, w * drops / AlchemyState.MAX_DROPS, 5f, Elixir, round = 2.5f)
}

internal val alchemyTutorial = listOf(
    TutorialStep(
        "Turn one word into another",
        "Get from the top word to the gold goal one step at a time. Every step has to be a real word of ${WordGraph.MIN_LENGTH} " +
            "to ${WordGraph.MAX_LENGTH} letters. Par is the fewest steps it can take.",
        seconds = 4.5f,
    ) { t ->
        val (start, middle, goal) = AlchemyWords.chain
        word(start, 50f, 11f, 10f)
        if (t > 0.8f) word(middle, 50f, 28f, 10f, alpha = part(t, 0.8f, 1.2f))
        val done = part(t, 2.2f, 2.6f)
        word(goal, 50f, 47f, 10f, edge = Gold) { if (done > 0f) Color(0xFF8A7434).fade(0.4f + 0.6f * done) else Fill }
        if (done >= 1f) label("Perfect!", 14f, 28f, 5f, Gold)
        label("Goal", 13f, 47f, 5f, Gold)
    },
    TutorialStep(
        "Four kinds of move",
        "Change one letter, add one, drop one, or shuffle them all into a new word.",
        seconds = 6f,
    ) { t ->
        val i = (t / 1.5f).toInt().coerceIn(0, 3)
        val k = part(t - i * 1.5f, 0.3f, 0.6f)
        val (from, to) = AlchemyWords.moves[i]
        val move = WordGraph.classify(from, to) ?: Move.CHANGE
        label("${move.symbol}  ${move.label}", 50f, 9f, 6.5f, Violet)
        word(from, 50f, 25f, 11f)
        // Light up the letter that's new or different.
        val fresh = when (move) {
            Move.CHANGE -> to.indices.first { to[it] != from[it] }
            Move.ADD -> to.indices.first { it >= from.length || to[it] != from[it] }
            else -> -1
        }
        word(to, 50f, 44f, 11f, alpha = k) { if (it == fresh) Match else Fill }
    },
    TutorialStep(
        "Mind your elixir",
        "Each word costs a drop of elixir, and finishing pours back as many drops as par. So a perfect chain is free, and " +
            "every extra step costs you. The run ends when the flask is dry.",
        seconds = 4.5f,
    ) { t ->
        val drops = if (t < 1f) 10 else if (t < 2f) 9 else if (t < 3f) 8 else 10
        label("$drops drops", 50f, 16f, 8f, Elixir)
        flask(drops.toFloat(), 20f, 24f, 60f)
        val text = if (t < 1f) AlchemyWords.chain[0] else if (t < 2f) AlchemyWords.chain[1] else AlchemyWords.chain[2]
        word(text, 38f, 44f, 9f, edge = if (t >= 2f) Gold else Violet)
        val note = if (t < 1f) "" else if (t < 3f) "-1 drop" else "+2 back"
        label(note, 81f, 44f, 6f, if (t < 3f) Dim else Elixir)
    },
    TutorialStep(
        "Score more",
        "Finishing in par doubles your points. Using different kinds of move in one chain adds 25% for each extra kind.",
        seconds = 4f,
    ) { t ->
        word(AlchemyWords.chain.first(), 24f, 14f, 7f); label("→", 50f, 14f, 6f, Dim); word(AlchemyWords.chain.last(), 77f, 14f, 7f, edge = Gold)
        label("In par", 32f, 31f, 5.5f, Color.White.fade(part(t, 0.5f, 0.9f))); label("x2", 74f, 31f, 7f, Gold.fade(part(t, 0.5f, 0.9f)))
        label("Two kinds of move", 32f, 42f, 4.6f, Color.White.fade(part(t, 1.3f, 1.7f))); label("+25%", 74f, 42f, 7f, Violet.fade(part(t, 1.3f, 1.7f)))
        label("500 points", 50f, 54f, 6f, Gold.fade(part(t, 2.2f, 2.6f)))
    },
    TutorialStep(
        "Helpful buttons",
        "Edit copies your current word so you only change what you need. Undo goes back a word, but doesn't return its drop. " +
            "Hint shows a good next word for ${AlchemyState.HINT_COST} drop and half the points. Skip costs ${AlchemyState.SKIP_COST} drops.",
        seconds = 4f,
    ) { t ->
        val on = t.toInt().coerceIn(0, 3)
        listOf("Edit", "Undo", "Hint", "Skip").forEachIndexed { i, name ->
            val x = 28f + (i % 2) * 44f
            val y = 18f + (i / 2) * 23f
            box(x - 19f, y - 8f, 38f, 16f, if (i == on) Violet else Fill, round = 8f)
            label(name, x, y, 7f, if (i == on) Color(0xFF15121C) else Color.White)
        }
    },
)
