package com.thomasgleiforst.androidgame

import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.thomasgleiforst.androidgame.alchemy.AlchemyScreen
import com.thomasgleiforst.androidgame.dodge.DodgeScreen
import com.thomasgleiforst.androidgame.boomtown.BoomtownScreen
import com.thomasgleiforst.androidgame.cascade.CascadeScreen
import com.thomasgleiforst.androidgame.common.BugReport
import com.thomasgleiforst.androidgame.common.GameLog
import com.thomasgleiforst.androidgame.common.HighScores
import com.thomasgleiforst.androidgame.common.LocalBugReport
import com.thomasgleiforst.androidgame.common.LocalLeaderboard
import com.thomasgleiforst.androidgame.common.LocalScoreShare
import com.thomasgleiforst.androidgame.common.LocalTutorial
import com.thomasgleiforst.androidgame.common.PrefsStore
import com.thomasgleiforst.androidgame.common.ScoreShare
import com.thomasgleiforst.androidgame.hillrider.Garage
import com.thomasgleiforst.androidgame.hillrider.GarageScreen
import com.thomasgleiforst.androidgame.hillrider.HillRiderScreen
import com.thomasgleiforst.androidgame.home.HomePopupDialog
import com.thomasgleiforst.androidgame.lucky21.Lucky21Screen
import com.thomasgleiforst.androidgame.lumen.LumenScreen
import com.thomasgleiforst.androidgame.merge.MergeScreen
import com.thomasgleiforst.androidgame.overflow.OverflowScreen
import com.thomasgleiforst.androidgame.play.Leaderboards
import com.thomasgleiforst.androidgame.play.LocalProgress
import com.thomasgleiforst.androidgame.play.PlayGamesLink
import com.thomasgleiforst.androidgame.play.PlayGamesScreen
import com.thomasgleiforst.androidgame.ricochet.RicochetScreen
import com.thomasgleiforst.androidgame.saves.SavesScreen
import com.thomasgleiforst.androidgame.snug.SnugScreen
import com.thomasgleiforst.androidgame.tollbridge.TollBridgeScreen
import com.thomasgleiforst.androidgame.towers.TowersScreen
import com.thomasgleiforst.androidgame.tutorial.TutorialScreen
import com.thomasgleiforst.androidgame.tutorial.TutorialsSeen
import com.thomasgleiforst.androidgame.wordvault.WordVaultScreen

class MainActivity : ComponentActivity() {
    private lateinit var sessions: GameSessions
    private lateinit var garage: Garage
    private lateinit var scoreBoard: ScoreBoard
    private lateinit var tutorials: TutorialsSeen
    private lateinit var stats: PlayStats
    private lateinit var progress: LocalProgress
    private lateinit var playGames: PlayGamesLink
    private val homePopups get() = (application as GameLabApp).homePopups

    /**
     * False while a game is open, null until the first screen shows. Progress from the cloud is
     * only put in place on the main menu.
     */
    private var onMenu: Boolean? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        BugReport.installCrashCatcher(applicationContext)
        GameLog.log(if (savedInstanceState == null) "App started" else "App restored")
        sessions = GameSessions(applicationContext)
        garage = Garage(PrefsStore(applicationContext, "hill_rider_garage"))
        val scores = HighScores(applicationContext)
        scoreBoard = ScoreBoard(scores, garage)
        tutorials = TutorialsSeen(PrefsStore(applicationContext, "tutorials"))
        stats = PlayStats(PrefsStore(applicationContext, "play_stats"), SystemClock::elapsedRealtime)
        progress = LocalProgress(applicationContext)
        playGames = PlayGamesLink(
            this, progress, scores,
            onMenu = { onMenu == true },
            saveGames = sessions::pauseAndSaveAll,
            runsReplaced = sessions::reload,
        )
        enableEdgeToEdge()
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                var current by rememberSaveable { mutableStateOf<String?>(null) }
                // The menu category being looked at, still there after coming back from a game.
                var category by rememberSaveable { mutableStateOf<String?>(null) }
                var inGarage by rememberSaveable { mutableStateOf(false) }
                var inPlayGames by rememberSaveable { mutableStateOf(false) }
                var inDevTools by rememberSaveable { mutableStateOf(false) }
                var inSaves by rememberSaveable { mutableStateOf(false) }
                // The game whose tutorial is open, over the game itself or over the main menu.
                var tutorial by rememberSaveable { mutableStateOf<String?>(null) }
                val game = current?.let { name -> Game.entries.firstOrNull { it.name == name } }
                LaunchedEffect(game, inGarage) {
                    GameLog.log("Screen: " + (game?.title ?: "Main menu") + if (inGarage && game != null) " garage" else "")
                }
                DisposableEffect(game) {
                    game?.let(stats::start)
                    onDispose { stats.leave() }
                }
                val learning = tutorial?.let { name -> Game.entries.firstOrNull { it.name == name } }
                if (learning != null && learning == game) SideEffect { sessions.holdForTutorial(learning) }
                SideEffect { onMenu = game == null }
                // Runs once the game's screen is gone, as some games record their score on the way out.
                LaunchedEffect(game == null) { if (game == null) playGames.update() }
                val exit = {
                    game?.let { sessions.leave(it) }
                    current = null
                    progress.markPlayed()
                }
                CompositionLocalProvider(
                    LocalBugReport provides game?.let { g -> { sendReport(g) } },
                    LocalScoreShare provides game?.let { g -> { ScoreShare.shareGame(this@MainActivity, scoreBoard.entry(g)) } },
                    LocalLeaderboard provides game?.takeIf { playGames.boardsOn }?.let { g -> { playGames.showLeaderboard(g) } },
                    LocalTutorial provides game?.let { g -> { tutorial = g.name } },
                ) {
                    if (game == null && inDevTools && BuildConfig.DEBUG) {
                        DevToolsScreen(garage, sessions, homePopups, onBack = { inDevTools = false })
                    } else if (game == null && inPlayGames) {
                        PlayGamesScreen(playGames, onBack = { inPlayGames = false })
                    } else if (game == null && inSaves) {
                        SavesScreen(sessions, onBack = {
                            inSaves = false
                            // Imported progress goes to the cloud too, if that's on.
                            playGames.update()
                        })
                    } else if (game == Game.HILL_RIDER && inGarage) {
                        val rider = sessions.hillRider
                        GarageScreen(garage, runInProgress = rider.hasProgress && !rider.isGameOver) {
                            garage.sendTo(rider)
                            // Nothing to lose yet: start straight away with the new car.
                            if (!rider.hasProgress || rider.isGameOver) rider.reset()
                            inGarage = false
                        }
                    } else when (game) {
                        null -> MenuScreen(
                            MenuActions(
                                inProgress = sessions::inProgress,
                                onPlay = {
                                    // The first time someone opens a game, show how it works.
                                    if (tutorials.shouldOffer(it, scores.best(it.name), sessions.inProgress(it))) tutorial = it.name
                                    current = it.name
                                },
                                onTutorial = { tutorial = it.name },
                            ),
                            stats,
                            open = category?.let { name -> Category.entries.firstOrNull { it.name == name } },
                            onOpen = { category = it?.name },
                            onShareAll = { ScoreShare.shareAll(this@MainActivity, scoreBoard.all()) },
                            onReportBug = { sendReport(null) },
                            onPlayGames = if (PlayGamesLink.available(this@MainActivity)) ({ inPlayGames = true }) else null,
                            onLeaderboards = if (playGames.boardsOn) ({ playGames.showLeaderboard() }) else null,
                            refreshed = playGames.refreshed,
                            onSaves = { inSaves = true },
                            onDevTools = if (BuildConfig.DEBUG) ({ inDevTools = true }) else null,
                        )
                        Game.HILL_RIDER -> {
                            val rider = sessions.hillRider
                            // Pick up garage changes made before this run started.
                            if (!rider.hasProgress && garage.changes(rider)) rider.reset()
                            HillRiderScreen(rider, garage, onGarage = { inGarage = true }, onExit = exit)
                        }
                        Game.DROP_MERGE -> MergeScreen(sessions.merge, onExit = exit)
                        Game.TINY_TOWERS -> TowersScreen(sessions.towers, onExit = exit)
                        Game.DODGE -> DodgeScreen(sessions.dodge, onExit = exit)
                        Game.CASCADE -> CascadeScreen(sessions.cascade, onExit = exit)
                        Game.OVERFLOW -> OverflowScreen(sessions.overflow, onExit = exit)
                        Game.OVERFLOW_ZEN -> OverflowScreen(sessions.overflowZen, onExit = exit)
                        Game.LUMEN -> LumenScreen(sessions.lumen, onExit = exit)
                        Game.LUMEN_ZEN -> LumenScreen(sessions.lumenZen, onExit = exit)
                        Game.RICOCHET -> RicochetScreen(sessions.ricochet, onExit = exit)
                        Game.BOOMTOWN -> BoomtownScreen(sessions.boomtown, onExit = exit)
                        Game.LUCKY_21 -> Lucky21Screen(sessions.lucky21, onExit = exit)
                        Game.WORD_VAULT_TIMED -> WordVaultScreen(sessions.wordVaultTimed, onExit = exit)
                        Game.WORD_VAULT -> WordVaultScreen(sessions.wordVaultZen, onExit = exit)
                        Game.WORD_ALCHEMY -> AlchemyScreen(sessions.alchemy, onExit = exit)
                        Game.SNUG -> SnugScreen(sessions.snug, onExit = exit)
                        Game.TOLL_BRIDGE -> TollBridgeScreen(sessions.tollBridge, onExit = exit)
                    }
                    if (learning != null) {
                        TutorialScreen(learning) {
                            tutorials.markSeen(learning)
                            if (learning == game) sessions.releaseFromTutorial(learning)
                            tutorial = null
                        }
                    }
                    val onHome = game == null && category == null && learning == null && !inPlayGames && !inSaves && !inDevTools
                    LaunchedEffect(onHome) { if (onHome) pickHomePopup() }
                    homePopups.showing?.takeIf { onHome }?.let { popup ->
                        HomePopupDialog(
                            popup,
                            onClose = homePopups::close,
                            onSetUp = {
                                homePopups.close()
                                // Not there in test builds, which can only preview this pop-up.
                                inPlayGames = PlayGamesLink.available(this@MainActivity)
                            },
                            onNever = homePopups::neverAskAboutPlay,
                        )
                    }
                }
            }
        }
    }

    private fun pickHomePopup() {
        val app = packageManager.getPackageInfo(packageName, 0)
        homePopups.onHome(
            updated = app.lastUpdateTime > app.firstInstallTime,
            offerPlay = PlayGamesLink.available(this) && !playGames.cloudOn && !playGames.boardsOn &&
                Leaderboards.live.keys.any { HighScores(this).best(it) > 0 },
            nowHours = (System.currentTimeMillis() / 3_600_000).toInt(),
        )
    }

    /** Opens the bug form with the details needed to look into a problem in [game], or on the main menu if null. */
    private fun sendReport(game: Game?) {
        val where = game?.title ?: "Main menu"
        GameLog.log("Bug report from $where")
        BugReport.send(this, where) {
            val state = game?.let { sessions.liveState(it) }
            // Taken after the screenshot, so the report shows the game as it was.
            state?.let { if (it.hasProgress && !it.isGameOver) it.paused = true }
            buildString {
                appendLine("== $where ==")
                if (state != null) {
                    appendLine("In progress: ${state.hasProgress}, game over: ${state.isGameOver}")
                    appendLine("Save (restores this exact moment):")
                    appendLine(state.saveToString())
                }
                appendLine()
                appendLine("== Best scores ==")
                appendLine(BugReport.prefsDump(this@MainActivity, "high_scores"))
                if (game == Game.HILL_RIDER) {
                    appendLine()
                    appendLine("== Hill Rider garage (cars, parts, coins) ==")
                    appendLine(BugReport.prefsDump(this@MainActivity, "hill_rider_garage"))
                }
                appendLine()
                append(BugReport.commonDetails(this@MainActivity))
            }
        }
    }

    override fun onStart() {
        super.onStart()
        stats.resume()
        playGames.resume()
    }

    override fun onStop() {
        super.onStop()
        stats.pause()
        sessions.pauseAndSaveAll()
        if (onMenu == false) progress.markPlayed()
        playGames.update()
    }
}
