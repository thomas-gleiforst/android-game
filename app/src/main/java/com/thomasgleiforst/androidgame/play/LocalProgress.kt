package com.thomasgleiforst.androidgame.play

import android.content.Context
import com.thomasgleiforst.androidgame.BuildConfig

/** Reads and writes this device's progress as a [CloudSave], and remembers the last ones synced. */
class LocalProgress(private val context: Context) {
    private val own = prefs(PREFS)
    private val stores = mapOf(
        "scores" to prefs("high_scores"),
        "garage" to prefs("hill_rider_garage"),
        "tutorials" to prefs("tutorials"),
    )
    private val savedGames = prefs("saved_games")

    private fun prefs(name: String) = context.getSharedPreferences(name, Context.MODE_PRIVATE)

    /** Notes that someone just played here. Kept on the device, whether or not cloud save is on. */
    fun markPlayed() = own.edit().putLong(PLAYED_AT, System.currentTimeMillis()).apply()

    fun collect(): CloudSave {
        val ints = mutableMapOf<String, Int>()
        for ((name, prefs) in stores) for ((key, value) in prefs.all) if (value is Int) ints["$name/$key"] = value
        val runs = mutableMapOf<String, String>()
        for ((key, value) in savedGames.all) if (value is String) runs[key] = value
        return CloudSave(BuildConfig.VERSION_CODE, own.getLong(PLAYED_AT, 0), ints, runs)
    }

    /** Makes this device match [save]. Returns the names of the games whose unfinished run changed. */
    fun apply(save: CloudSave): Set<String> {
        val now = collect()
        for ((name, prefs) in stores) {
            val editor = prefs.edit()
            for ((key, value) in save.ints) {
                if (key.startsWith("$name/") && now.ints[key] != value) editor.putInt(key.removePrefix("$name/"), value)
            }
            editor.apply()
        }
        val changed = (now.runs.keys + save.runs.keys).filterTo(mutableSetOf()) { now.runs[it] != save.runs[it] }
        val editor = savedGames.edit()
        for (game in changed) save.runs[game]?.let { editor.putString(game, it) } ?: editor.remove(game)
        editor.apply()
        return changed
    }

    /** The cloud save this device's progress was last combined with. */
    var synced: CloudSave?
        get() = read(SYNCED)
        set(value) = write(SYNCED, value)

    /** An upload that was started. The app can be closed before hearing whether it worked. */
    var uploading: CloudSave?
        get() = read(UPLOADING)
        set(value) = write(UPLOADING, value)

    private fun read(key: String) = own.getString(key, null)?.let(CloudSave::decode)
    private fun write(key: String, save: CloudSave?) = own.edit().putString(key, save?.encode()).apply()

    companion object {
        /** Left out of Android's backup (res/xml/backup_rules.xml), so a new device starts opted out. */
        const val PREFS = "play_games"
        private const val PLAYED_AT = "played_at"
        private const val SYNCED = "synced"
        private const val UPLOADING = "uploading"
    }
}
