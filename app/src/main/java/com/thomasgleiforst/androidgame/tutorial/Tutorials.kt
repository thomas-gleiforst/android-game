package com.thomasgleiforst.androidgame.tutorial

import com.thomasgleiforst.androidgame.Game
import com.thomasgleiforst.androidgame.common.KeyValueStore

/** Every game's tutorial. The `when` has no `else`, so a new game needs one to compile. */
object Tutorials {
    fun of(game: Game): List<TutorialStep> = when (game) {
        Game.HILL_RIDER -> hillRiderTutorial
        Game.DROP_MERGE -> mergeTutorial
        Game.TINY_TOWERS -> towersTutorial
        Game.CASCADE -> cascadeTutorial
        Game.OVERFLOW -> overflowTutorial
        Game.OVERFLOW_ZEN -> overflowZenTutorial
        Game.LUMEN -> lumenTutorial
        Game.LUMEN_ZEN -> lumenZenTutorial
        Game.RICOCHET -> ricochetTutorial
        Game.BOOMTOWN -> boomtownTutorial
        Game.LUCKY_21 -> lucky21Tutorial
        Game.WORD_VAULT_TIMED -> wordVaultTutorial
        Game.WORD_VAULT -> wordVaultZenTutorial
        Game.WORD_ALCHEMY -> alchemyTutorial
        Game.SNUG -> snugTutorial
        Game.TOLL_BRIDGE -> tollBridgeTutorial
        Game.DODGE -> dodgeTutorial
    }
}

/** Remembers which tutorials have been shown, so each opens by itself only once. */
class TutorialsSeen(private val store: KeyValueStore) {
    fun seen(game: Game) = store.getInt(game.name, 0) == 1
    fun markSeen(game: Game) = store.putInt(game.name, 1)

    /**
     * Whether to open [game]'s tutorial by itself: never for someone who has already played it, or
     * who knows it from its other version.
     */
    fun shouldOffer(game: Game, best: Int, inProgress: Boolean) =
        !seen(game) && game.twin?.let(::seen) != true && best <= 0 && !inProgress
}
