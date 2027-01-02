package com.thomasgleiforst.androidgame

import android.content.Context
import com.thomasgleiforst.androidgame.alchemy.AlchemyState
import com.thomasgleiforst.androidgame.alchemy.WordGraph
import com.thomasgleiforst.androidgame.boomtown.BoomtownState
import com.thomasgleiforst.androidgame.cascade.CascadeState
import com.thomasgleiforst.androidgame.common.GameLog
import com.thomasgleiforst.androidgame.common.SavableGame
import com.thomasgleiforst.androidgame.dodge.DodgeState
import com.thomasgleiforst.androidgame.hillrider.HillRiderState
import com.thomasgleiforst.androidgame.lucky21.Lucky21State
import com.thomasgleiforst.androidgame.lumen.LumenState
import com.thomasgleiforst.androidgame.merge.MergeBoard
import com.thomasgleiforst.androidgame.overflow.OverflowState
import com.thomasgleiforst.androidgame.play.SplitModes
import com.thomasgleiforst.androidgame.ricochet.RicochetState
import com.thomasgleiforst.androidgame.snug.SnugState
import com.thomasgleiforst.androidgame.tollbridge.TollBridgeState
import com.thomasgleiforst.androidgame.towers.TowersState
import com.thomasgleiforst.androidgame.wordvault.WordBank
import com.thomasgleiforst.androidgame.wordvault.WordVaultState
import kotlin.random.Random

/**
 * Holds each game's state for the life of the activity, so going to the menu and back
 * resumes where you left off, and writes it to the device so it also survives the app
 * being closed. Finished games aren't saved; reopening one starts fresh.
 */
class GameSessions(private val context: Context) {
    private val prefs = context.getSharedPreferences("saved_games", Context.MODE_PRIVATE)
    private val live = mutableMapOf<Game, SavableGame>()

    init {
        // Zen runs from before Zen versions were their own games.
        val old = SplitModes.MOVED.flatMap { listOf(it.key, it.value) }
            .mapNotNull { key -> prefs.getString(key, null)?.let { key to it } }.toMap()
        val fixed = SplitModes.fix(old)
        if (fixed != old) {
            val editor = prefs.edit()
            (old.keys - fixed.keys).forEach(editor::remove)
            fixed.forEach { (key, run) -> editor.putString(key, run) }
            editor.apply()
        }
    }

    val hillRider get() = get(Game.HILL_RIDER) as HillRiderState
    val merge get() = get(Game.DROP_MERGE) as MergeBoard
    val towers get() = get(Game.TINY_TOWERS) as TowersState
    val dodge get() = get(Game.DODGE) as DodgeState
    val cascade get() = get(Game.CASCADE) as CascadeState
    val overflow get() = get(Game.OVERFLOW) as OverflowState
    val overflowZen get() = get(Game.OVERFLOW_ZEN) as OverflowState
    val lumen get() = get(Game.LUMEN) as LumenState
    val lumenZen get() = get(Game.LUMEN_ZEN) as LumenState
    val ricochet get() = get(Game.RICOCHET) as RicochetState
    val boomtown get() = get(Game.BOOMTOWN) as BoomtownState
    val lucky21 get() = get(Game.LUCKY_21) as Lucky21State
    val wordVaultTimed get() = get(Game.WORD_VAULT_TIMED) as WordVaultState
    val wordVaultZen get() = get(Game.WORD_VAULT) as WordVaultState
    val alchemy get() = get(Game.WORD_ALCHEMY) as AlchemyState
    val snug get() = get(Game.SNUG) as SnugState
    val tollBridge get() = get(Game.TOLL_BRIDGE) as TollBridgeState

    /** Word lists bundled in the app, read the first time a word game opens. */
    private fun readWords(name: String) = context.assets.open("words/$name").bufferedReader().use { it.readText() }
    private val words by lazy { WordBank.load(::readWords) }
    private val wordGraph by lazy { WordGraph.fromText(common = readWords("answers.txt"), valid = readWords("valid.txt")) }

    private fun get(game: Game): SavableGame = live.getOrPut(game) {
        var state = create(game)
        prefs.getString(game.name, null)?.let {
            if (state.loadFromString(it)) GameLog.log("Resumed saved ${game.title}")
            else {
                GameLog.log("Couldn't read the ${game.title} save, started fresh. Save was: $it")
                state = create(game) // The save may have got as far as switching its mode.
            }
        }
        if (state.hasProgress) state.paused = true
        state
    }

    private fun create(game: Game): SavableGame = when (game) {
        Game.HILL_RIDER -> HillRiderState()
        Game.DROP_MERGE -> MergeBoard(random = freshRandom())
        Game.TINY_TOWERS -> TowersState(freshRandom())
        Game.DODGE -> DodgeState(freshRandom())
        Game.CASCADE -> CascadeState(freshRandom())
        Game.OVERFLOW -> OverflowState(freshRandom())
        Game.OVERFLOW_ZEN -> OverflowState(freshRandom()).apply { zen = true }
        Game.LUMEN -> LumenState(freshRandom())
        Game.LUMEN_ZEN -> LumenState(freshRandom()).apply { zen = true }
        Game.RICOCHET -> RicochetState(freshRandom())
        Game.BOOMTOWN -> BoomtownState(freshRandom())
        Game.LUCKY_21 -> Lucky21State(freshRandom())
        Game.WORD_VAULT_TIMED -> WordVaultState(words, freshRandom()).apply { timed = true }
        Game.WORD_VAULT -> WordVaultState(words, freshRandom()).apply { timed = false }
        Game.WORD_ALCHEMY -> AlchemyState(wordGraph, freshRandom())
        Game.SNUG -> SnugState(freshRandom())
        Game.TOLL_BRIDGE -> TollBridgeState(freshRandom())
    }

    /**
     * A random source seeded from the clock. Kotlin's Random.Default on Android can hand every
     * app launch the same sequence (its seed is set once in the shared system process), which
     * made Boomtown open with the same dice rolls every time.
     */
    private fun freshRandom() = Random(System.nanoTime() xor (System.currentTimeMillis() shl 20))

    /** The live state of [game], or null if it hasn't been opened since the app started. */
    fun liveState(game: Game): SavableGame? = live[game]

    /** Pauses [game] while its tutorial covers it, even if nothing has happened in it yet. */
    fun holdForTutorial(game: Game) {
        get(game).paused = true
    }

    /** The tutorial closed: a run in progress waits for a tap to resume, a new game just starts. */
    fun releaseFromTutorial(game: Game) {
        val state = live[game] ?: return
        state.paused = state.hasProgress && !state.isGameOver
    }

    /** Whether the menu should offer to resume [game]. */
    fun inProgress(game: Game): Boolean {
        live[game]?.let { return it.offerResume }
        // Only a game with a save can be resumed; load it to ask.
        return prefs.contains(game.name) && get(game).offerResume
    }

    /** Called when leaving a game for the menu. */
    fun leave(game: Game) {
        val state = live[game] ?: return
        GameLog.log("Left ${game.title}" + if (state.isGameOver) " (game over)" else "")
        if (state.isGameOver) {
            // Forget the finished game so the next visit starts from a fresh state. The old
            // screen's game loop can still tick once before it's torn down, and a reset game
            // that starts by itself (Dodge) would pick up progress and show as resumable.
            live.remove(game)
            prefs.edit().remove(game.name).apply()
            return
        }
        if (state.hasProgress) state.paused = true
        save(game, state)
    }

    /** Throws away [game]'s run in progress, so it starts fresh. For testing in debug builds. */
    fun discard(game: Game) {
        live.remove(game)
        prefs.edit().remove(game.name).apply()
    }

    /** Forgets loaded games whose saved run was replaced by one from the cloud. */
    fun reload(names: Set<String>) {
        live.keys.removeAll { it.name in names }
    }

    /** Called when the app goes to the background. */
    fun pauseAndSaveAll() {
        live.forEach { (game, state) ->
            if (state.hasProgress && !state.isGameOver) state.paused = true
            save(game, state)
        }
    }

    private fun save(game: Game, state: SavableGame) {
        val editor = prefs.edit()
        if (state.hasProgress && !state.isGameOver) editor.putString(game.name, state.saveToString())
        else editor.remove(game.name)
        editor.apply()
    }
}
