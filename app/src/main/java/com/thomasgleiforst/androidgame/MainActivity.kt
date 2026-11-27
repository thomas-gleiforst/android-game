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
    private lateinit var sessions: GameSessions

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        sessions = GameSessions(applicationContext)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                var current by rememberSaveable { mutableStateOf<String?>(null) }
                val game = current?.let { name -> Game.entries.firstOrNull { it.name == name } }
                val exit = {
                    game?.let { sessions.leave(it) }
                    current = null
                }
                when (game) {
                    null -> MenuScreen(inProgress = sessions::inProgress, onPlay = { current = it.name })
                    Game.HILL_RIDER -> HillRiderScreen(sessions.hillRider, onExit = exit)
                    Game.DROP_MERGE -> MergeScreen(sessions.merge, onExit = exit)
                    Game.TINY_TOWERS -> TowersScreen(sessions.towers, onExit = exit)
                    Game.DODGE -> DodgeScreen(sessions.dodge, onExit = exit)
                }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        sessions.pauseAndSaveAll()
    }
}
