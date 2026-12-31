package com.thomasgleiforst.androidgame.home

import com.thomasgleiforst.androidgame.common.KeyValueStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HomePopupsTest {

    private val store = object : KeyValueStore {
        val map = mutableMapOf<String, Int>()
        override fun getInt(key: String, default: Int) = map[key] ?: default
        override fun putInt(key: String, value: Int) { map[key] = value }
    }
    private var now = 500_000

    private fun release(id: Int) = Release(id, listOf(NewsItem("Update $id", "")))
    private fun news(vararg ids: Int) = HomePopup.WhatsNew(ids.map { NewsItem("Update $it", "") })

    /** Starts the app and opens the home page. */
    private fun start(releases: Int = 1, updated: Boolean = true, offerPlay: Boolean = true) =
        HomePopups(store, (releases downTo 1).map(::release)).also { it.onHome(updated, offerPlay, now) }

    /** Starts as a player who has seen the news and is due to be asked about Google Play. */
    private fun startUntilAsked(): HomePopups {
        repeat(HomePopups.FIRST_ASK_START - 1) { assertNull(start(updated = false).showing) }
        return start().also { assertEquals(HomePopup.PlayGames, it.showing) }
    }

    @Test
    fun newsShowsOnce() {
        val first = start(offerPlay = false)
        assertEquals(news(1), first.showing)
        first.close()
        assertNull(first.showing)
        assertNull(start(offerPlay = false).showing)
    }

    @Test
    fun newsComesBackIfTheAppClosedBeforeItWasRead() {
        start()
        assertEquals(news(1), start().showing)
    }

    @Test
    fun skippedUpdatesAreCombined() {
        start(releases = 1).close()
        assertEquals(news(3, 2), start(releases = 3).showing)
    }

    @Test
    fun aNewInstallSeesOnlyLaterNews() {
        assertNull(start(releases = 2, updated = false).showing)
        assertNull(start(releases = 2, updated = true).showing)
        assertEquals(news(3), start(releases = 3).showing)
    }

    @Test
    fun onlyOnePopupPerStartAndNewsGoesFirst() {
        startUntilAsked().close()
        now += HomePopups.REMIND_HOURS
        // Both are due: only the news shows, however often the home page opens.
        val popups = start(releases = 2)
        assertEquals(news(2), popups.showing)
        popups.close()
        popups.onHome(updated = true, offerPlay = true, nowHours = now)
        assertNull(popups.showing)
        // Android may close and reopen the app in the background, so a new start isn't enough.
        assertNull(start(releases = 2).showing)
        now += HomePopups.AFTER_NEWS_HOURS
        assertEquals(HomePopup.PlayGames, start(releases = 2).showing)
    }

    @Test
    fun remindMeLaterWaitsAWeek() {
        startUntilAsked().close()
        now += HomePopups.REMIND_HOURS - 1
        assertNull(start().showing)
        now += 1
        assertEquals(HomePopup.PlayGames, start().showing)
        // Closing the app without answering counts as later too.
        assertNull(start().showing)
    }

    @Test
    fun neverMeansNeverButNewsStillShows() {
        startUntilAsked().neverAskAboutPlay()
        now += HomePopups.REMIND_HOURS * 100
        assertNull(start().showing)
        assertEquals(news(2), start(releases = 2).showing)
    }

    @Test
    fun googlePlayIsNotOfferedWhenLinkedOrMissing() {
        repeat(HomePopups.FIRST_ASK_START + 2) { assertNull(start(updated = false, offerPlay = false).showing) }
    }

    @Test
    fun releaseNotesAreNewestFirstAndFilledIn() {
        val ids = ReleaseNotes.all.map { it.id }
        assertEquals((ids.size downTo 1).toList(), ids)
        assertTrue(ReleaseNotes.all.all { r -> r.items.isNotEmpty() && r.items.all { it.title.isNotBlank() && it.text.isNotBlank() } })
    }
}
