package com.thomasgleiforst.androidgame.hillrider

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.min

private val Panel = Color(0xFF1C2329)
private val Muted = Color(0xFFB0BEC5)
private val Gold = Color(0xFFFFE082)
private val Bad = Color(0xFFFF8A80)

/** A part being dragged: from the palette ([from] null) or off the grid. */
private class Drag(val part: Part, val turn: Int, val from: Placed?) {
    /** Finger position in root coordinates. */
    var at by mutableStateOf(Offset.Zero)
}

/** Where the grid sits inside its canvas. */
internal class GridGeometry(val origin: Offset, val cell: Float, val cols: Int, val rows: Int) {
    val left = origin.x
    val bottom = origin.y

    fun cellAt(p: Offset): Pair<Int, Int>? {
        val c = floor((p.x - left) / cell).toInt()
        val r = floor((bottom - p.y) / cell).toInt()
        return if (c in 0 until cols && r in 0 until rows) c to r else null
    }
}

/**
 * Build your car: drag parts from the palette onto the grid, drag them around or off the
 * grid to remove them, tap a wedge to turn it. Locked parts and a higher build limit are
 * bought with coins earned on the hills. Up to [Garage.SLOTS] cars can be kept.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GarageScreen(garage: Garage, runInProgress: Boolean, onDone: () -> Unit) {
    BackHandler(onBack = onDone)
    var design by remember { mutableStateOf(garage.design) }
    // Bumped after every purchase so everything re-reads the garage.
    var version by remember { mutableIntStateOf(0) }
    var brush by remember { mutableStateOf<Part?>(Part.BLOCK) }
    var erasing by remember { mutableStateOf(false) }
    var drag by remember { mutableStateOf<Drag?>(null) }
    /** A short note about the last part tapped, e.g. a flex joint's new setting. */
    var tip by remember { mutableStateOf<String?>(null) }
    var buying by remember { mutableStateOf<Part?>(null) }
    var pickingCar by remember { mutableStateOf(false) }
    var cloning by remember { mutableStateOf(false) }
    /** A car on another map, waiting for the player to confirm cloning it here. */
    var cloneFrom by remember { mutableStateOf<Pair<HillMap, Int>?>(null) }
    var helping by remember { mutableStateOf(false) }
    var gridRoot by remember { mutableStateOf(Offset.Zero) }
    var gridSize by remember { mutableStateOf(IntSize.Zero) }
    var overlayRoot by remember { mutableStateOf(Offset.Zero) }

    fun edit(d: Design) {
        design = d
        garage.saveDesign(d)
    }

    fun geometry() = fitGrid(gridSize, garage.columns, garage.rows)

    /** Drops [d] at its finger position: onto a grid square, or off the grid to remove it. */
    fun drop(d: Drag) {
        val g = geometry()
        val target = g.cellAt(d.at - gridRoot + Offset(0f, -g.cell * GHOST_LIFT))
        var next = design
        if (d.from != null) next = next.without(d.from.col, d.from.row)
        if (target != null) next = next.with(Placed(target.first, target.second, d.part, d.turn))
        edit(next)
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0xFF101418))
            .safeDrawingPadding()
    ) {
        version
        val loose = design.loose()
        val problems = garage.problems(design)
        val car = Blueprint(design)

        BoxWithConstraints(Modifier.fillMaxSize()) {
            val wide = maxWidth > maxHeight * 1.15f

            val header = @Composable {
                Column {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedButton(onClick = { pickingCar = true }) {
                            Text("Car ${garage.selected + 1} ▾", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.width(12.dp))
                        Text("● ${garage.coins}", color = Gold, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.weight(1f))
                        Text(
                            "Build ${design.cost}/${garage.buildLimit}",
                            color = if (design.cost > garage.buildLimit) Bad else Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(Modifier.width(12.dp))
                        Button(onClick = onDone, enabled = problems.isEmpty()) { Text(if (runInProgress) "Done" else "Drive") }
                    }
                }
            }

            val grid = @Composable { modifier: Modifier ->
                Canvas(
                    modifier
                        .onGloballyPositioned { gridRoot = it.positionInRoot(); gridSize = it.size }
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                val down = awaitFirstDown()
                                val g = geometry()
                                val start = g.cellAt(down.position)
                                val existing = start?.let { design.at(it.first, it.second) }
                                if (erasing) {
                                    start?.let { edit(design.without(it.first, it.second)) }
                                    while (true) {
                                        val e = awaitPointerEvent()
                                        val c = e.changes.first()
                                        if (!c.pressed) break
                                        g.cellAt(c.position)?.let { edit(design.without(it.first, it.second)) }
                                        c.consume()
                                    }
                                } else if (existing != null) {
                                    // Tap to turn; drag to move or remove.
                                    var moving: Drag? = null
                                    var travelled = 0f
                                    while (true) {
                                        val e = awaitPointerEvent()
                                        val c = e.changes.first()
                                        if (!c.pressed) break
                                        travelled += c.positionChange().getDistance()
                                        if (moving == null && travelled > viewConfiguration.touchSlop) {
                                            moving = Drag(existing.part, existing.turn, existing).also { drag = it }
                                        }
                                        moving?.at = gridRoot + c.position
                                        c.consume()
                                    }
                                    val m = moving
                                    if (m != null) {
                                        drop(m)
                                        drag = null
                                    } else {
                                        val b = brush
                                        if (existing.part == Part.FLEX && (b == null || b == existing.part)) {
                                            val next = existing.copy(turn = (existing.turn + 1) % Blueprint.Flex.entries.size)
                                            edit(design.with(next))
                                            tip = "Flex joint: ${Blueprint.flex(next).title}"
                                        } else edit(
                                            if (existing.part.turns && (b == null || b == existing.part)) design.turned(existing.col, existing.row)
                                            else if (b != null && b != existing.part) design.with(Placed(existing.col, existing.row, b))
                                            else design
                                        )
                                    }
                                } else if (start != null) {
                                    // Paint the selected part, square by square.
                                    val b = brush ?: return@awaitEachGesture
                                    edit(design.with(Placed(start.first, start.second, b)))
                                    while (b != Part.SEAT) {
                                        val e = awaitPointerEvent()
                                        val c = e.changes.first()
                                        if (!c.pressed) break
                                        val cell = g.cellAt(c.position)
                                        if (cell != null && design.at(cell.first, cell.second) == null) {
                                            edit(design.with(Placed(cell.first, cell.second, b)))
                                        }
                                        c.consume()
                                    }
                                }
                            }
                        }
                ) {
                    val g = fitGrid(IntSize(size.width.toInt(), size.height.toInt()), garage.columns, garage.rows)
                    drawGrid(g)
                    val moving = drag?.from
                    val shown = if (moving != null) design.without(moving.col, moving.row) else design
                    drawDesign(shown, g.origin, g.cell, loose)
                    drag?.let { d ->
                        g.cellAt(d.at - gridRoot + Offset(0f, -g.cell * GHOST_LIFT))?.let { (c, r) ->
                            drawRect(
                                Color(0x55FFFFFF),
                                Offset(g.left + c * g.cell, g.bottom - (r + 1) * g.cell),
                                Size(g.cell, g.cell),
                            )
                        }
                    }
                }
            }

            /** The parts to pick from: wrapped beside the grid, or one scrolling row under it. */
            val palette = @Composable { oneRow: Boolean ->
                val tiles = @Composable {
                    Part.entries.forEach { part ->
                        val owned = garage.owns(part)
                        PartTile(
                            part = part,
                            owned = owned,
                            selected = !erasing && brush == part,
                            onTap = {
                                if (owned) {
                                    brush = part; erasing = false
                                } else {
                                    buying = part
                                }
                            },
                            // In a scrolling row, sideways swipes scroll; drag up to pick a part.
                            upOnly = oneRow,
                            onDragStart = { at ->
                                if (owned) drag = Drag(part, 0, null).also { it.at = at }
                            },
                            onDrag = { delta -> drag?.let { it.at += delta } },
                            onDragEnd = {
                                drag?.let { drop(it) }
                                drag = null
                            },
                        )
                    }
                    EraserTile(selected = erasing) { erasing = !erasing }
                }
                if (oneRow) {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) { tiles() }
                } else {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) { tiles() }
                }
            }

            val info = @Composable {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    tip?.let { Text(it, color = Gold, fontSize = 14.sp, fontWeight = FontWeight.Bold) }
                    if (problems.isEmpty()) {
                        Text(
                            "Weight ${car.totalMass.toInt()} kg  ·  Pull ${"%.1f".format(car.engineForce / car.totalMass)} m/s²  ·  " +
                                "Top ${(car.topSpeed * 3.6f).toInt()} km/h  ·  Fuel ${(car.fuelCapacity / car.burnRate).toInt()} s  ·  " +
                                "Air tilt ${"%.1f".format(car.airTorque / car.inertia)}  ·  Reverse ${(car.reverseSpeed * 3.6f).toInt()} km/h  ·  " +
                                "Brakes ${"%.1f".format(car.brakeGrip)}×",
                            color = Muted, fontSize = 13.sp,
                        )
                    } else {
                        problems.forEach { Text(it, color = Bad, fontSize = 14.sp, fontWeight = FontWeight.Bold) }
                    }
                    if (runInProgress) Text("Changes apply from your next run.", color = Muted, fontSize = 12.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        garage.nextLimitPrice?.let { price ->
                            OutlinedButton(
                                onClick = { if (garage.raiseLimit()) version++ },
                                enabled = garage.coins >= price,
                            ) { Text("Build limit +${Garage.LIMIT_STEP}  ● $price", fontSize = 13.sp) }
                        }
                        TextButton(onClick = { edit(Design.STARTER) }) { Text("Reset car") }
                        TextButton(onClick = { helping = true }) { Text("Help ?") }
                    }
                }
            }

            if (wide) {
                Column(Modifier.fillMaxSize()) {
                    header()
                    Row(Modifier.fillMaxSize()) {
                        grid(Modifier.weight(1f).fillMaxHeight())
                        Column(
                            Modifier
                                .width(330.dp)
                                .fillMaxHeight()
                                .padding(8.dp)
                                .background(Panel, RoundedCornerShape(12.dp))
                                .padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            palette(false)
                            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) { info() }
                        }
                    }
                }
            } else {
                Column(Modifier.fillMaxSize()) {
                    header()
                    // The grid takes whatever the compact panel below leaves.
                    grid(Modifier.fillMaxWidth().weight(1f))
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                            .background(Panel, RoundedCornerShape(12.dp))
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        palette(true)
                        info()
                    }
                }
            }
        }

        // The part under the finger while dragging, lifted a little so it stays visible.
        Canvas(Modifier.fillMaxSize().onGloballyPositioned { overlayRoot = it.positionInRoot() }) {
            val d = drag ?: return@Canvas
            val cell = geometry().cell.takeIf { it > 0f } ?: 40.dp.toPx()
            drawPartIcon(d.part, d.turn, d.at - overlayRoot + Offset(0f, -cell * GHOST_LIFT), cell, fit = false)
        }
    }

    if (helping) {
        AlertDialog(
            onDismissRequest = { helping = false },
            title = { Text("Building your car") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Drag parts onto the grid, or pick one and tap squares. Drag a part off the grid to remove it.")
                    Text("Tap a wedge to turn it, or a flex joint to choose floppy, soft, medium or stiff.")
                    Text("Add a Throttle to get a Power slider above the brake while driving: slide it down to save fuel.")
                    Text("Snow chains go on wheels: drop them on a wheel, or pick them and tap wheels, to fit or remove them. Each chained wheel costs 2 build points, grips a little on ice, drags less in snow and mud, and is a bit slower.")
                    Text("Each part uses build points (the number on its tile). Spend coins on a higher build limit or on new parts.")
                    Text("Each coin on the road can only be picked up once per map. Every run also pays 1 coin for each ${HillRiderState.BONUS_METRES} m driven, and harder maps pay more for both.")
                    Text("Each map has its own coins, cars, parts and build limit. You're building for ${garage.map.title}.")
                    Text("Tap the Car button at the top to switch between up to ${Garage.SLOTS} cars. Each remembers its own best.")
                    Text("To bring a car from another map, tap the Car button, then Clone from another map. Its parts may need unlocking here.")
                }
            },
            confirmButton = { TextButton(onClick = { helping = false }) { Text("Got it") } },
        )
    }

    if (pickingCar) {
        AlertDialog(
            onDismissRequest = { pickingCar = false },
            title = { Text("Your cars") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    version
                    for (slot in 0 until Garage.SLOTS) {
                        SlotTile(
                            slot = slot,
                            selected = slot == garage.selected,
                            saved = garage.hasCar(slot),
                            best = garage.best(slot),
                        ) {
                            if (slot != garage.selected) {
                                val fresh = !garage.hasCar(slot)
                                garage.select(slot)
                                design = garage.design
                                tip = "Car ${slot + 1}" + if (fresh) ": a copy of your last car to tinker with" else ""
                                version++
                            }
                            pickingCar = false
                        }
                    }
                    Text("An empty slot starts as a copy of the car you're on.", color = Muted, fontSize = 12.sp)
                    if (HillMap.ORDER.any { m -> m != garage.map && (0 until Garage.SLOTS).any { garage.hasCar(it, m) } }) {
                        OutlinedButton(onClick = { pickingCar = false; cloning = true }, modifier = Modifier.fillMaxWidth()) {
                            Text("Clone from another map", color = Color.White)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { pickingCar = false }) { Text("Close") } },
        )
    }

    if (cloning) {
        AlertDialog(
            onDismissRequest = { cloning = false },
            title = { Text("Clone a car") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Copy a car you built on another map onto ${garage.map.title}.", color = Muted, fontSize = 12.sp)
                    for (m in HillMap.ORDER) {
                        if (m == garage.map) continue
                        val cars = (0 until Garage.SLOTS).filter { garage.hasCar(it, m) }
                        if (cars.isEmpty()) continue
                        Text(m.title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        for (slot in cars) {
                            SlotTile(slot = slot, selected = false, saved = true, best = garage.best(slot, m)) {
                                cloning = false
                                cloneFrom = m to slot
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { cloning = false }) { Text("Close") } },
        )
    }

    cloneFrom?.let { (m, slot) ->
        val target = garage.cloneTarget
        val replacing = garage.hasCar(target)
        AlertDialog(
            onDismissRequest = { cloneFrom = null },
            title = { Text("Clone ${m.title} car ${slot + 1}?") },
            text = {
                Text(
                    if (replacing) "Every slot here is full, so this replaces Car ${target + 1} on ${garage.map.title} and its best."
                    else "It goes into Car ${target + 1} on ${garage.map.title}."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    garage.cloneCar(m, slot)
                    design = garage.design
                    tip = "Car ${target + 1}: cloned from ${m.title}"
                    version++
                    cloneFrom = null
                }) { Text(if (replacing) "Replace" else "Clone") }
            },
            dismissButton = { TextButton(onClick = { cloneFrom = null }) { Text("Cancel") } },
        )
    }

    buying?.let { part ->
        AlertDialog(
            onDismissRequest = { buying = null },
            title = { Text("Unlock ${part.title}?") },
            text = { Text(part.blurb + "\nUses ${part.cost} build points.\n\nYou have ● ${garage.coins}.") },
            confirmButton = {
                Button(
                    onClick = {
                        if (garage.unlock(part)) {
                            brush = part; erasing = false; version++
                        }
                        buying = null
                    },
                    enabled = garage.coins >= part.price,
                ) { Text("Unlock  ● ${part.price}") }
            },
            dismissButton = { TextButton(onClick = { buying = null }) { Text("Not now") } },
        )
    }
}

/** How many squares above the finger a dragged part floats. */
private const val GHOST_LIFT = 0.9f

/** The biggest grid that fits, with room below the bottom row for big wheels and a little all round. */
private fun fitGrid(size: IntSize, cols: Int, rows: Int): GridGeometry {
    val cell = min(size.width / (cols + 0.6f), size.height / (rows + 2.2f))
    return GridGeometry(Offset((size.width - cols * cell) / 2f, size.height - cell * 1.6f), cell, cols, rows)
}

internal fun DrawScope.drawGrid(g: GridGeometry) {
    drawRoundRect(
        Color(0xFF263238),
        Offset(g.left - g.cell * 0.2f, g.bottom - g.rows * g.cell - g.cell * 0.2f),
        Size(g.cols * g.cell + g.cell * 0.4f, g.rows * g.cell + g.cell * 0.4f),
        CornerRadius(g.cell * 0.2f),
    )
    for (c in 0..g.cols) {
        val x = g.left + c * g.cell
        drawLine(Color(0xFF37474F), Offset(x, g.bottom), Offset(x, g.bottom - g.rows * g.cell), 1.5f)
    }
    for (r in 0..g.rows) {
        val y = g.bottom - r * g.cell
        drawLine(Color(0xFF37474F), Offset(g.left, y), Offset(g.left + g.cols * g.cell, y), 1.5f)
    }
    // The ground, for scale.
    drawLine(Color(0xFF6D4C41), Offset(0f, g.bottom + g.cell * 1.3f), Offset(size.width, g.bottom + g.cell * 1.3f), g.cell * 0.12f)
}

/** One part on its own, centred on [c], [s] pixels per grid square. */
internal fun DrawScope.drawPartIcon(part: Part, turn: Int, c: Offset, s: Float, fit: Boolean) {
    when {
        part.isWheel -> {
            val r = part.radius / Part.CELL * s
            drawWheel(part, c, if (fit) min(r, s * 0.48f) else r, 0f)
        }
        part == Part.TREAD -> drawTread(listOf(c - Offset(s * 0.3f, 0f), c + Offset(s * 0.3f, 0f)), s * 0.3f, 0f)
        else -> drawPart(Placed(0, 0, part, turn), c, s * if (fit) 0.8f else 1f)
    }
}

@Composable
private fun PartTile(
    part: Part,
    owned: Boolean,
    selected: Boolean,
    onTap: () -> Unit,
    upOnly: Boolean,
    onDragStart: (Offset) -> Unit,
    onDrag: (Offset) -> Unit,
    onDragEnd: () -> Unit,
) {
    var root by remember { mutableStateOf(Offset.Zero) }
    val shape = RoundedCornerShape(10.dp)
    Column(
        Modifier
            .width(56.dp)
            .background(Color(0xFF263238), shape)
            .border(2.dp, if (selected) Gold else Color.Transparent, shape)
            .onGloballyPositioned { root = it.positionInRoot() }
            .pointerInput(owned) { detectTapGestures { onTap() } }
            .pointerInput(owned, upOnly) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var picked = false
                    val start = awaitTouchSlopOrCancellation(down.id) { change, over ->
                        // Leave sideways swipes to the scrolling row.
                        if (!upOnly || abs(over.y) > abs(over.x)) {
                            change.consume()
                            picked = true
                        }
                    } ?: return@awaitEachGesture
                    if (!picked) return@awaitEachGesture
                    onDragStart(root + start.position)
                    drag(start.id) { change ->
                        onDrag(change.positionChange())
                        change.consume()
                    }
                    onDragEnd()
                }
            }
            .padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Canvas(Modifier.size(40.dp)) {
            drawPartIcon(part, 0, center, size.width * 0.6f, fit = true)
            if (!owned) drawRect(Color(0x99101418))
        }
        Text(
            if (owned) "${part.title} · ${part.cost}" else "● ${part.price}",
            color = if (owned) Color.White else Gold,
            fontSize = 10.sp,
            lineHeight = 11.sp,
            maxLines = 2,
            textAlign = TextAlign.Center,
        )
    }
}

/** One saved car in the car picker: its number and its best distance. */
@Composable
private fun SlotTile(slot: Int, selected: Boolean, saved: Boolean, best: Int, onTap: () -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .background(if (selected) Color(0xFF37474F) else Color(0xFF263238), shape)
            .border(2.dp, if (selected) Gold else Color.Transparent, shape)
            .pointerInput(slot) { detectTapGestures { onTap() } }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Car ${slot + 1}", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.weight(1f))
        Text(
            when {
                best > 0 -> "Best $best m"
                saved -> "No runs yet"
                else -> "Empty"
            },
            color = if (best > 0) Gold else Muted,
            fontSize = 14.sp,
        )
    }
}

@Composable
private fun EraserTile(selected: Boolean, onTap: () -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    Column(
        Modifier
            .width(56.dp)
            .background(Color(0xFF263238), shape)
            .border(2.dp, if (selected) Bad else Color.Transparent, shape)
            .pointerInput(Unit) { detectTapGestures { onTap() } }
            .padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Canvas(Modifier.size(40.dp)) {
            val s = size.width * 0.55f
            drawLine(Bad, center - Offset(s / 2, s / 2), center + Offset(s / 2, s / 2), s * 0.18f)
            drawLine(Bad, center - Offset(-s / 2, s / 2), center + Offset(-s / 2, s / 2), s * 0.18f)
            drawCircle(Bad, s * 0.75f, center, style = Stroke(s * 0.08f))
        }
        Text("Remove", color = Color.White, fontSize = 10.sp)
    }
}
