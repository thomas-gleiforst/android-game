package com.thomasgleiforst.androidgame.common

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** Full-screen container for a game with a "Menu" button and back-gesture handling. */
@Composable
fun GameFrame(
    onExit: () -> Unit,
    background: Color = Color(0xFF101418),
    content: @Composable BoxScope.() -> Unit,
) {
    BackHandler(onBack = onExit)
    Box(
        Modifier
            .fillMaxSize()
            .background(background)
    ) {
        content()
        TextButton(
            onClick = onExit,
            modifier = Modifier
                .safeDrawingPadding()
                .align(Alignment.TopEnd)
                .padding(8.dp)
                .background(Color(0x66000000), RoundedCornerShape(50)),
        ) {
            Text("Menu", color = Color.White)
        }
    }
}
