package com.thomasgleiforst.androidgame.hillrider

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Panel = Color(0xFF1C2329)
private val Muted = Color(0xFFB0BEC5)
private val Gold = Color(0xFFFFE082)

/** Spend Hill Rider coins on upgrades, bodies and tyres. */
@Composable
fun GarageScreen(garage: Garage, runInProgress: Boolean, onDone: () -> Unit) {
    BackHandler(onBack = onDone)
    // Bumped after every purchase so everything re-reads the garage.
    var version by remember { mutableIntStateOf(0) }
    val refresh = { version++ }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0xFF101418))
            .safeDrawingPadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        version
        val spec = garage.spec()
        Column(
            Modifier
                .widthIn(max = 640.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Garage", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.weight(1f))
                Text("● ${garage.coins}", color = Gold, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(12.dp))
                Button(onClick = onDone) { Text("Done") }
            }
            if (runInProgress) {
                Text("Changes apply from your next run.", color = Muted, fontSize = 13.sp)
            }

            // Current car and its stats.
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(Panel, RoundedCornerShape(12.dp))
                    .padding(12.dp),
            ) {
                Canvas(
                    Modifier
                        .fillMaxWidth()
                        .height(120.dp)
                ) {
                    drawRoundRect(Color(0xFF4FC3F7), cornerRadius = CornerRadius(12.dp.toPx()))
                    drawRect(Color(0xFF8D6E63), Offset(0f, size.height * 0.82f), Size(size.width, size.height * 0.18f))
                    val ppm = size.height / 4.2f
                    val h = spec.wheelRadius + maxOf(spec.body.rearRoof.y, spec.body.frontRoof.y)
                    // Sit the wheels on the ground line.
                    drawCarPreview(spec, Offset(size.width / 2f, size.height * 0.82f - h / 2f * ppm), ppm)
                }
                Spacer(Modifier.height(8.dp))
                Text("${spec.body.title} on ${spec.tire.title} tyres", color = Color.White, fontWeight = FontWeight.Bold)
                Stat("Top speed", spec.maxSpeed / 32f)
                Stat("Acceleration", spec.driveAccel / 18f)
                Stat("Fuel", spec.fuelSeconds / 70f)
                Stat("Grip", spec.grip / 2f)
                Stat("Air control", spec.airSpin / 16f)
            }

            Section("Upgrades")
            Upgrade.entries.forEach { upgrade ->
                val level = garage.level(upgrade)
                val price = garage.upgradePrice(upgrade)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(Panel, RoundedCornerShape(12.dp))
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(upgrade.title, color = Color.White, fontWeight = FontWeight.Bold)
                        Text(upgrade.blurb, color = Muted, fontSize = 13.sp)
                        Row(Modifier.padding(top = 6.dp)) {
                            repeat(Upgrade.MAX_LEVEL) { i ->
                                Box(
                                    Modifier
                                        .padding(end = 4.dp)
                                        .size(width = 22.dp, height = 8.dp)
                                        .background(if (i < level) Gold else Color(0xFF37474F), RoundedCornerShape(4.dp))
                                )
                            }
                        }
                    }
                    if (price == null) {
                        Text("Max", color = Muted)
                    } else {
                        Button(
                            onClick = { garage.buyUpgrade(upgrade); refresh() },
                            enabled = garage.coins >= price,
                        ) { Text("● $price") }
                    }
                }
            }

            Section("Bodies")
            PartRow(
                items = Body.entries,
                title = { it.title },
                blurb = { it.blurb },
                price = { it.price },
                owned = { garage.owns(it) },
                selected = { it == garage.body },
                coins = garage.coins,
                preview = { CarSpec.build(it, garage.tire, emptyMap()) },
                onPick = { garage.choose(it); refresh() },
            )

            Section("Tyres")
            PartRow(
                items = Tire.entries,
                title = { it.title },
                blurb = { it.blurb },
                price = { it.price },
                owned = { garage.owns(it) },
                selected = { it == garage.tire },
                coins = garage.coins,
                preview = { CarSpec.build(garage.body, it, emptyMap()) },
                onPick = { garage.choose(it); refresh() },
            )
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun Section(title: String) {
    Text(title, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
}

@Composable
private fun Stat(label: String, fraction: Float) {
    Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Muted, fontSize = 13.sp, modifier = Modifier.width(100.dp))
        Canvas(Modifier.weight(1f).height(8.dp)) {
            drawRoundRect(Color(0xFF37474F), cornerRadius = CornerRadius(size.height / 2))
            drawRoundRect(
                Color(0xFF66BB6A),
                size = Size(size.width * fraction.coerceIn(0.05f, 1f), size.height),
                cornerRadius = CornerRadius(size.height / 2),
            )
        }
    }
}

@Composable
private fun <T> PartRow(
    items: List<T>,
    title: (T) -> String,
    blurb: (T) -> String,
    price: (T) -> Int,
    owned: (T) -> Boolean,
    selected: (T) -> Boolean,
    coins: Int,
    preview: (T) -> CarSpec,
    onPick: (T) -> Unit,
) {
    Row(
        Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items.forEach { item ->
            val isOwned = owned(item)
            val affordable = isOwned || coins >= price(item)
            val shape = RoundedCornerShape(12.dp)
            Column(
                Modifier
                    .width(150.dp)
                    .background(Panel, shape)
                    .border(2.dp, if (selected(item)) Gold else Color.Transparent, shape)
                    .clickable(enabled = affordable && !selected(item)) { onPick(item) }
                    .padding(10.dp),
            ) {
                val spec = preview(item)
                Canvas(
                    Modifier
                        .fillMaxWidth()
                        .height(70.dp)
                ) {
                    val ppm = size.height / 3.6f
                    drawCarPreview(spec, Offset(size.width / 2f, size.height / 2f), ppm)
                }
                Text(title(item), color = Color.White, fontWeight = FontWeight.Bold)
                Text(blurb(item), color = Muted, fontSize = 12.sp)
                Text(
                    when {
                        selected(item) -> "Selected"
                        isOwned -> "Tap to use"
                        else -> "● ${price(item)}"
                    },
                    color = if (affordable) Gold else Color(0xFF78909C),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
    }
}
