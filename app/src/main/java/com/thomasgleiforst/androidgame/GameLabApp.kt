package com.thomasgleiforst.androidgame

import android.app.Application
import com.thomasgleiforst.androidgame.common.PrefsStore
import com.thomasgleiforst.androidgame.home.HomePopups
import com.thomasgleiforst.androidgame.play.PlayGamesLink

class GameLabApp : Application() {
    /** Lives as long as the app does, so there's one pop-up per start and not one per screen opened. */
    val homePopups by lazy { HomePopups(PrefsStore(this, HomePopups.PREFS)) }

    override fun onCreate() {
        super.onCreate()
        PlayGamesLink.startIfOptedIn(this)
    }
}
