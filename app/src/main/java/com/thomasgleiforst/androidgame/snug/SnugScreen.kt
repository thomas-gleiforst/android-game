package com.thomasgleiforst.androidgame.snug

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.thomasgleiforst.androidgame.Game
import com.thomasgleiforst.androidgame.common.BotScores
import com.thomasgleiforst.androidgame.common.GameFrame
import com.thomasgleiforst.androidgame.common.rememberGameLoop
import com.thomasgleiforst.androidgame.common.rememberHighScores
import com.thomasgleiforst.androidgame.snug.SnugState.Companion.SIZE
import com.thomasgleiforst.androidgame.snug.SnugState.Companion.TRAY
import kotlin.math.min
import kotlin.math.roundToInt

private val Palette = listOf(
    Color(0xFF4FC3F7), Color(0xFFFFB74D), Color(0xFF81C784), Color(0xFFE57373),
    Color(0xFFBA68C8), Color(0xFFFFF176), Color(0xFF4DB6AC),
)
internal val SnugBackground = Color(0xFF101418)
private val Well = Color(0xFF161C22)
private val Hollow = Color(0xFF1F272E)
private val Muted = Color(0xFFB0BEC5)
private val Gold = Color(0xFFFFD54F)
internal val GemColor = Color(0xFFE1F5FE)

/** How long a cleared line takes to vanish, and its points to float away, in seconds. */
private const val CLEAR_TIME = 0.4f
private const val POINTS_TIME = 1.1f
/** Taps can't start a new game until the last board has been on show this long. */
private const val OVER_TIME = 0.8f

/** Where the board and tray sit on a canvas: tray below the board, or beside it on a wide screen. */
internal class SnugLayout(size: Size) {
    private val wide = size.width > size.height * 1.1f
    val cell = if (wide) min(size.height / SIZE, size.width * 0.62f / SIZE) else min(size.width / SIZE, size.height * 0.74f / SIZE)
    private val boardSide = cell * SIZE
    private val slotSide = if (wide) min(size.height / TRAY, size.width - boardSide) else min(size.width / TRAY, size.height - boardSide)
    /** Tray pieces are drawn small enough for a bar of five to fit its slot. */
    val trayCell = min(slotSide * 0.9f / 5f, cell * 0.7f)
    val board: Offset
    val slots: List<Rect>

    init {
        if (wide) {
            val gap = min(size.width - boardSide - slotSide, slotSide * 0.4f).coerceAtLeast(0f)
            val left = (size.width - boardSide - gap - slotSide) / 2f
            board = Offset(left, (size.height - boardSide) / 2f)
            slots = List(TRAY) { Rect(Offset(left + boardSide + gap, size.height * it / TRAY), Size(slotSide, size.height / TRAY)) }
        } else {
            val gap = min(size.height - boardSide - slotSide, slotSide * 0.2f).coerceAtLeast(0f)
            val top = (size.height - boardSide - gap - slotSide) / 2f
            val slotWidth = min(size.width / TRAY, slotSide * 1.3f)
            board = Offset((size.width - boardSide) / 2f, top)
            slots = List(TRAY) {
                Rect(Offset(size.width / 2f + (it - TRAY / 2f) * slotWidth, top + boardSide + gap), Size(slotWidth, slotSide))
            }
        }
    }

    fun at(col: Float, row: Float) = board + Offset(col * cell, row * cell)
    fun at(col: Int, row: Int) = at(col.toFloat(), row.toFloat())

    /** The top left of [piece] centred in its tray slot. */
    fun inSlot(slot: Int, piece: SnugState.Piece) =
        slots[slot].center - Offset(piece.width * trayCell / 2f, piece.height * trayCell / 2f)

    /**
     * The top left of [piece] while [finger] holds it: centred over the finger and [lift] above
     * it, so it stays in view. The lift shrinks towards the bottom of the canvas ([height]), or
     * the bottom row would be out of reach when the board goes all the way down.
     */
    fun held(piece: SnugState.Piece, finger: Offset, lift: Float, height: Float): Offset {
        val gap = min(lift, (height - finger.y).coerceAtLeast(0f))
        return Offset(finger.x - piece.width * cell / 2f, finger.y - gap - piece.height * cell)
    }

    /** The free spot nearest to a piece held at [topLeft], if it's within about a cell. */
    fun target(state: SnugState, piece: SnugState.Piece, topLeft: Offset): SnugState.Cell? {
        val x = (topLeft.x - board.x) / cell
        val y = (topLeft.y - board.y) / cell
        var best: SnugState.Cell? = null
        var nearest = 0.85f
        for (row in y.roundToInt() - 1..y.roundToInt() + 1) for (col in x.roundToInt() - 1..x.roundToInt() + 1) {
            val distance = Offset(col - x, row - y).getDistance()
            if (distance < nearest && state.canPlace(piece, col, row)) {
                nearest = distance
                best = SnugState.Cell(col, row)
            }
        }
        return best
    }
}

private class Held(val slot: Int, val finger: Offset)

@Composable
fun SnugScreen(state: SnugState, onExit: () -> Unit) {
    val key = Game.SNUG.name
    val scores = rememberHighScores()
    var best by remember { mutableIntStateOf(scores.best(key)) }
    var newBest by remember { mutableStateOf(false) }
    var held by remember { mutableStateOf<Held?>(null) }
    // Seconds since the last clear, the last refused turn, and the end of the game.
    val clock = remember { floatArrayOf(99f, 99f, 0f) }
    var refusal by remember { mutableStateOf("") }
    val frame by rememberGameLoop { dt ->
        clock[0] += dt
        clock[1] += dt
        clock[2] = if (state.isGameOver) clock[2] + dt else 0f
    }
    val measurer = rememberTextMeasurer()

    fun fresh() {
        state.reset()
        newBest = false
        held = null
        clock[0] = 99f
        clock[1] = 99f
    }

    fun place(slot: Int, cell: SnugState.Cell) {
        if (!state.place(slot, cell.col, cell.row)) return
        if (state.lastClear != null) clock[0] = 0f
        clock[1] = 99f
        if (state.isGameOver) {
            val previous = best
            best = scores.submit(key, state.score)
            newBest = best > previous
        }
    }

    fun turn(slot: Int) {
        val piece = state.tray[slot] ?: return
        if (state.turn(slot) || state.isGameOver) { clock[1] = 99f; return }
        refusal = when {
            !piece.canTurn -> "This piece looks the same turned"
            state.spins == 0 -> "No spins left. Clear a gem to earn one"
            else -> "Your spins are on other pieces. Tap those to turn them back"
        }
        clock[1] = 0f
    }

    // Restarting mid-run still counts the score so far.
    val restart = {
        if (!state.isGameOver) best = scores.submit(key, state.score)
        fresh()
    }

    GameFrame(onExit, background = SnugBackground, game = state, onRestart = restart) {
        Column(
            Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            frame
            Row(Modifier.fillMaxWidth().padding(end = 80.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("${state.score}", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                    Text("Best $best  ·  ${BotScores.bar(key, state.score)}", color = Muted, fontSize = 13.sp)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Canvas(Modifier.size(width = 66.dp, height = 24.dp)) {
                        frame
                        for (i in 0 until SnugState.MAX_SPINS) {
                            val center = Offset(size.width * (i + 0.5f) / SnugState.MAX_SPINS, size.height / 2f)
                            // Spins set aside for a turned piece are shown faded.
                            drawGem(center, size.height * 0.42f, when {
                                i < state.freeSpins -> 1f
                                i < state.spins -> 0.45f
                                else -> 0f
                            })
                        }
                    }
                    Text("Spins", color = Muted, fontSize = 13.sp)
                }
            }
            // Fixed height, so changing messages never resizes the board below.
            Box(Modifier.fillMaxWidth().height(36.dp), contentAlignment = Alignment.Center) {
                val refused = clock[1] < 2.5f
                Text(
                    when {
                        refused -> refusal
                        state.combo > 0 -> "Next clear ×${state.nextMultiplier}  ·  " +
                            if (state.comboLeft == 1) "last piece to keep it going!" else "clear within ${state.comboLeft} pieces"
                        !state.hasProgress -> "Drag a piece onto the board. Tap one to turn it"
                        else -> ""
                    },
                    color = if (refused) Color(0xFFFFAB91) else if (state.combo > 0) Gold else Color(0xFF90A4AE),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                )
            }
            Canvas(
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .pointerInput(state) {
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            val layout = SnugLayout(Size(size.width.toFloat(), size.height.toFloat()))
                            val slot = layout.slots.indexOfFirst { it.contains(down.position) }
                            if (state.isGameOver || slot < 0 || state.tray[slot] == null) return@awaitEachGesture
                            down.consume()
                            try {
                                while (true) {
                                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                                    if (held == null && (change.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                                        held = Held(slot, change.position)
                                    }
                                    if (held != null) held = Held(slot, change.position)
                                    change.consume()
                                    if (change.pressed) continue
                                    val piece = state.tray[slot] ?: break
                                    if (held == null) turn(slot) else {
                                        val topLeft = layout.held(piece, change.position, LIFT.toPx(), size.height.toFloat())
                                        layout.target(state, piece, topLeft)?.let { place(slot, it) }
                                    }
                                    break
                                }
                            } finally {
                                held = null
                            }
                        }
                    }
            ) {
                frame
                val layout = SnugLayout(size)
                val cell = layout.cell
                drawSnugWell(layout.board, cell)
                for (row in 0 until SIZE) for (col in 0 until SIZE) {
                    val color = state[col, row]
                    if (color != 0) drawSnugBlock(color, layout.at(col, row), cell, gem = state.hasGem(col, row))
                }

                val clear = state.lastClear
                if (clear != null && clock[0] < CLEAR_TIME) {
                    val k = clock[0] / CLEAR_TIME
                    for ((c, color) in clear.cells) drawSnugVanishing(color, layout.at(c.col, c.row), cell, k)
                }

                val holding = held
                state.tray.forEachIndexed { i, piece ->
                    if (piece == null || i == holding?.slot) return@forEachIndexed
                    val usable = state.isGameOver || state.canPlaceAnywhere(i)
                    drawSnugPiece(piece, layout.inSlot(i, piece), layout.trayCell, alpha = if (usable) 1f else 0.3f)
                    // A turned piece carries its price: one spin.
                    if (piece.turned) {
                        val slot = layout.slots[i]
                        val r = layout.trayCell * 0.4f
                        drawGem(Offset(slot.right - r * 1.6f, slot.top + r * 1.6f), r, 1f)
                    }
                }

                val piece = holding?.let { state.tray[it.slot] }
                if (holding != null && piece != null) {
                    val topLeft = layout.held(piece, holding.finger, LIFT.toPx(), size.height)
                    layout.target(state, piece, topLeft)?.let { spot ->
                        for (c in state.wouldClear(piece, spot.col, spot.row)) drawSnugGlow(layout.at(c.col, c.row), cell)
                        for (c in piece.cells) drawSnugGhost(piece.color, layout.at(spot.col + c.col, spot.row + c.row), cell)
                    }
                    drawSnugPiece(piece, topLeft, cell, alpha = 0.92f)
                }

                if (clear != null && clock[0] < POINTS_TIME) {
                    val k = clock[0] / POINTS_TIME
                    val alpha = ((1f - k) * 2.5f).coerceAtMost(1f)
                    val lines = buildList {
                        add("+${clear.points}")
                        if (clear.combo > 1) add("Combo ×${clear.combo.coerceAtMost(SnugState.MAX_MULTIPLIER)}")
                        if (clear.emptied) add("Clean board!")
                        if (clear.spinsEarned > 0) add(if (clear.spinsEarned == 1) "+1 spin" else "+${clear.spinsEarned} spins")
                    }
                    var y = layout.board.y + clear.cells.keys.map { it.row + 0.5f }.average().toFloat() * cell - cell * (0.5f + k) - (lines.size - 1) * cell * 0.4f
                    y = y.coerceIn(layout.board.y, layout.board.y + cell * (SIZE - lines.size))
                    val x = layout.board.x + clear.cells.keys.map { it.col + 0.5f }.average().toFloat() * cell
                    lines.forEachIndexed { i, text ->
                        val sizePx = cell * if (i == 0) 0.8f else 0.55f
                        fun measure(color: Color) = measurer.measure(
                            text,
                            TextStyle(color = color.copy(alpha = alpha), fontSize = (sizePx / density / fontScale).sp, fontWeight = FontWeight.Bold),
                        )
                        val layoutText = measure(if (i == 0) Color.White else Gold)
                        val left = (x - layoutText.size.width / 2f)
                            .coerceIn(layout.board.x, (layout.board.x + cell * SIZE - layoutText.size.width).coerceAtLeast(layout.board.x))
                        // A dark copy underneath keeps it readable over any colour.
                        drawText(measure(Color.Black), topLeft = Offset(left + cell * 0.05f, y + cell * 0.05f))
                        drawText(layoutText, topLeft = Offset(left, y))
                        y += layoutText.size.height
                    }
                }
            }
        }

        if (state.isGameOver.also { frame }) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color(0xB3101418))
                    .pointerInput(state) { detectTapGestures { if (clock[2] > OVER_TIME) fresh() } },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "No room left!\n${state.score} points" + (if (newBest) "  New best!" else "") +
                        BotScores.verdictLine(key, state.score) + "\nTap to play again",
                    color = Color.White,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(24.dp),
                )
            }
        }
    }
}

/** How far a dragged piece floats above the finger. */
private val LIFT = 44.dp

/** The empty board. */
internal fun DrawScope.drawSnugWell(topLeft: Offset, cell: Float) {
    val pad = cell * 0.1f
    drawRoundRect(Well, topLeft - Offset(pad, pad), Size(cell * SIZE + 2 * pad, cell * SIZE + 2 * pad), CornerRadius(cell * 0.25f))
    for (row in 0 until SIZE) for (col in 0 until SIZE) {
        val inset = cell * 0.05f
        drawRoundRect(
            Hollow, topLeft + Offset(col * cell + inset, row * cell + inset),
            Size(cell - 2 * inset, cell - 2 * inset), CornerRadius(cell * 0.16f),
        )
    }
}

/** A block with a lighter raised face, and a gem on it if it carries one. */
internal fun DrawScope.drawSnugBlock(color: Int, topLeft: Offset, cell: Float, alpha: Float = 1f, gem: Boolean = false) {
    val base = Palette[color - 1]
    val inset = cell * 0.03f
    val face = cell * 0.17f
    drawRoundRect(base.shade(0.72f).copy(alpha = alpha), topLeft + Offset(inset, inset), Size(cell - 2 * inset, cell - 2 * inset), CornerRadius(cell * 0.2f))
    drawRoundRect(base.copy(alpha = alpha), topLeft + Offset(inset, inset), Size(cell - 2 * inset, cell - inset - face), CornerRadius(cell * 0.2f))
    drawRoundRect(
        Color.White.copy(alpha = 0.2f * alpha), topLeft + Offset(face, face * 0.8f),
        Size(cell - 2 * face, cell * 0.14f), CornerRadius(cell * 0.07f),
    )
    if (gem) drawGem(topLeft + Offset(cell / 2f, cell / 2f), cell * 0.27f, alpha)
}

private fun Color.shade(k: Float) = Color(red * k, green * k, blue * k, alpha)

internal fun DrawScope.drawSnugPiece(piece: SnugState.Piece, topLeft: Offset, cell: Float, alpha: Float = 1f) =
    piece.cells.forEachIndexed { i, c ->
        drawSnugBlock(piece.color, topLeft + Offset(c.col * cell, c.row * cell), cell, alpha, gem = i == piece.gem)
    }

/** Where a held piece will land. */
internal fun DrawScope.drawSnugGhost(color: Int, topLeft: Offset, cell: Float) {
    val inset = cell * 0.08f
    val size = Size(cell - 2 * inset, cell - 2 * inset)
    drawRoundRect(Palette[color - 1].copy(alpha = 0.35f), topLeft + Offset(inset, inset), size, CornerRadius(cell * 0.16f))
    drawRoundRect(Palette[color - 1], topLeft + Offset(inset, inset), size, CornerRadius(cell * 0.16f), style = Stroke(cell * 0.06f))
}

/** Lights up a cell that the held piece would clear. */
internal fun DrawScope.drawSnugGlow(topLeft: Offset, cell: Float) =
    drawRoundRect(Color.White.copy(alpha = 0.4f), topLeft, Size(cell, cell), CornerRadius(cell * 0.2f))

/** A cleared block [k] (0 to 1) of the way through vanishing: it flashes white and shrinks. */
internal fun DrawScope.drawSnugVanishing(color: Int, topLeft: Offset, cell: Float, k: Float) {
    val s = cell * (1f - k * k)
    val o = topLeft + Offset((cell - s) / 2f, (cell - s) / 2f)
    drawSnugBlock(color, o, s, alpha = 1f - k * 0.5f)
    drawRoundRect(Color.White.copy(alpha = 0.8f * (1f - k)), o, Size(s, s), CornerRadius(s * 0.2f))
}

/** A cut gem, [fill] 1 for solid down to 0 for just an outline. Gems and spins look the same, as one becomes the other. */
internal fun DrawScope.drawGem(center: Offset, radius: Float, fill: Float) {
    fun path(r: Float) = Path().apply {
        moveTo(center.x, center.y - r); lineTo(center.x + r, center.y); lineTo(center.x, center.y + r); lineTo(center.x - r, center.y); close()
    }
    if (fill > 0f) {
        drawPath(path(radius * 1.15f), Color(0xFF263238).copy(alpha = fill))
        drawPath(path(radius * 0.9f), GemColor.copy(alpha = fill))
        drawPath(Path().apply {
            moveTo(center.x, center.y + radius * 0.9f); lineTo(center.x + radius * 0.9f, center.y); lineTo(center.x, center.y); close()
        }, Color(0xFF80D8FF).copy(alpha = fill))
    } else {
        drawPath(path(radius * 0.9f), Color(0xFF455A64), style = Stroke(radius * 0.18f))
    }
}
