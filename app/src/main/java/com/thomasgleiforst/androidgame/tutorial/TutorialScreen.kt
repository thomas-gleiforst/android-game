package com.thomasgleiforst.androidgame.tutorial

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.thomasgleiforst.androidgame.Game
import com.thomasgleiforst.androidgame.common.rememberGameLoop

private val Card = Color(0xFF1C2329)
private val Muted = Color(0xFFB0BEC5)

/**
 * Step-by-step instructions for [game], one animated picture per page. Covers everything
 * behind it and takes all touches, so it can sit on top of a paused game.
 */
@Composable
fun TutorialScreen(game: Game, onClose: () -> Unit) {
    val steps = remember(game) { Tutorials.of(game) }
    var page by rememberSaveable(game) { mutableIntStateOf(0) }
    val last = page == steps.lastIndex
    BackHandler(onBack = onClose)

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(Color(0xFF101418))
            // Swipe between pages. This also keeps touches away from the game underneath.
            .pointerInput(game) {
                var dragged = 0f
                detectHorizontalDragGestures(
                    onDragStart = { dragged = 0f },
                    onDragEnd = {
                        if (dragged < -SWIPE.toPx() && page < steps.lastIndex) page++
                        if (dragged > SWIPE.toPx() && page > 0) page--
                    },
                ) { _, amount -> dragged += amount }
            }
            .safeDrawingPadding()
            .padding(16.dp),
        contentAlignment = Alignment.Center,
    ) {
        // Side by side when the screen is wide and short, stacked otherwise.
        val wide = maxWidth > maxHeight * 1.2f && maxHeight < 560.dp
        Column(
            Modifier
                .widthIn(max = if (wide) 900.dp else 560.dp)
                .heightIn(max = 760.dp)
                .fillMaxSize(),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("How to play", color = Muted, fontSize = 14.sp)
                    Text(game.title, color = game.accent, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                }
                if (!last) TextButton(onClick = onClose) { Text("Skip", color = Muted, fontSize = 16.sp) }
            }
            Spacer(Modifier.height(10.dp))
            if (wide) {
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    Picture(steps[page], Modifier.weight(1.1f))
                    Words(steps[page], Modifier.weight(1f))
                }
            } else {
                Picture(steps[page], Modifier.fillMaxWidth())
                Spacer(Modifier.height(18.dp))
                Words(steps[page], Modifier.weight(1f).fillMaxWidth())
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    if (page > 0) TextButton(onClick = { page-- }) { Text("Back", color = Color.White, fontSize = 16.sp) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    steps.indices.forEach { i ->
                        Box(Modifier.size(9.dp).background(if (i == page) game.accent else Color(0xFF455A64), CircleShape))
                    }
                }
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                    Button(
                        onClick = { if (last) onClose() else page++ },
                        colors = ButtonDefaults.buttonColors(containerColor = game.accent, contentColor = Color(0xFF101418)),
                    ) { Text(if (last) "Got it" else "Next", fontSize = 16.sp, fontWeight = FontWeight.Bold) }
                }
            }
        }
    }
}

private val SWIPE = 48.dp

@Composable
private fun Picture(step: TutorialStep, modifier: Modifier) {
    // Keyed by page, so every picture starts from its beginning.
    key(step) {
        val clock = remember { FloatArray(1) }
        val frame by rememberGameLoop { dt -> clock[0] = (clock[0] + dt) % step.seconds }
        val measurer = rememberTextMeasurer()
        Canvas(
            modifier
                .aspectRatio(Stage.W / Stage.H)
                .clip(RoundedCornerShape(16.dp))
                .background(Card),
        ) {
            frame // read so the picture redraws each frame
            step.draw(Stage(this, measurer), clock[0])
        }
    }
}

@Composable
private fun Words(step: TutorialStep, modifier: Modifier) {
    key(step) {
        Column(modifier.verticalScroll(rememberScrollState())) {
            Text(step.title, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Text(step.text, color = Color(0xFFCFD8DC), fontSize = 17.sp, lineHeight = 24.sp)
        }
    }
}
