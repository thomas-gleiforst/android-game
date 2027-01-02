package com.thomasgleiforst.androidgame

import com.thomasgleiforst.androidgame.common.KeyValueStore
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MenuTest {
    private val today = LocalDate.of(2026, 12, 31)

    @Test fun `every game is in exactly one fixed category, next to its other version`() {
        val fixed = Category.entries.filterNot { it.dynamic }
        val shown = fixed.flatMap { it.games(today) { false } }
        assertEquals(Game.entries.toSet(), shown.toSet())
        assertEquals(Game.entries.size, shown.size)
        for (category in fixed) assertTrue(category.title, category.games(today) { false }.isNotEmpty())
        for (game in Game.entries) game.twin?.let {
            assertEquals(game, it.twin)
            assertEquals(game.category, it.category)
            assertEquals(1, kotlin.math.abs(game.ordinal - it.ordinal))
        }
    }

    @Test fun `games are new for two weeks, newest first`() {
        val new = Category.NEW.games(today) { false }
        assertTrue(new.containsAll(listOf(Game.RICOCHET, Game.SNUG)))
        assertEquals(new.sortedByDescending { it.added }, new)
        assertFalse(Game.HILL_RIDER in new)
        assertTrue(Game.SNUG.isNew(Game.SNUG.added.plusDays(13)))
        assertFalse(Game.SNUG.isNew(Game.SNUG.added.plusDays(14)))
        assertTrue(Category.NEW.games(today.plusYears(1)) { false }.isEmpty())
    }

    @Test fun `in progress lists games with a run`() {
        assertEquals(listOf(Game.LUMEN_ZEN), Category.IN_PROGRESS.games(today) { it == Game.LUMEN_ZEN })
    }

    @Test fun `score keys belong to the right game`() {
        assertEquals(Game.OVERFLOW_ZEN, Game.ofScore("OVERFLOW_ZEN"))
        assertEquals(Game.WORD_VAULT_TIMED, Game.ofScore("WORD_VAULT_TIMED"))
        assertEquals(Game.BOOMTOWN, Game.ofScore("BOOMTOWN_10"))
        assertEquals(null, Game.ofScore("NOPE"))
    }

    @Test fun `play stats count time in the foreground only`() {
        val values = mutableMapOf<String, Int>()
        var now = 0L
        val stats = PlayStats(object : KeyValueStore {
            override fun getInt(key: String, default: Int) = values[key] ?: default
            override fun putInt(key: String, value: Int) { values[key] = value }
        }) { now }
        assertEquals(null, stats.lastPlayed())
        assertEquals(null, stats.mostPlayed())
        stats.resume() // The app starts on the menu.

        stats.start(Game.SNUG); now += 60_000
        stats.pause(); now += 500_000
        stats.resume(); now += 60_000
        stats.leave(); now += 500_000
        stats.start(Game.DODGE); now += 5_000
        stats.leave()

        assertEquals(120, stats.seconds(Game.SNUG))
        assertEquals(5, stats.seconds(Game.DODGE))
        assertEquals(Game.DODGE, stats.lastPlayed())
        assertEquals(Game.SNUG, stats.mostPlayed())
    }

    @Test fun `play time reads naturally`() {
        assertEquals("under a minute", PlayStats.timeText(59))
        assertEquals("12 min", PlayStats.timeText(725))
        assertEquals("1 h", PlayStats.timeText(3600))
        assertEquals("2 h 5 min", PlayStats.timeText(7500))
    }
}
