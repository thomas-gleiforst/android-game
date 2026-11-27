package com.thomasgleiforst.androidgame.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos

/**
 * Calls [onUpdate] once per display frame with the elapsed seconds (clamped so a pause
 * doesn't make objects jump). Returns a frame counter: read it inside a draw block or
 * composable to redraw every frame.
 */
@Composable
fun rememberGameLoop(onUpdate: (dt: Float) -> Unit): State<Long> {
    val frame = remember { mutableLongStateOf(0L) }
    val update by rememberUpdatedState(onUpdate)
    LaunchedEffect(Unit) {
        var last = 0L
        while (true) {
            withFrameNanos { now ->
                if (last != 0L) update(((now - last) / 1_000_000_000f).coerceAtMost(0.05f))
                last = now
                frame.longValue = now
            }
        }
    }
    return frame
}
