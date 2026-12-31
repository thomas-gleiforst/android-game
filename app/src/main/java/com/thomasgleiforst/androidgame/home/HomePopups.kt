package com.thomasgleiforst.androidgame.home

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.thomasgleiforst.androidgame.common.KeyValueStore

sealed interface HomePopup {
    /** Everything new since this player last looked, newest first. */
    data class WhatsNew(val items: List<NewsItem>) : HomePopup

    /** Suggests turning on cloud save and leaderboards. */
    data object PlayGames : HomePopup
}

/**
 * Picks the pop-up for the home page, at most one each time the app is started. What's new goes
 * first, and Google Play then waits for another day. Keep one of these for as long as the app
 * runs, so that turning the screen or coming back from a game doesn't bring up a second one.
 */
class HomePopups(private val store: KeyValueStore, private val releases: List<Release> = ReleaseNotes.all) {
    var showing by mutableStateOf<HomePopup?>(null)
        private set
    private var decided = false

    /**
     * Call whenever the home page shows. [updated] is false for a new install, where nothing is
     * news yet. [offerPlay] is whether Google Play could be turned on, isn't yet, and there are
     * scores to put on it.
     */
    fun onHome(updated: Boolean, offerPlay: Boolean, nowHours: Int) {
        if (decided) return
        decided = true
        val starts = store.getInt(STARTS, 0) + 1
        store.putInt(STARTS, starts)

        val latest = releases.maxOfOrNull { it.id } ?: 0
        val seen = store.getInt(NEWS_SEEN, if (updated) 0 else latest)
        val news = releases.filter { it.id > seen }.sortedByDescending { it.id }.flatMap { it.items }
        if (news.isNotEmpty()) {
            showing = HomePopup.WhatsNew(news)
            holdPlay(nowHours + AFTER_NEWS_HOURS)
            return
        }
        store.putInt(NEWS_SEEN, latest)

        if (offerPlay && starts >= FIRST_ASK_START && store.getInt(PLAY_NEVER, 0) == 0 && nowHours >= store.getInt(PLAY_NOT_BEFORE, 0)) {
            showing = HomePopup.PlayGames
            // Counts as "later" from the start, in case the app is closed without an answer.
            holdPlay(nowHours + REMIND_HOURS)
        }
    }

    /** Closes the pop-up. For Google Play that means "remind me later". */
    fun close() {
        // Only now, so news isn't lost if the app is closed before it's read.
        if (showing is HomePopup.WhatsNew) store.putInt(NEWS_SEEN, releases.maxOf { it.id })
        showing = null
    }

    fun neverAskAboutPlay() {
        store.putInt(PLAY_NEVER, 1)
        close()
    }

    /** Shows one without the usual rules, for the dev tools. */
    fun preview(popup: HomePopup) {
        showing = popup
    }

    private fun holdPlay(untilHours: Int) =
        store.putInt(PLAY_NOT_BEFORE, maxOf(untilHours, store.getInt(PLAY_NOT_BEFORE, 0)))

    companion object {
        const val PREFS = "home_popups"

        /** The Google Play pop-up waits until the app has been started this many times. */
        const val FIRST_ASK_START = 3
        const val REMIND_HOURS = 7 * 24
        const val AFTER_NEWS_HOURS = 24

        private const val NEWS_SEEN = "news_seen"
        private const val STARTS = "starts"
        private const val PLAY_NEVER = "play_never"
        private const val PLAY_NOT_BEFORE = "play_not_before"
    }
}
