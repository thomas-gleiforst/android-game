package com.thomasgleiforst.androidgame

import android.app.Application
import com.thomasgleiforst.androidgame.play.PlayGamesLink

class GameLabApp : Application() {
    override fun onCreate() {
        super.onCreate()
        PlayGamesLink.startIfOptedIn(this)
    }
}
