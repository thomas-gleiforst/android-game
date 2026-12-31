package com.thomasgleiforst.androidgame.play

import com.thomasgleiforst.androidgame.Game
import com.thomasgleiforst.androidgame.boomtown.BoomtownState
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LeaderboardsTest {
    @Test fun `every game has a leaderboard, and the list for Google Play matches`() {
        val boomtown = BoomtownState.ROUND_CHOICES.filter { it > 0 }.map(BoomtownState::bestKey)
        val expected = Game.entries.filter { it != Game.BOOMTOWN }.map { it.name } + boomtown
        assertEquals(expected.toSet(), Leaderboards.ids.keys)

        val json = File("../docs/play-store/leaderboards.json").readText()
        val keys = Regex("\"key\": \"(\\w+)\"").findAll(json).map { it.groupValues[1] }.toList()
        assertEquals(Leaderboards.ids.keys.toList(), keys)
    }

    @Test fun `games with several leaderboards open the list`() {
        assertEquals(Leaderboards.ids["DODGE"], Leaderboards.idFor(Game.DODGE))
        assertEquals(Leaderboards.ids["OVERFLOW"], Leaderboards.idFor(Game.OVERFLOW))
        assertEquals(Leaderboards.ids["WORD_VAULT"], Leaderboards.idFor(Game.WORD_VAULT))
        assertEquals(Leaderboards.ids["WORD_VAULT_TIMED"], Leaderboards.idFor(Game.WORD_VAULT_TIMED))
        assertEquals(null, Leaderboards.idFor(Game.BOOMTOWN))
    }

    @Test fun `no two leaderboards share an ID`() {
        assertTrue(Leaderboards.live.values.toSet().size == Leaderboards.live.size)
    }
}
