package com.thomasgleiforst.androidgame.towers

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.thomasgleiforst.androidgame.Game
import com.thomasgleiforst.androidgame.common.GameFrame
import com.thomasgleiforst.androidgame.common.PausedOverlay
import com.thomasgleiforst.androidgame.common.rememberGameLoop
import com.thomasgleiforst.androidgame.common.rememberHighScores
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

private val GrassA = Color(0xFF558B2F)
private val GrassB = Color(0xFF5D9732)
private val PathColor = Color(0xFFD7B37A)
private val PathEdge = Color(0xFFA8844F)
private val Gold = Color(0xFFFFD54F)
private val PanelBg = Color(0xFF22311A)
private val ButtonBg = Color(0xFF3B5329)
private val Muted = Color(0xFFB0BEC5)

private fun TowerType.color() = when (this) {
    TowerType.DART -> Color(0xFF66BB6A)
    TowerType.CANNON -> Color(0xFF37474F)
    TowerType.FROST -> Color(0xFF81D4FA)
    TowerType.ZAP -> Color(0xFF7E57C2)
    TowerType.MINT -> Color(0xFFFFC107)
    TowerType.BEAM -> Color(0xFF00897B)
}

private fun EnemyKind.color() = when (this) {
    EnemyKind.GRUNT -> Color(0xFFD32F2F)
    EnemyKind.RUNNER -> Color(0xFFFF8F00)
    EnemyKind.SWARM -> Color(0xFFC0CA33)
    EnemyKind.TANK -> Color(0xFF607D8B)
    EnemyKind.SPLITTER -> Color(0xFF8E24AA)
    EnemyKind.HEALER -> Color(0xFFF5F5F5)
    EnemyKind.BOSS -> Color(0xFF880E4F)
}

private fun tintColor(tint: Int) = when (tint) {
    TowersState.TINT_GOLD -> Gold
    TowersState.TINT_FROST -> Color(0xFFB3E5FC)
    TowersState.TINT_HEAL -> Color(0xFF69F0AE)
    else -> Color.White
}

@Composable
fun TowersScreen(state: TowersState, onExit: () -> Unit) {
    val scores = rememberHighScores()
    var best by remember { mutableIntStateOf(scores.best(Game.TINY_TOWERS.name)) }
    var newBest by remember { mutableStateOf(false) }
    var speed by remember { mutableIntStateOf(1) }
    val measurer = rememberTextMeasurer()
    val frame by rememberGameLoop { dt ->
        val wasOver = state.isGameOver
        repeat(speed) { state.update(dt) }
        if (!wasOver && state.isGameOver) {
            val previous = best
            best = scores.submit(Game.TINY_TOWERS.name, state.wave)
            newBest = best > previous
        }
    }

    GameFrame(onExit, background = Color(0xFF1B2A12)) {
        Column(
            Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            frame
            Row(Modifier.fillMaxWidth().padding(end = 80.dp)) {
                Stat("Gold", "${state.gold}", Gold)
                Stat("Lives", "${state.lives}", Color(0xFFEF9A9A))
                Stat("Wave", "${state.wave}", Color.White)
                Stat("Best", "$best", Muted)
            }
            Text(
                state.message.ifEmpty {
                    when {
                        state.wave == 0 -> "First wave in ${ceil(state.countdown).toInt()}s. Build, then send it!"
                        state.countdown > 0f -> "Next wave in ${ceil(state.countdown).toInt()}s"
                        else -> "Tap a tower to upgrade it"
                    }
                },
                color = Color.White,
                fontSize = 13.sp,
                maxLines = 1,
                modifier = Modifier.padding(vertical = 4.dp),
            )
            Box(Modifier.fillMaxWidth().weight(1f)) {
                Board(state, measurer, frame)
                if (state.bannerTime > 0f) {
                    Column(
                        Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 24.dp)
                            .alpha(min(1f, state.bannerTime * 2f))
                            .background(Color(0xCC000000), RoundedCornerShape(14.dp))
                            .padding(horizontal = 18.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(state.banner, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                        if (state.bannerSubtitle.isNotEmpty()) {
                            Text(state.bannerSubtitle, color = Gold, fontSize = 14.sp, textAlign = TextAlign.Center)
                        }
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Box(Modifier.widthIn(max = 640.dp).fillMaxWidth().height(146.dp)) {
                val tower = state.selectedTower
                if (tower != null) TowerPanel(state, tower, frame) else BuildBar(state, frame)
            }
            Spacer(Modifier.height(6.dp))
            WaveControls(state, speed, frame) { speed = if (speed == 1) 2 else if (speed == 2) 3 else 1 }
        }

        if (state.isGameOver.also { frame }) {
            Box(
                Modifier
                    .matchParentSize()
                    .background(Color(0xAA000000))
                    .pointerInput(Unit) {
                        detectTapGestures {
                            newBest = false
                            state.reset()
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "Overrun!\nYou reached wave ${state.wave}" + (if (newBest) "\nNew best!" else "") +
                        "\n${state.totalKills} enemies popped\n\nTap to play again",
                    color = Color.White,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                )
            }
        }

        if (state.paused.also { frame }) PausedOverlay { state.paused = false }
    }
}

@Composable
private fun Board(state: TowersState, measurer: TextMeasurer, frame: Long) {
    Canvas(
        Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTapGestures { pos ->
                    val cell = min(size.width / state.columns.toFloat(), size.height / state.rows.toFloat())
                    val left = (size.width - cell * state.columns) / 2f
                    val top = (size.height - cell * state.rows) / 2f
                    state.tap((pos.x - left) / cell, (pos.y - top) / cell)
                }
            }
    ) {
        val time = frame / 1_000_000_000.0
        val cell = min(size.width / state.columns, size.height / state.rows)
        val shake = state.shake * cell * 0.09f
        val left = (size.width - cell * state.columns) / 2f + (sin(time * 61) * shake).toFloat()
        val top = (size.height - cell * state.rows) / 2f + (cos(time * 47) * shake).toFloat()
        fun at(x: Float, y: Float) = Offset(left + x * cell, top + y * cell)

        // Ground and path.
        for (r in 0 until state.rows) for (c in 0 until state.columns) {
            drawRect(if ((r + c) % 2 == 0) GrassA else GrassB, at(c.toFloat(), r.toFloat()), Size(cell + 0.5f, cell + 0.5f))
        }
        val path = Path().apply {
            state.waypoints.forEachIndexed { i, (x, y) ->
                val p = at(x, y.coerceIn(0f, state.rows.toFloat()))
                if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y)
            }
        }
        drawPath(path, PathEdge, style = Stroke(width = cell * 0.92f, cap = StrokeCap.Butt, join = StrokeJoin.Round))
        drawPath(path, PathColor, style = Stroke(width = cell * 0.78f, cap = StrokeCap.Butt, join = StrokeJoin.Round))
        // Little arrows marching along the path show the direction.
        drawPath(
            path, Color(0x22000000),
            style = Stroke(
                width = cell * 0.08f,
                pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(
                    floatArrayOf(cell * 0.18f, cell * 0.32f), -(time * cell * 0.6).toFloat() % (cell * 0.5f),
                ),
            ),
        )

        // Range of the selected tower.
        state.selectedTower?.let { t ->
            val c = at(t.cell.col + 0.5f, t.cell.row + 0.5f)
            if (t.range > 0f) {
                drawCircle(Color(0x22FFFFFF), radius = t.range * cell, center = c)
                drawCircle(Color(0x99FFFFFF), radius = t.range * cell, center = c, style = Stroke(width = cell * 0.035f))
            }
            drawRoundRect(
                Color.White, at(t.cell.col.toFloat(), t.cell.row.toFloat()), Size(cell, cell),
                CornerRadius(cell * 0.2f), style = Stroke(width = cell * 0.06f),
            )
        }

        for (t in state.towers.values) {
            drawTower(t.type, t.level, t.spec, at(t.cell.col + 0.5f, t.cell.row + 0.5f), cell, t.aim, t.flash, t.stars)
        }

        // In merge mode, the towers that can be merged in glow.
        state.mergeFrom?.let { from ->
            val source = state.towers[from] ?: return@let
            val glow = (0.5f + 0.5f * sin(time * 8).toFloat())
            for (t in state.mergeCandidates(source)) {
                drawRoundRect(
                    Gold.copy(alpha = 0.4f + 0.6f * glow), at(t.cell.col.toFloat(), t.cell.row.toFloat()), Size(cell, cell),
                    CornerRadius(cell * 0.2f), style = Stroke(width = cell * (0.05f + 0.05f * glow)),
                )
            }
        }

        for (e in state.enemies) {
            val bob = abs(sin(e.distance * 7f)) * cell * 0.04f
            drawEnemy(e, at(e.x, e.y) - Offset(0f, bob), cell)
        }

        // Beams: thicker and whiter as they heat up. An overheated beam vents steam.
        for (t in state.towers.values) {
            if (t.overheat > 0f) {
                val c = at(t.cell.col + 0.5f, t.cell.row + 0.5f)
                for (i in 0 until 3) {
                    val rise = ((time * 1.5 + i / 3.0) % 1.0).toFloat()
                    drawCircle(
                        Color.White.copy(alpha = 0.5f * (1f - rise)), radius = cell * (0.08f + 0.12f * rise),
                        center = c + Offset(cell * 0.12f * (i - 1), -cell * 0.6f * rise),
                    )
                }
            }
            if (t.beamTargets.isEmpty()) continue
            val from = at(t.cell.col + 0.5f, t.cell.row + 0.5f)
            val hot = t.heat
            val core = lerp(Color(0xFFFF7043), Color.White, hot)
            for (e in t.beamTargets) {
                val to = at(e.x, e.y)
                val flicker = 1f + 0.15f * sin(time * 40 + e.distance).toFloat()
                drawLine(Color(0xFFFF3D00).copy(alpha = 0.35f + 0.3f * hot), from, to, strokeWidth = cell * (0.08f + 0.14f * hot) * flicker, cap = StrokeCap.Round)
                drawLine(core, from, to, strokeWidth = cell * (0.03f + 0.05f * hot), cap = StrokeCap.Round)
                drawCircle(core.copy(alpha = 0.8f), radius = cell * (0.06f + 0.1f * hot) * flicker, center = to)
            }
        }

        for (s in state.shots) {
            if (s.target == null) {
                // Cannon shell arcing through the air, with its shadow on the ground.
                val ground = at(s.x, s.y)
                val lift = sin(s.progress.coerceIn(0f, 1f) * PI.toFloat()) * cell * 0.55f
                drawCircle(Color(0x44000000), radius = cell * 0.08f, center = ground)
                drawCircle(Color(0xFF212121), radius = cell * 0.11f, center = ground - Offset(0f, lift))
            } else {
                val p = at(s.x, s.y)
                drawCircle(Color(0xFFFFF59D), radius = cell * 0.07f, center = p)
            }
        }

        for (c in state.coins) {
            val remaining = TowersState.COIN_LIFE - c.age
            if (remaining < 2f && (time * 8).toInt() % 2 == 0) continue
            val pop = min(1f, c.age * 5f)
            val center = at(c.x, c.y) - Offset(0f, (sin(time * 4 + c.x) * cell * 0.05f).toFloat())
            drawCircle(Color(0x55FFF176), radius = cell * 0.3f * pop, center = center)
            drawCircle(Color(0xFFFFC107), radius = cell * 0.2f * pop, center = center)
            drawCircle(Color(0xFFFF8F00), radius = cell * 0.2f * pop, center = center, style = Stroke(width = cell * 0.04f))
            drawCircle(Color(0xFFFFF59D), radius = cell * 0.07f * pop, center = center - Offset(cell * 0.05f, cell * 0.05f))
        }

        for (f in state.effects) drawEffect(f, cell, measurer, ::at)

        // Red edge flash when enemies get through.
        if (state.shake > 0f) {
            drawRect(
                Color(0xFFFF1744).copy(alpha = (state.shake * 0.5f).coerceIn(0f, 0.5f)),
                at(0f, 0f), Size(cell * state.columns, cell * state.rows), style = Stroke(width = cell * 0.25f),
            )
        }
    }
}

private fun DrawScope.drawEffect(f: TowersState.Fx, cell: Float, measurer: TextMeasurer, at: (Float, Float) -> Offset) {
    val t = f.t
    val fade = 1f - t
    when (f.type) {
        TowersState.FxType.BLAST -> {
            val color = if (f.tint == TowersState.TINT_GOLD) Color(0xFFFF6D00) else Color(0xFFFFAB40)
            val r = f.radius * cell * (0.4f + 0.6f * t)
            drawCircle(color.copy(alpha = 0.55f * fade), radius = r, center = at(f.x, f.y))
            drawCircle(Color(0xFFFFF3E0).copy(alpha = fade), radius = r * 0.5f * fade, center = at(f.x, f.y))
            drawCircle(color.copy(alpha = fade), radius = r, center = at(f.x, f.y), style = Stroke(width = cell * 0.06f))
        }
        TowersState.FxType.PULSE -> {
            val color = tintColor(f.tint)
            val r = f.radius * cell * (0.2f + 0.8f * t)
            drawCircle(color.copy(alpha = 0.25f * fade), radius = r, center = at(f.x, f.y))
            drawCircle(color.copy(alpha = 0.9f * fade), radius = r, center = at(f.x, f.y), style = Stroke(width = cell * 0.06f))
        }
        TowersState.FxType.BOLT -> {
            val color = if (f.tint == TowersState.TINT_GOLD) Color(0xFFFFAB00) else Color(0xFFFFFF8D)
            val path = Path()
            f.points.forEachIndexed { i, (x, y) ->
                val p = at(x, y)
                if (i == 0) {
                    path.moveTo(p.x, p.y)
                } else {
                    // Jagged midpoints so it looks like lightning.
                    val (px, py) = f.points[i - 1]
                    for (k in 1..3) {
                        val q = k / 4f
                        val jitter = sin((f.age * 90f) + i * 7f + k * 3f) * cell * 0.15f
                        val m = at(px + (x - px) * q, py + (y - py) * q)
                        path.lineTo(m.x + jitter, m.y - jitter)
                    }
                    path.lineTo(p.x, p.y)
                }
            }
            val w = if (f.tint == TowersState.TINT_GOLD) 0.16f else 0.1f
            drawPath(path, color.copy(alpha = 0.5f * fade), style = Stroke(width = cell * w * 2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawPath(path, Color.White.copy(alpha = fade), style = Stroke(width = cell * w * 0.6f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        TowersState.FxType.TRACER -> {
            drawLine(Color(0xFFFFFDE7).copy(alpha = fade), at(f.x, f.y), at(f.x2, f.y2), strokeWidth = cell * 0.06f * fade + 1f)
        }
        TowersState.FxType.POP -> {
            val color = EnemyKind.entries[f.tint].color()
            for (i in 0 until 7) {
                val a = i * (2 * PI / 7).toFloat() + f.x
                val d = (f.radius + 0.5f * t) * cell
                drawCircle(
                    color.copy(alpha = fade), radius = cell * 0.07f * fade + 1f,
                    center = at(f.x, f.y) + Offset(cos(a) * d, sin(a) * d),
                )
            }
            drawCircle(Color.White.copy(alpha = 0.6f * fade), radius = f.radius * cell * (1f + t), center = at(f.x, f.y), style = Stroke(width = cell * 0.04f))
        }
        TowersState.FxType.TEXT, TowersState.FxType.LEAK -> {
            val leak = f.type == TowersState.FxType.LEAK
            val text = if (leak) "${f.text} ♥" else f.text
            val color = if (leak) Color(0xFFFF5252) else tintColor(f.tint)
            val px = cell * (if (leak) 0.42f else 0.3f)
            val layout = measurer.measure(
                text,
                TextStyle(color = color.copy(alpha = fade), fontSize = (px / density / fontScale).sp, fontWeight = FontWeight.Black),
            )
            val p = at(f.x, f.y - t * 0.6f)
            drawText(layout, topLeft = p - Offset(layout.size.width / 2f, layout.size.height / 2f))
        }
    }
}

/** Draws a tower centred on [center] in a cell of size [cell]. Also used for build-bar icons. */
private fun DrawScope.drawTower(
    type: TowerType, level: Int, spec: Int, center: Offset, cellSize: Float, aim: Float, flash: Float, stars: Int = 0,
) {
    // Merged towers grow a little and get a coloured halo.
    val cell = cellSize * (1f + 0.04f * stars)
    if (stars > 0) {
        drawCircle(StarHalo[min(stars, StarHalo.size) - 1].copy(alpha = 0.45f), radius = cellSize * 0.5f, center = center)
    }
    val base = cell * 0.84f
    drawRoundRect(Color(0x55000000), center - Offset(base / 2f, base / 2f) + Offset(cell * 0.03f, cell * 0.05f), Size(base, base), CornerRadius(cell * 0.18f))
    drawRoundRect(Color(0xFF8D8A80), center - Offset(base / 2f, base / 2f), Size(base, base), CornerRadius(cell * 0.18f))
    drawRoundRect(Color(0xFF6D6A63), center - Offset(base / 2f, base / 2f), Size(base, base), CornerRadius(cell * 0.18f), style = Stroke(width = cell * 0.05f))
    if (spec > 0) drawCircle(Gold, radius = cell * 0.36f, center = center, style = Stroke(width = cell * 0.05f))
    val color = type.color()
    val dir = Offset(cos(aim), sin(aim))
    fun barrel(angle: Float, length: Float, width: Float, c: Color) {
        val d = Offset(cos(angle), sin(angle))
        drawLine(c, center, center + d * (cell * length), strokeWidth = cell * width, cap = StrokeCap.Round)
    }
    when (type) {
        TowerType.DART -> {
            val dark = Color(0xFF2E7D32)
            when (spec) {
                1 -> listOf(-0.4f, 0f, 0.4f).forEach { barrel(aim + it, 0.36f, 0.08f, dark) }
                2 -> barrel(aim, 0.5f, 0.07f, Color(0xFF1B5E20))
                else -> barrel(aim, 0.36f, 0.11f, dark)
            }
            drawCircle(color, radius = cell * 0.22f, center = center)
            drawCircle(Color.White.copy(alpha = 0.35f), radius = cell * 0.08f, center = center - Offset(cell * 0.06f, cell * 0.06f))
        }
        TowerType.CANNON -> {
            val recoil = flash * 0.6f
            barrel(aim, 0.4f - recoil, if (spec == 2) 0.24f else 0.18f, Color(0xFF263238))
            drawCircle(color, radius = cell * (if (spec == 2) 0.27f else 0.24f), center = center - dir * (cell * recoil * 0.3f))
            drawCircle(Color(0xFF90A4AE), radius = cell * 0.07f, center = center - Offset(cell * 0.06f, cell * 0.06f))
            if (flash > 0f) drawCircle(Color(0xFFFFE082).copy(alpha = flash * 5f), radius = cell * 0.14f, center = center + dir * (cell * 0.45f))
        }
        TowerType.FROST -> {
            val glow = if (flash > 0f) 1f else 0.7f
            drawCircle(color.copy(alpha = glow), radius = cell * 0.26f, center = center)
            for (i in 0 until 6) {
                val a = i * (PI / 3).toFloat() + (if (spec == 1) 0.5f else 0f)
                val d = Offset(cos(a), sin(a))
                drawLine(Color.White, center, center + d * (cell * 0.3f), strokeWidth = cell * 0.05f, cap = StrokeCap.Round)
            }
            drawCircle(if (spec == 2) Color(0xFFE1F5FE) else Color(0xFF0288D1), radius = cell * 0.08f, center = center)
        }
        TowerType.ZAP -> {
            drawCircle(color, radius = cell * 0.27f, center = center)
            drawCircle(Color(0xFFFFEE58), radius = cell * 0.27f, center = center, style = Stroke(width = cell * 0.05f))
            val bolt = Path().apply {
                moveTo(center.x + cell * 0.04f, center.y - cell * 0.18f)
                lineTo(center.x - cell * 0.07f, center.y + cell * 0.02f)
                lineTo(center.x + cell * 0.04f, center.y + cell * 0.01f)
                lineTo(center.x - cell * 0.04f, center.y + cell * 0.19f)
            }
            drawPath(bolt, if (flash > 0f) Color.White else Color(0xFFFFEE58), style = Stroke(width = cell * 0.06f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        TowerType.MINT -> {
            val pulse = 1f + flash * 0.6f
            drawCircle(Color(0xFFFF8F00), radius = cell * 0.26f * pulse, center = center + Offset(0f, cell * 0.04f))
            drawCircle(color, radius = cell * 0.25f * pulse, center = center)
            drawCircle(Color(0xFFFFE082), radius = cell * 0.16f * pulse, center = center, style = Stroke(width = cell * 0.04f))
            drawRect(Color(0xFFFF8F00), center - Offset(cell * 0.03f, cell * 0.1f), Size(cell * 0.06f, cell * 0.2f))
        }
        TowerType.BEAM -> {
            barrel(aim, 0.34f, 0.12f, Color(0xFF004D40))
            drawCircle(color, radius = cell * 0.25f, center = center)
            drawCircle(Color(0xFF004D40), radius = cell * 0.25f, center = center, style = Stroke(width = cell * 0.04f))
            val lens = if (spec == 2) Color(0xFFE1BEE7) else Color(0xFFFF7043)
            drawCircle(lens, radius = cell * 0.12f, center = center + dir * (cell * 0.05f))
            drawCircle(Color.White.copy(alpha = 0.7f), radius = cell * 0.045f, center = center + dir * (cell * 0.05f) - Offset(cell * 0.04f, cell * 0.04f))
        }
    }
    if (stars > 0) {
        // Gold stars along the top for merged towers.
        for (i in 0 until stars) {
            drawStar(center + Offset((i - (stars - 1) / 2f) * cellSize * 0.17f, -cellSize * 0.36f), cellSize * 0.09f)
        }
    }
    // Level pips along the bottom of the base.
    val pips = min(level, 3)
    for (i in 0 until pips) {
        drawCircle(
            if (spec > 0) Gold else Color.White, radius = cell * 0.045f,
            center = center + Offset((i - (pips - 1) / 2f) * cell * 0.14f, cell * 0.33f),
        )
    }
}

private val StarHalo = listOf(Color(0xFFFFD54F), Color(0xFF4FC3F7), Color(0xFFBA68C8), Color(0xFFFF5252), Color(0xFFFFFFFF))

private fun DrawScope.drawStar(center: Offset, radius: Float) {
    val path = Path()
    for (i in 0 until 10) {
        val r = if (i % 2 == 0) radius else radius * 0.45f
        val a = -PI.toFloat() / 2f + i * PI.toFloat() / 5f
        val p = center + Offset(cos(a) * r, sin(a) * r)
        if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
    }
    path.close()
    drawPath(path, Gold)
    drawPath(path, Color(0xFF8D6E00), style = Stroke(width = radius * 0.2f))
}

private fun DrawScope.drawEnemy(e: TowersState.Enemy, center: Offset, cell: Float) {
    val kind = e.kind
    val r = cell * kind.size
    val color = kind.color()
    val dir = Offset(e.dirX, e.dirY)
    val side = Offset(-e.dirY, e.dirX)
    drawCircle(Color(0x44000000), radius = r, center = center + Offset(cell * 0.03f, cell * 0.06f))
    when (kind) {
        EnemyKind.TANK -> {
            drawRoundRect(color, center - Offset(r, r), Size(r * 2, r * 2), CornerRadius(r * 0.35f))
            drawRoundRect(Color(0xFF37474F), center - Offset(r, r), Size(r * 2, r * 2), CornerRadius(r * 0.35f), style = Stroke(width = r * 0.22f))
            drawLine(Color(0xFF37474F), center - side * (r * 0.6f), center + side * (r * 0.6f), strokeWidth = r * 0.15f)
        }
        EnemyKind.BOSS -> {
            val crown = Path().apply {
                val top = center - Offset(0f, r * 0.75f)
                moveTo(top.x - r * 0.7f, top.y)
                lineTo(top.x - r * 0.55f, top.y - r * 0.55f)
                lineTo(top.x - r * 0.2f, top.y - r * 0.15f)
                lineTo(top.x, top.y - r * 0.65f)
                lineTo(top.x + r * 0.2f, top.y - r * 0.15f)
                lineTo(top.x + r * 0.55f, top.y - r * 0.55f)
                lineTo(top.x + r * 0.7f, top.y)
                close()
            }
            drawCircle(color, radius = r, center = center)
            drawCircle(Color(0xFF4A0029), radius = r, center = center, style = Stroke(width = r * 0.15f))
            drawPath(crown, Gold)
        }
        EnemyKind.RUNNER -> {
            drawLine(color.copy(alpha = 0.35f), center - dir * (r * 1.1f), center - dir * (r * 2.2f), strokeWidth = r * 0.9f, cap = StrokeCap.Round)
            drawCircle(color, radius = r, center = center)
        }
        else -> drawCircle(color, radius = r, center = center)
    }
    when (kind) {
        EnemyKind.HEALER -> {
            drawRect(Color(0xFF2E7D32), center - Offset(r * 0.15f, r * 0.55f), Size(r * 0.3f, r * 1.1f))
            drawRect(Color(0xFF2E7D32), center - Offset(r * 0.55f, r * 0.15f), Size(r * 1.1f, r * 0.3f))
        }
        EnemyKind.SPLITTER -> {
            drawLine(Color(0xFF4A148C), center - dir * r, center + dir * r, strokeWidth = r * 0.14f)
        }
        else -> Unit
    }
    if (kind != EnemyKind.SWARM && kind != EnemyKind.HEALER) {
        // Eyes looking where it's going.
        for (s in listOf(-1f, 1f)) {
            val eye = center + dir * (r * 0.35f) + side * (r * 0.35f * s)
            drawCircle(Color.White, radius = r * 0.26f, center = eye)
            drawCircle(Color.Black, radius = r * 0.12f, center = eye + dir * (r * 0.1f))
        }
    }
    if (e.freezeTime > 0f) {
        drawCircle(Color(0xAAB3E5FC), radius = r * 1.1f, center = center)
    } else if (e.slowTime > 0f) {
        drawCircle(Color(0xFF81D4FA), radius = r * 1.1f, center = center, style = Stroke(width = cell * 0.04f))
    }
    if (e.brittleTime > 0f) drawCircle(Color.White, radius = r * 1.25f, center = center, style = Stroke(width = cell * 0.02f))
    if (e.hitFlash > 0f) drawCircle(Color.White.copy(alpha = 0.6f), radius = r, center = center)
    if (e.hp < e.maxHp) {
        val barW = r * 2f
        val barTop = center + Offset(-r, -r - cell * 0.13f)
        drawRect(Color(0xAA000000), barTop, Size(barW, cell * 0.07f))
        drawRect(Color(0xFF76FF03), barTop, Size(barW * (e.hp / e.maxHp).coerceIn(0f, 1f), cell * 0.07f))
    }
}

@Composable
/**
 * The panels take [frame] so they recompose every frame: the game state isn't observable,
 * and without a changing parameter Compose skips them and they show stale gold and levels.
 */
private fun BuildBar(state: TowersState, frame: Long) {
    frame
    Column(
        Modifier
            .fillMaxSize()
            .background(PanelBg, RoundedCornerShape(14.dp))
            .padding(8.dp),
    ) {
        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TowerType.shop.forEach { type ->
                val chosen = state.buildType == type
                val affordable = state.gold >= type.cost
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(if (chosen) Color(0xFF557A3A) else ButtonBg, RoundedCornerShape(10.dp))
                        .border(2.dp, if (chosen) Color.White else Color.Transparent, RoundedCornerShape(10.dp))
                        .clickable { state.chooseBuild(type) }
                        .alpha(if (affordable) 1f else 0.45f)
                        .padding(4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Canvas(Modifier.size(40.dp)) {
                        drawTower(type, 1, 0, center, size.minDimension, -PI.toFloat() / 2f, 0f)
                    }
                    Text(type.title, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    Text("${type.cost}", color = Gold, fontSize = 12.sp)
                }
            }
        }
        Text(
            state.buildType?.let { "${it.title}: ${it.blurb}" } ?: "Tap a tower card, then tap grass to build",
            color = Muted, fontSize = 12.sp, maxLines = 2,
            modifier = Modifier.padding(top = 6.dp, start = 2.dp),
        )
    }
}

@Composable
private fun TowerPanel(state: TowersState, tower: TowersState.Tower, frame: Long) {
    frame
    val cell = tower.cell
    Column(
        Modifier
            .fillMaxSize()
            .background(PanelBg, RoundedCornerShape(14.dp))
            .padding(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Canvas(Modifier.size(36.dp)) {
                drawTower(tower.type, tower.level, tower.spec, center, size.minDimension * 0.9f, tower.aim, 0f, tower.stars)
            }
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "${tower.name}  ·  " + (if (tower.spec > 0) "Max" else "Level ${tower.level}"),
                    color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                )
                Text(
                    if (tower.type == TowerType.MINT) "Coins worth ${tower.coinValue}" else "Pops: ${tower.kills}",
                    color = Muted, fontSize = 12.sp,
                )
            }
            Text(
                "✕", color = Color.White, fontSize = 20.sp,
                modifier = Modifier.clickable { state.clearSelection() }.padding(horizontal = 10.dp, vertical = 2.dp),
            )
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            val up = state.upgradeCost(tower)
            val specCost = state.specCost(tower)
            when {
                up != null -> PanelButton("Upgrade to ${tower.level + 1}", "$up gold", state.gold >= up) { state.upgrade(cell) }
                specCost != null -> {
                    PanelButton(tower.type.specA, tower.type.specABlurb + "\n$specCost gold", state.gold >= specCost, weight = 1.4f) { state.specialize(cell, 1) }
                    PanelButton(tower.type.specB, tower.type.specBBlurb + "\n$specCost gold", state.gold >= specCost, weight = 1.4f) { state.specialize(cell, 2) }
                }
                state.mergeFrom == cell -> PanelButton("Cancel merge", "Tap a glowing tower", true, weight = 1.4f) { state.clearSelection() }
                tower.canMerge -> {
                    val cost = state.mergeCost(tower)
                    val ready = state.mergeCandidates(tower).size
                    PanelButton(
                        "Merge → " + "★".repeat(tower.stars + 1),
                        "$cost gold\n" + if (ready > 0) "$ready to merge with" else "Needs another",
                        ready > 0 && state.gold >= cost, weight = 1.4f,
                    ) { state.startMerge(cell) }
                }
                else -> PanelButton("Max stars", "", false) {}
            }
            if (tower.usesTargeting) {
                PanelButton("Target", tower.targeting.label, true, weight = 0.8f) { state.cycleTargeting(cell) }
            }
            PanelButton("Sell", "+${state.sellValue(tower)}", true, weight = 0.7f, color = Color(0xFF5D2E2E)) { state.sell(cell) }
        }
    }
}

@Composable
private fun RowScope.PanelButton(
    title: String,
    detail: String,
    enabled: Boolean,
    weight: Float = 1f,
    color: Color = ButtonBg,
    onClick: () -> Unit,
) {
    Column(
        Modifier
            .weight(weight)
            .fillMaxHeight()
            .background(color, RoundedCornerShape(10.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .alpha(if (enabled) 1f else 0.5f)
            .padding(horizontal = 6.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 1)
        if (detail.isNotEmpty()) {
            Text(detail, color = Gold, fontSize = 11.sp, textAlign = TextAlign.Center, lineHeight = 13.sp, maxLines = 3)
        }
    }
}

@Composable
private fun WaveControls(state: TowersState, speed: Int, frame: Long, onSpeed: () -> Unit) {
    frame
    val preview = remember(state.wave) { state.nextWavePreview() }
    Row(
        Modifier.widthIn(max = 640.dp).fillMaxWidth().height(52.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val canSend = state.canSendWave
        Column(
            Modifier
                .weight(1f)
                .fillMaxHeight()
                .background(if (canSend) Color(0xFFEF6C00) else ButtonBg, RoundedCornerShape(10.dp))
                .clickable(enabled = canSend) { state.sendWave() }
                .padding(horizontal = 8.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            if (canSend) {
                val bonus = state.earlyBonus()
                Text("Send wave ${state.wave + 1}" + (if (bonus > 0) "  +$bonus" else ""), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            } else {
                Text("Wave ${state.wave} incoming…", color = Muted, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Next: ", color = Color.White, fontSize = 11.sp)
                preview.forEach { (kind, count) ->
                    Canvas(Modifier.size(14.dp)) {
                        drawCircle(kind.color(), radius = size.minDimension * 0.4f)
                        if (kind == EnemyKind.TANK || kind == EnemyKind.BOSS) {
                            drawCircle(Gold, radius = size.minDimension * 0.4f, style = Stroke(width = size.minDimension * 0.12f))
                        }
                    }
                    Text("$count ", color = Color.White, fontSize = 11.sp)
                }
            }
        }
        Box(
            Modifier
                .width(64.dp)
                .fillMaxHeight()
                .background(if (speed > 1) Color(0xFF1565C0) else ButtonBg, RoundedCornerShape(10.dp))
                .clickable(onClick = onSpeed),
            contentAlignment = Alignment.Center,
        ) {
            Text("${speed}×", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun Stat(label: String, value: String, color: Color) {
    Column(Modifier.padding(end = 18.dp)) {
        Text(label, color = Muted, fontSize = 12.sp)
        Text(value, color = color, fontSize = 20.sp, fontWeight = FontWeight.Bold)
    }
}
