package com.thomasgleiforst.androidgame.tutorial

import androidx.compose.ui.graphics.Color

private val Block = Color(0xFFEF5350)
private val Player = Color(0xFFFFD54F)

private fun Stage.block(x: Float, y: Float, size: Float) = box(x - size / 2f, y - size / 2f, size, size, Block, round = 0f)

internal val dodgeTutorial = listOf(
    TutorialStep(
        "Drag to dodge",
        "Slide your finger left and right anywhere on the screen. The yellow ball follows it. Touching a red block ends " +
            "the run.",
        seconds = 4f,
    ) { t ->
        backdrop(Color(0xFF101418))
        block(30f, -10f + t * 32f, 9f)
        block(62f, -38f + t * 32f, 11f)
        val x = if (t < 2f) mix(30f, 62f, ease(t, 0.5f, 1.2f)) else mix(62f, 30f, ease(t, 2f, 2.7f))
        disc(x, 44f, 4f, Player)
        finger(x, 54f, down = true)
    },
    TutorialStep(
        "It keeps speeding up",
        "Your score is how many seconds you last. Blocks come faster and more often the longer you survive, so stay near " +
            "the middle to keep both ways out open.",
        seconds = 4f,
    ) { t ->
        backdrop(Color(0xFF101418))
        val fall = t * t * 14f
        listOf(20f to 0f, 78f to 30f, 34f to 70f, 66f to 100f, 22f to 135f, 80f to 165f).forEach { (x, wait) -> block(x, fall - wait - 5f, 9f) }
        disc(50f, 48f, 4f, Player)
        label("${t.toInt() * 10} s", 88f, 7f, 6f)
    },
)
