package com.thomasgleiforst.androidgame.common

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class ScoreTextTest {
    private val us = Locale.US
    private val overflow = ScoreEntry("Overflow", 4210, "pts", 0, listOf("Zen: 900 pts"))
    private val dodge = ScoreEntry("Dodge", 0, "s", 0)
    private val towers = ScoreEntry("Tiny Towers", 23, "waves", 0)

    @Test
    fun oneGameWithDetails() {
        assertEquals(
            "My best in Game Lab's Overflow: 4,210 pts\nZen: 900 pts",
            ScoreText.forGame(overflow, us),
        )
    }

    @Test
    fun oneGameNotPlayed() {
        assertEquals(
            "I haven't set a best in Game Lab's Dodge yet. Your turn first?",
            ScoreText.forGame(dodge, us),
        )
    }

    @Test
    fun overallListsPlayedThenUntried() {
        assertEquals(
            "My Game Lab best scores\n" +
                "\nOverflow: 4,210 pts\n  Zen: 900 pts" +
                "\nTiny Towers: 23 waves" +
                "\n\nNot tried yet: Dodge",
            ScoreText.overall(listOf(overflow, dodge, towers), us),
        )
    }

    @Test
    fun overallWithNothingPlayed() {
        assertEquals("My Game Lab best scores\n\nNothing yet. Time to play!", ScoreText.overall(listOf(dodge), us))
    }
}
