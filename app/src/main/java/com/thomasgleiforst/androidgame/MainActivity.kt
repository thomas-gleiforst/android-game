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
import com.thomasgleiforst.androidgame.cascade.CascadeScreen
import com.thomasgleiforst.androidgame.common.PrefsStore
import com.thomasgleiforst.androidgame.hillrider.Garage
import com.thomasgleiforst.androidgame.hillrider.GarageScreen
import com.thomasgleiforst.androidgame.hillrider.HillRiderScreen
import com.thomasgleiforst.androidgame.merge.MergeScreen
import com.thomasgleiforst.androidgame.towers.TowersScreen

class MainActivity : ComponentActivity() {
    private lateinit var sessions: GameSessions
    private lateinit var garage: Garage

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        sessions = GameSessions(applicationContext)
        garage = Garage(PrefsStore(applicationContext, "hill_rider_garage"))
        enableEdgeToEdge()
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                var current by rememberSaveable { mutableStateOf<String?>(null) }
                var inGarage by rememberSaveable { mutableStateOf(false) }
                val game = current?.let { name -> Game.entries.firstOrNull { it.name == name } }
                val exit = {
                    game?.let { sessions.leave(it) }
                    current = null
                }
                if (game == Game.HILL_RIDER && inGarage) {
                    val rider = sessions.hillRider
                    GarageScreen(garage, runInProgress = rider.hasProgress && !rider.isGameOver) {
                        garage.design.takeIf { it.problems().isEmpty() }?.let { rider.nextDesign = it }
                        // Nothing to lose yet: start straight away with the new car.
                        if (!rider.hasProgress || rider.isGameOver) rider.reset()
                        inGarage = false
                    }
                } else when (game) {
                    null -> MenuScreen(inProgress = sessions::inProgress, onPlay = { current = it.name })
                    Game.HILL_RIDER -> {
                        val rider = sessions.hillRider
                        // Pick up garage changes made before this run started.
                        val built = garage.design.takeIf { it.problems().isEmpty() }
                        if (!rider.hasProgress && built != null && rider.design != built) {
                            rider.nextDesign = built
                            rider.reset()
                        }
                        HillRiderScreen(rider, garage, onGarage = { inGarage = true }, onExit = exit)
                    }
                    Game.DROP_MERGE -> MergeScreen(sessions.merge, onExit = exit)
                    Game.TINY_TOWERS -> TowersScreen(sessions.towers, onExit = exit)
                    Game.DODGE -> DodgeScreen(sessions.dodge, onExit = exit)
                    Game.CASCADE -> CascadeScreen(sessions.cascade, onExit = exit)
                }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        sessions.pauseAndSaveAll()
    }
}
