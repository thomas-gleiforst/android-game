package com.thomasgleiforst.androidgame.play

import com.thomasgleiforst.androidgame.Game
import com.thomasgleiforst.androidgame.lumen.LumenState
import com.thomasgleiforst.androidgame.overflow.OverflowState
import com.thomasgleiforst.androidgame.wordvault.WordBank
import com.thomasgleiforst.androidgame.wordvault.WordVaultState
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Test

class SplitModesTest {
    private fun overflow(zen: Boolean) = OverflowState(Random(1)).also { it.zen = zen }.saveToString()
    private fun lumen(zen: Boolean) = LumenState(Random(1)).also { it.zen = zen; it.skip() }.saveToString()
    private fun vault(timed: Boolean) =
        WordVaultState(WordBank(listOf("apple"), emptyList()), Random(1)).also { it.timed = timed; it.type('a') }.saveToString()

    @Test fun `runs move to the version they were played in`() {
        val zen = mapOf("OVERFLOW" to overflow(true), "LUMEN" to lumen(true), "WORD_VAULT" to vault(false), "DODGE" to "x")
        assertEquals(
            mapOf("OVERFLOW_ZEN" to zen["OVERFLOW"], "LUMEN_ZEN" to zen["LUMEN"], "WORD_VAULT" to zen["WORD_VAULT"], "DODGE" to "x"),
            SplitModes.fix(zen),
        )
        val regular = mapOf("OVERFLOW" to overflow(false), "LUMEN" to lumen(false), "WORD_VAULT" to vault(true))
        assertEquals(
            mapOf("OVERFLOW" to regular["OVERFLOW"], "LUMEN" to regular["LUMEN"], "WORD_VAULT_TIMED" to regular["WORD_VAULT"]),
            SplitModes.fix(regular),
        )
    }

    @Test fun `runs that are in place or unreadable stay`() {
        val runs = mapOf("OVERFLOW" to overflow(false), "OVERFLOW_ZEN" to overflow(true), "LUMEN" to "junk")
        assertEquals(runs, SplitModes.fix(runs))
    }

    @Test fun `an older cloud save or file is sorted out as it's read`() {
        val old = CloudSave(1, 5, emptyMap(), mapOf("OVERFLOW" to overflow(true)))
        assertEquals(setOf("OVERFLOW_ZEN"), CloudSave.decode(old.encode())!!.runs.keys)
    }

    @Test fun `the names are games`() {
        for ((a, b) in SplitModes.MOVED) assertEquals(Game.valueOf(b), Game.valueOf(a).twin)
    }
}
