package com.thomasgleiforst.androidgame

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.thomasgleiforst.androidgame.dodge.DodgeScreen
import com.thomasgleiforst.androidgame.hillrider.HillRiderScreen
import com.thomasgleiforst.androidgame.merge.MergeScreen
import com.thomasgleiforst.androidgame.towers.TowersScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                var current by rememberSaveable { mutableStateOf<String?>(null) }
                val exit = { current = null }
                when (current?.let { name -> Game.entries.firstOrNull { it.name == name } }) {
                    null -> MenuScreen(onPlay = { current = it.name })
                    Game.HILL_RIDER -> HillRiderScreen(onExit = exit)
                    Game.DROP_MERGE -> MergeScreen(onExit = exit)
                    Game.TINY_TOWERS -> TowersScreen(onExit = exit)
                    Game.DODGE -> DodgeScreen(onExit = exit)
                }
            }
        }
    }
}
