package com.thomasgleiforst.androidgame.common

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Title of a screen opened from the main menu, with a back arrow in front of it. */
@Composable
fun ScreenHeader(title: String, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        // Moved left so the arrow itself, not its larger touch area, lines up with the text below.
        IconButton(onClick = onBack, modifier = Modifier.offset(x = (-12).dp).semantics { contentDescription = "Back to menu" }) {
            Canvas(Modifier.size(24.dp)) {
                val u = size.width / 24f
                val tip = Offset(4 * u, 12 * u)
                fun line(from: Offset, to: Offset) = drawLine(Color.White, from, to, strokeWidth = 2.2f * u, cap = StrokeCap.Round)
                line(tip, Offset(20 * u, 12 * u))
                line(tip, Offset(11 * u, 5 * u))
                line(tip, Offset(11 * u, 19 * u))
            }
        }
        Text(
            title, color = Color.White, fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f).offset(x = (-6).dp),
        )
    }
}
