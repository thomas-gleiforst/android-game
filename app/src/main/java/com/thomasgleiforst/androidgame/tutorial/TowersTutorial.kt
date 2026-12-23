package com.thomasgleiforst.androidgame.tutorial

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import com.thomasgleiforst.androidgame.towers.ButtonBg
import com.thomasgleiforst.androidgame.towers.EnemyKind
import com.thomasgleiforst.androidgame.towers.PanelBg
import com.thomasgleiforst.androidgame.towers.TowerType
import com.thomasgleiforst.androidgame.towers.TowersState
import com.thomasgleiforst.androidgame.towers.drawBullet
import com.thomasgleiforst.androidgame.towers.drawEffect
import com.thomasgleiforst.androidgame.towers.drawEnemy
import com.thomasgleiforst.androidgame.towers.drawGrass
import com.thomasgleiforst.androidgame.towers.drawMergeGlow
import com.thomasgleiforst.androidgame.towers.drawMintCoin
import com.thomasgleiforst.androidgame.towers.drawSelection
import com.thomasgleiforst.androidgame.towers.drawShell
import com.thomasgleiforst.androidgame.towers.drawTower
import com.thomasgleiforst.androidgame.towers.drawTrack
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.sin

private val Gold = Color(0xFFFFD54F)
private const val UP = -PI.toFloat() / 2f

/** A map cell, about as big as on a phone. */
private const val CELL = 14f

/** One of each kind of enemy, facing right, just to be drawn. */
private val models = EnemyKind.entries.associateWith { TowersState.Enemy(it, 1f, 0).apply { dirX = 1f; dirY = 0f } }

private fun Stage.grass(cell: Float = CELL) {
    for (r in 0 until ceil(60f / cell).toInt()) for (c in 0 until ceil(100f / cell).toInt()) {
        drawGrass(c, r, px(c * cell, r * cell), cell * u)
    }
}

/** The enemies' path through [points]. */
private fun Stage.track(t: Float, vararg points: Pair<Float, Float>) {
    val path = Path()
    points.forEachIndexed { i, (x, y) -> px(x, y).let { if (i == 0) path.moveTo(it.x, it.y) else path.lineTo(it.x, it.y) } }
    drawTrack(path, CELL * u, t.toDouble())
}

private fun Stage.tower(type: TowerType, x: Float, y: Float, size: Float = CELL, level: Int = 1, spec: Int = 0, aim: Float = UP, stars: Int = 0) =
    drawTower(type, level, spec, px(x, y), size * u, aim, 0f, stars)

private fun Stage.enemy(kind: EnemyKind, x: Float, y: Float, health: Float = 1f, slowed: Boolean = false) {
    val model = models.getValue(kind)
    model.hp = health
    model.slowTime = if (slowed) 1f else 0f
    drawEnemy(model, px(x, y), CELL * u)
}

/** One of the game's own effects at [x], [y], [k] of the way through. */
private fun Stage.effect(type: TowersState.FxType, x: Float, y: Float, k: Float, cell: Float = CELL, setUp: TowersState.Fx.() -> Unit = {}) {
    if (k <= 0f || k >= 1f) return
    val fx = TowersState.Fx(type, x / cell, y / cell, 1f).apply { age = k; setUp() }
    drawEffect(fx, cell * u, measurer) { cx, cy -> px(cx * cell, cy * cell) }
}

private fun Stage.button(text: String, x: Float, y: Float, w: Float, color: Color = ButtonBg) {
    box(x - w / 2f, y - 5f, w, 10f, color, round = 2.5f)
    label(text, x, y, 4.2f)
}

internal val towersTutorial = listOf(
    TutorialStep(
        "Build a tower",
        "Tap a tower card at the bottom, then tap the grass to build it there. Each one costs gold, and popping enemies " +
            "earns more. Corners of the path are good spots because enemies stay in range for longer.",
        seconds = 4f,
    ) { t ->
        grass()
        track(t, 0f to 7f, 49f to 7f, 49f to 35f, 100f to 35f)
        if (t > 2.3f) tower(TowerType.DART, 35f, 21f)
        box(0f, 38f, 100f, 22f, PanelBg, round = 0f)
        listOf(TowerType.DART, TowerType.CANNON, TowerType.FROST, TowerType.ZAP).forEachIndexed { i, type ->
            val chosen = i == 0 && t > 0.9f
            val x = 15f + i * 23.3f
            box(x - 10f, 39.5f, 20f, 19f, if (chosen) Color(0xFF557A3A) else ButtonBg, round = 3f)
            if (chosen) box(x - 10f, 39.5f, 20f, 19f, Color.White, round = 3f, outline = 0.6f)
            tower(type, x, 45.2f, 10f)
            label(type.title, x, 52.3f, 3.3f)
            label("${type.cost}", x, 55.9f, 3.3f, Gold)
        }
        val k = ease(t, 1.2f, 2.1f)
        finger(mix(17f, 37f, k), mix(48f, 23f, k), down = t in 0.7f..1.1f || t in 2.2f..2.6f)
    },
    TutorialStep(
        "Stop them getting through",
        "Towers shoot by themselves at anything in range. Each enemy that reaches the end of the path costs lives, and " +
            "you have ${TowersState.START_LIVES}. The run ends when they're gone.",
        seconds = 4f,
    ) { t ->
        grass()
        val y = 21f
        track(t, 0f to y, 100f to y)
        val x = -8f + t * 26f
        val alive = t < 2.6f
        drawSelection(px(49f, 35f), CELL * u, TowerType.DART.range)
        tower(TowerType.DART, 49f, 35f, aim = if (alive) atan2(y - 35f, x - 49f) else atan2(y - 35f, 59.6f - 49f))
        if (alive) {
            enemy(EnemyKind.GRUNT, x, y, health = 1f - 0.25f * ((t - 1.3f) / 0.4f + 1f).toInt().coerceIn(0, 3))
            if (t > 0.9f) {
                val k = ((t - 0.9f) / 0.4f) % 1f
                drawBullet(px(mix(49f, x, k), mix(35f, y, k)), CELL * u)
            }
        } else {
            effect(TowersState.FxType.POP, 59.6f, y, part(t, 2.6f, 3.1f)) { radius = EnemyKind.GRUNT.size; tint = EnemyKind.GRUNT.ordinal }
            effect(TowersState.FxType.TEXT, 59.6f, y - 3f, part(t, 2.6f, 3.8f)) { text = "+${EnemyKind.GRUNT.reward}"; tint = TowersState.TINT_GOLD }
        }
    },
    TutorialStep(
        "Upgrade your towers",
        "Tap a tower to upgrade it. After two upgrades you choose one of two specialisations. A Dart can become a Triple " +
            "Shot that hits three enemies at once, or a Sharpshooter with huge range.",
        seconds = 5f,
    ) { t ->
        grass(28f)
        box(0f, 41f, 100f, 19f, PanelBg, round = 0f)
        val level = if (t < 1.2f) 1 else if (t < 2.2f) 2 else 3
        if (t < 3.2f) {
            tower(TowerType.DART, 42f, 14f, 28f, level = level)
            if (level < 3) button("Upgrade to level ${level + 1}", 50f, 50.5f, 60f)
            finger(78f, 53f, down = t in 1f..1.4f || t in 2f..2.4f)
        } else {
            tower(TowerType.DART, 14f, 14f, 28f, level = 4, spec = 1)
            tower(TowerType.DART, 70f, 14f, 28f, level = 4, spec = 2)
            label("or", 42f, 14f, 6f)
            button(TowerType.DART.specA, 26f, 50.5f, 44f)
            button(TowerType.DART.specB, 74f, 50.5f, 44f)
        }
    },
    TutorialStep(
        "Pick the right tower",
        "Cannons splash crowds, Frost slows, and Zap and Beam cut through armoured tanks. The Next line at the bottom " +
            "shows what the coming wave brings. A card explains the trickiest enemies when they first turn up.",
        seconds = 4f,
    ) { t ->
        grass()
        val k = t % 1f
        // Cannon: a shell lands among a swarm.
        for (i in 0..2) enemy(EnemyKind.SWARM, 57f + 6f * i, if (i == 1) 7f else 11f)
        tower(TowerType.CANNON, 21f, 9f, aim = 0f)
        if (k < 0.5f) drawShell(px(mix(21f, 62f, k * 2f), 9f), CELL * u, k * 2f)
        effect(TowersState.FxType.BLAST, 62f, 9f, (k - 0.5f) / 0.45f) { radius = 0.9f }
        // Frost: a pulse rings the runner in ice.
        enemy(EnemyKind.RUNNER, 40f, 30f, slowed = t > 0.3f)
        tower(TowerType.FROST, 21f, 30f)
        effect(TowersState.FxType.PULSE, 21f, 30f, k / 0.45f) { radius = TowerType.FROST.range; tint = TowersState.TINT_FROST }
        // Zap: lightning straight through a tank's armour.
        tower(TowerType.ZAP, 21f, 51f)
        enemy(EnemyKind.TANK, 62f, 51f, health = 1f - 0.2f * t.toInt())
        effect(TowersState.FxType.BOLT, 21f, 51f, k / 0.4f) { points = listOf(21f / CELL to 51f / CELL, 62f / CELL to 51f / CELL) }
        label("Splash", 85f, 9f, 5f); label("Slow", 85f, 30f, 5f); label("Pierce", 85f, 51f, 5f)
    },
    TutorialStep(
        "Collect coins, call waves early",
        "Mint towers drop coins during a wave: tap them before they vanish. When you feel ready, tap Send wave instead " +
            "of waiting. From the second wave on, that pays bonus gold.",
        seconds = 4.5f,
    ) { t ->
        grass(20f)
        tower(TowerType.MINT, 30f, 30f, 20f)
        if (t < 1.8f) drawMintCoin(px(50f, 20f + sin(t * 4f)), 20f * u, part(t, 0.2f, 0.4f))
        else effect(TowersState.FxType.TEXT, 50f, 20f, part(t, 1.8f, 2.8f), cell = 20f) { text = "+3"; tint = TowersState.TINT_GOLD }
        box(0f, 41f, 100f, 19f, PanelBg, round = 0f)
        box(4f, 43.5f, 72f, 14f, Color(0xFFEF6C00), round = 2.5f)
        label("Send wave 4  +20 gold", 8f, 50.5f, 4.7f, fromLeft = true)
        box(79f, 43.5f, 17f, 14f, ButtonBg, round = 2.5f)
        label("1×", 87.5f, 50.5f, 6f)
        val k = ease(t, 2.1f, 3f)
        finger(mix(52f, 68f, k), mix(22f, 53f, k), down = t in 1.6f..2f || t in 3.2f..3.7f)
    },
    TutorialStep(
        "Merge for stars",
        "Two specialised towers of the same type and star rank can merge into one with an extra star, up to " +
            "${TowersState.MAX_STARS}. It hits much harder and frees up a space. Tap a tower, tap Merge, then tap its partner.",
        seconds = 4f,
    ) { t ->
        val cell = 24f
        grass(cell)
        val merged = t > 1.5f
        tower(TowerType.CANNON, 36f, 36f, cell, level = 4, spec = 1, stars = if (merged) 1 else 0)
        if (!merged) {
            tower(TowerType.CANNON, 60f, 36f, cell, level = 4, spec = 1)
            drawSelection(px(36f, 36f), cell * u, 0f)
            drawMergeGlow(px(60f, 36f), cell * u, 0.5f + 0.5f * sin(t * 8f))
            finger(mix(80f, 63f, ease(t, 0.3f, 1f)), 40f, down = t > 1.2f)
        } else {
            effect(TowersState.FxType.PULSE, 36f, 36f, part(t, 1.5f, 2.2f), cell) { radius = 2f; tint = TowersState.TINT_GOLD }
            label("★ Merged!", 36f, 17f, 7f, Gold)
        }
    },
)
