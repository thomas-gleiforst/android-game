package com.thomasgleiforst.androidgame.tutorial

import androidx.compose.ui.graphics.Color
import com.thomasgleiforst.androidgame.towers.EnemyKind
import com.thomasgleiforst.androidgame.towers.TowerType
import com.thomasgleiforst.androidgame.towers.TowersState
import com.thomasgleiforst.androidgame.towers.drawEnemy
import com.thomasgleiforst.androidgame.towers.drawTower
import kotlin.math.PI
import kotlin.math.atan2

private val Grass = Color(0xFF558B2F)
private val Dirt = Color(0xFFD7B37A)
private val Gold = Color(0xFFFFD54F)
private const val UP = -PI.toFloat() / 2f

/** One of each kind of enemy, facing right, just to be drawn. */
private val models = EnemyKind.entries.associateWith { TowersState.Enemy(it, 1f, 0).apply { dirX = 1f; dirY = 0f } }

private fun Stage.field(pathY: Float) {
    box(0f, 0f, 100f, 60f, Grass, round = 0f)
    box(0f, pathY - 5.5f, 100f, 11f, Dirt, round = 0f)
}

private fun Stage.tower(type: TowerType, x: Float, y: Float, size: Float, level: Int = 1, spec: Int = 0, aim: Float = UP, stars: Int = 0) =
    drawTower(type, level, spec, px(x, y), size * u, aim, 0f, stars)

private fun Stage.enemy(kind: EnemyKind, x: Float, y: Float, size: Float = 14f) = drawEnemy(models.getValue(kind), px(x, y), size * u)

private fun Stage.button(text: String, x: Float, y: Float, w: Float, color: Color = Color(0xFF3B5329)) {
    box(x - w / 2f, y - 4.5f, w, 9f, color)
    label(text, x, y, 4f)
}

internal val towersTutorial = listOf(
    TutorialStep(
        "Build a tower",
        "Tap a tower card at the bottom, then tap the grass to build it there. Each one costs gold, and popping enemies " +
            "earns more. Corners of the path are good spots, because enemies stay in range for longer.",
        seconds = 4f,
    ) { t ->
        field(16f)
        box(0f, 42f, 100f, 18f, Color(0xFF22311A), round = 0f)
        listOf(TowerType.DART, TowerType.CANNON, TowerType.FROST, TowerType.ZAP).forEachIndexed { i, type ->
            val chosen = i == 0 && t > 0.9f
            box(8f + i * 22f, 43.5f, 18f, 15f, if (chosen) Color(0xFF557A3A) else Color(0xFF3B5329))
            if (chosen) box(8f + i * 22f, 43.5f, 18f, 15f, Color.White, outline = 0.6f)
            tower(type, 17f + i * 22f, 49f, 10f)
            label("${type.cost}", 17f + i * 22f, 56f, 3.6f, Gold)
        }
        if (t > 2.3f) tower(TowerType.DART, 58f, 31f, 14f * (0.7f + 0.3f * part(t, 2.3f, 2.5f)))
        val k = ease(t, 1.2f, 2.1f)
        finger(mix(19f, 60f, k), mix(51f, 33f, k), down = t in 0.7f..1.1f || t in 2.2f..2.6f)
    },
    TutorialStep(
        "Stop them getting through",
        "Towers shoot by themselves at anything in range. Each enemy that reaches the end of the path costs lives, and " +
            "you have ${TowersState.START_LIVES}. The run ends when they're gone.",
        seconds = 4f,
    ) { t ->
        field(18f)
        val x = -8f + t * 26f
        val alive = t < 2.6f
        val aim = if (alive) atan2(18f - 38f, x - 56f) else UP
        disc(56f, 38f, 32f, Color(0x55FFFFFF), outline = 0.4f)
        tower(TowerType.DART, 56f, 38f, 16f, aim = aim)
        if (alive) {
            enemy(EnemyKind.GRUNT, x, 18f, 18f)
            val hp = 1f - part(t, 1.4f, 2.6f)
            box(x - 5f, 9.5f, 10f, 1.6f, Color(0x88000000), round = 0.8f)
            box(x - 5f, 9.5f, 10f * hp, 1.6f, Color(0xFF69F0AE), round = 0.8f)
            if (t > 1.3f) {
                val k = (t * 2.5f) % 1f
                disc(mix(56f, x, k), mix(38f, 18f, k), 1f, Color(0xFFFFF59D))
            }
        } else {
            val k = part(t, 2.6f, 3.4f)
            disc(59.6f, 18f, 4f + 6f * k, Color.White.fade(1f - k), outline = 1f)
            label("+3 gold", 59.6f, 12f - 5f * k, 5f, Gold.fade(1f - part(t, 3.2f, 3.8f)))
        }
    },
    TutorialStep(
        "Upgrade your towers",
        "Tap a tower to upgrade it. After two upgrades you choose one of two specialisations. A Dart can become a Triple " +
            "Shot that hits three enemies at once, or a Sharpshooter with huge range.",
        seconds = 5f,
    ) { t ->
        box(0f, 0f, 100f, 60f, Grass, round = 0f)
        val level = if (t < 1.2f) 1 else if (t < 2.2f) 2 else 3
        if (t < 3.2f) {
            tower(TowerType.DART, 50f, 24f, 26f, level = level)
            button("Upgrade", 50f, 50f, 34f)
            finger(62f, 52f, down = t in 1f..1.4f || t in 2f..2.4f)
        } else {
            tower(TowerType.DART, 27f, 24f, 26f, level = 4, spec = 1)
            tower(TowerType.DART, 73f, 24f, 26f, level = 4, spec = 2)
            label("or", 50f, 24f, 5f)
            button(TowerType.DART.specA, 27f, 48f, 38f)
            button(TowerType.DART.specB, 73f, 48f, 38f)
        }
    },
    TutorialStep(
        "Pick the right tower",
        "Cannons splash crowds, Frost slows, and Zap and Beam cut through armoured tanks. The Next line at the bottom " +
            "shows what the coming wave brings. A card explains the trickiest enemies when they first turn up.",
        seconds = 4f,
    ) { t ->
        box(0f, 0f, 100f, 60f, Grass, round = 0f)
        val hit = kotlin.math.abs(1f - (t % 1f) * 2f)
        listOf(
            Triple(TowerType.CANNON, EnemyKind.SWARM, "Splash"),
            Triple(TowerType.FROST, EnemyKind.RUNNER, "Slow"),
            Triple(TowerType.ZAP, EnemyKind.TANK, "Pierce"),
        ).forEachIndexed { i, (type, kind, word) ->
            val y = 11f + i * 19f
            line(26f, y, 26f + 26f * (1f - hit), y, Color(0xFFFFF59D), 0.8f)
            tower(type, 18f, y, 15f, aim = 0f)
            if (kind == EnemyKind.SWARM) for (k in 0..2) enemy(kind, 56f + 6f * k, y + (if (k == 1) -3f else 2f), 18f)
            else enemy(kind, 62f, y, 18f)
            label(word, 84f, y, 5f)
        }
    },
    TutorialStep(
        "Collect coins, call waves early",
        "Mint towers drop coins during a wave: tap them before they vanish. When you feel ready, tap Send wave instead " +
            "of waiting. From the second wave on, that pays bonus gold.",
        seconds = 4.5f,
    ) { t ->
        box(0f, 0f, 100f, 60f, Grass, round = 0f)
        tower(TowerType.MINT, 26f, 26f, 18f)
        if (t < 1.8f) {
            disc(44f, 16f, 3.4f * (0.4f + 0.6f * part(t, 0.2f, 0.5f)), Color(0xFFFFC107))
            disc(43f, 15f, 1f, Color(0xFFFFF59D))
        } else label("+3", 44f, 16f - 5f * part(t, 1.8f, 2.6f), 6f, Gold.fade(1f - part(t, 2.3f, 2.8f)))
        button("Send wave 4  +20 gold", 50f, 50f, 60f, Color(0xFFEF6C00))
        val k = ease(t, 2.1f, 3f)
        finger(mix(46f, 70f, k), mix(18f, 52f, k), down = t in 1.6f..2f || t in 3.2f..3.7f)
    },
    TutorialStep(
        "Merge for stars",
        "Two specialised towers of the same type and star rank can merge into one with an extra star, up to " +
            "${TowersState.MAX_STARS}. It hits much harder and frees up a space. Tap a tower, tap Merge, then tap its partner.",
        seconds = 4f,
    ) { t ->
        box(0f, 0f, 100f, 60f, Grass, round = 0f)
        val k = ease(t, 1.2f, 2f)
        if (k < 1f) {
            tower(TowerType.CANNON, mix(70f, 30f, k), 32f, 22f, level = 4, spec = 1)
            tower(TowerType.CANNON, 30f, 32f, 22f, level = 4, spec = 1)
            if (t < 1.2f) label("+", 50f, 32f, 10f)
        } else {
            disc(30f, 32f, 12f + 14f * part(t, 2f, 2.6f), Gold.fade(1f - part(t, 2f, 2.6f)), outline = 1.2f)
            tower(TowerType.CANNON, 30f, 32f, 24f, level = 4, spec = 1, stars = 1)
            label("Merged!", 68f, 32f, 8f, Gold)
        }
    },
)
