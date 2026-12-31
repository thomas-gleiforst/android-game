package com.thomasgleiforst.androidgame.play

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.android.gms.games.PlayGames
import com.google.android.gms.games.PlayGamesSdk
import com.google.android.gms.games.SnapshotsClient
import com.google.android.gms.games.snapshot.Snapshot
import com.google.android.gms.games.snapshot.SnapshotMetadataChange
import com.google.android.gms.tasks.Task
import com.thomasgleiforst.androidgame.BuildConfig
import com.thomasgleiforst.androidgame.Game
import com.thomasgleiforst.androidgame.R
import com.thomasgleiforst.androidgame.common.GameLog
import com.thomasgleiforst.androidgame.common.HighScores
import java.text.DateFormat
import java.util.Date
import java.util.UUID

/**
 * Cloud save and leaderboards through Google Play Games. Both are off until the player turns
 * them on, and Google's SDK signs in as soon as it's started, so it isn't started before then.
 * Everything here runs on the main thread, which keeps a sync from overlapping with play.
 */
class PlayGamesLink(
    private val activity: Activity,
    private val progress: LocalProgress,
    private val scores: HighScores,
    /** True while the main menu is showing: the only time downloaded progress may be put in place. */
    private val onMenu: () -> Boolean,
    /** Called before reading saved games, and with the games whose unfinished run was replaced. */
    private val saveGames: () -> Unit,
    private val runsReplaced: (Set<String>) -> Unit,
) {
    private val prefs = activity.getSharedPreferences(LocalProgress.PREFS, Context.MODE_PRIVATE)

    var cloudOn by mutableStateOf(prefs.getBoolean(CLOUD, false))
        private set
    var boardsOn by mutableStateOf(prefs.getBoolean(BOARDS, false))
        private set

    /** What's going on, for the settings screen. */
    var status by mutableStateOf("")
        private set
    var busy by mutableStateOf(false)
        private set

    /** Goes up when downloaded progress was put in place, so the menu can redraw. */
    var refreshed by mutableIntStateOf(0)
        private set

    private var signedIn = false
    private var syncing = false
    private var syncAgain = false
    private val submitted = mutableMapOf<String, Int>()

    /** Signs in again if something is turned on. Call when the app comes to the front. */
    fun resume() {
        if (!available(activity)) return
        afterRestart?.let {
            afterRestart = null
            when (it) {
                CLOUD -> turnOnCloud()
                BOARDS -> turnOnBoards()
                else -> deleteCloudSave()
            }
            return
        }
        if (!(cloudOn || boardsOn)) return
        if (signedIn) update() else signIn(ask = false) { if (it) update() else status = SIGNED_OUT }
    }

    /** Sends new bests and progress, for whichever of the two is on. */
    fun update() {
        submitBests()
        sync()
    }

    fun turnOnCloud() = turnOn(CLOUD) {
        cloudOn = true
        sync()
    }

    fun turnOnBoards() = turnOn(BOARDS) {
        boardsOn = true
        submitBests()
    }

    fun turnOffCloud() {
        cloudOn = false
        prefs.edit().putBoolean(CLOUD, false).apply()
        status = "Cloud save is off. The copy in the cloud stays until you delete it."
    }

    fun turnOffBoards() {
        boardsOn = false
        prefs.edit().putBoolean(BOARDS, false).apply()
        status = "Leaderboards are off. Scores already posted can be deleted in your Play Games profile."
    }

    private fun turnOn(what: String, then: () -> Unit) {
        if (restartedFor(what)) return
        busy = true
        status = "Connecting to Google Play Games..."
        signIn(ask = true) { ok ->
            busy = false
            if (ok) {
                prefs.edit().putBoolean(what, true).apply()
                status = "Connected."
                then()
            } else {
                status = "Couldn't sign in to Google Play Games, so this is still off."
            }
        }
    }

    /**
     * Google's SDK only learns which screen is showing when one opens, and without that it fails
     * instead of showing its sign-in. So the first time it's started, this opens our screen again
     * and [resume] carries on with [what]. Returns true if it did.
     */
    private fun restartedFor(what: String): Boolean {
        if (started) return false
        busy = true
        status = "Connecting to Google Play Games..."
        try {
            startSdk(activity)
        } catch (e: Exception) {
            GameLog.log("Play Games didn't start: $e")
            busy = false
            status = "Couldn't start Google Play Games on this device."
            return true
        }
        afterRestart = what
        activity.recreate()
        return true
    }

    /** Starts Google's SDK if needed and signs in. With [ask], Google may show its sign-in screens. */
    private fun signIn(ask: Boolean, done: (Boolean) -> Unit) {
        fun finish(ok: Boolean) {
            signedIn = ok
            GameLog.log("Play Games: " + if (ok) "signed in" else "not signed in")
            done(ok)
        }
        try {
            startSdk(activity)
            if (ask) {
                SignInLog.logGoogleApps(activity)
                SignInLog.logSigningKeys(activity)
            }
            val client = PlayGames.getGamesSignInClient(activity)
            client.isAuthenticated().addOnCompleteListener { first ->
                first.exception?.let { GameLog.log("Play Games sign-in check error: $it") }
                if (first.isSuccessful && first.result.isAuthenticated) finish(true)
                else if (!ask) finish(false)
                else client.signIn().addOnCompleteListener { second ->
                    second.exception?.let { GameLog.log("Play Games sign-in error: $it") }
                    finish(second.isSuccessful && second.result.isAuthenticated)
                }
            }
        } catch (e: Exception) {
            GameLog.log("Play Games didn't start: $e")
            finish(false)
        }
    }

    // ---- Leaderboards ----

    /** Posts each best once per app start and again when it's beaten. Google keeps the highest. */
    private fun submitBests() {
        if (!boardsOn || !signedIn) return
        val client = PlayGames.getLeaderboardsClient(activity)
        for ((key, id) in Leaderboards.live) {
            val best = scores.best(key)
            if (best > 0 && submitted[key] != best) {
                client.submitScore(id, best.toLong())
                submitted[key] = best
            }
        }
    }

    /** Opens [game]'s leaderboard, or the list of all of them. */
    fun showLeaderboard(game: Game? = null) {
        if (!signedIn) {
            signIn(ask = true) { if (it) { update(); showLeaderboard(game) } else toast("Couldn't sign in to Google Play Games.") }
            return
        }
        submitBests()
        val client = PlayGames.getLeaderboardsClient(activity)
        val id = game?.let(Leaderboards::idFor)
        val intent = if (id != null) client.getLeaderboardIntent(id) else client.allLeaderboardsIntent
        intent.addOnCompleteListener { task -> open(task) }
    }

    private fun open(task: Task<Intent>) {
        if (activity.isDestroyed) return
        try {
            // Google needs "for result" to see which app is asking, though there is no result.
            @Suppress("DEPRECATION")
            activity.startActivityForResult(task.result, REQUEST)
        } catch (e: Exception) {
            GameLog.log("Leaderboards didn't open: $e")
            toast("Couldn't open the leaderboards. Are you online?")
        }
    }

    private fun toast(text: String) = Toast.makeText(activity, text, Toast.LENGTH_LONG).show()

    // ---- Cloud save ----

    /** Combines this device's progress with the cloud's, both ways. */
    private fun sync() {
        if (!cloudOn || !signedIn) return
        if (syncing) {
            syncAgain = true
            return
        }
        syncing = true
        val client = PlayGames.getSnapshotsClient(activity)
        opened(client, client.open(NAME, true, SnapshotsClient.RESOLUTION_POLICY_MANUAL), CONFLICT_TRIES)
    }

    private fun finished(message: String) {
        syncing = false
        if (cloudOn) status = message
        GameLog.log("Cloud save: $message")
        if (syncAgain) {
            syncAgain = false
            sync()
        }
    }

    private fun opened(client: SnapshotsClient, task: Task<SnapshotsClient.DataOrConflict<Snapshot>>, tries: Int) {
        task.addOnCompleteListener {
            try {
                val result = it.result
                // Google throws if you ask for the conflict when there isn't one.
                val conflict = if (result.isConflict) result.conflict else null
                if (conflict == null) {
                    combine(client, checkNotNull(result.data))
                } else if (tries == 0) {
                    GameLog.log("Cloud save error: conflicts kept coming back")
                    finished(FAILED)
                } else {
                    // Two devices saved without seeing each other, usually while offline.
                    val one = read(conflict.snapshot)
                    val other = read(conflict.conflictingSnapshot)
                    val both = if (one == null || other == null) one ?: other else CloudSave.merge(null, one, other, newId())
                    if (both == null) {
                        client.resolveConflict(conflict.conflictId, conflict.snapshot)
                    } else {
                        val contents = conflict.resolutionSnapshotContents
                        check(contents.writeBytes(both.encode().toByteArray())) { "not written" }
                        client.resolveConflict(conflict.conflictId, conflict.snapshot.metadata.snapshotId, describe(both), contents)
                    }.let { next -> opened(client, next, tries - 1) }
                }
            } catch (e: Unreadable) {
                finished(NEWER_APP)
            } catch (e: Exception) {
                GameLog.log("Cloud save error: $e")
                finished(FAILED)
            }
        }
    }

    /** The save in [snapshot], or null if it's new and empty. */
    private fun read(snapshot: Snapshot): CloudSave? {
        val bytes = snapshot.snapshotContents.readFully()
        if (bytes.isEmpty()) return null
        val save = CloudSave.decode(String(bytes))
        // An older app could misread a newer one's games, so it leaves the cloud save alone.
        if (save == null || save.appVersion > BuildConfig.VERSION_CODE) throw Unreadable()
        return save
    }

    private fun combine(client: SnapshotsClient, snapshot: Snapshot) {
        val cloud = try {
            read(snapshot)
        } catch (e: Exception) {
            client.discardAndClose(snapshot)
            throw e
        }
        // The newest save that both this device and the cloud include.
        val base = cloud?.let { c -> listOfNotNull(progress.uploading, progress.synced).firstOrNull(c::includes) }
        val canApply = onMenu() && !activity.isDestroyed
        if (!cloudOn || (cloud != null && cloud.id != base?.id && !canApply)) {
            // There's progress from another device; it waits until no game is open.
            client.discardAndClose(snapshot)
            finished("Waiting for the main menu to finish syncing.")
            return
        }
        if (canApply) saveGames()
        val local = progress.collect()
        val merged = if (cloud == null) local.copy(id = newId()) else CloudSave.merge(base, local, cloud, newId())
        if (cloud != null && canApply) {
            val replaced = progress.apply(merged)
            // From here on this device includes the cloud's progress, even if the upload fails.
            progress.synced = cloud
            progress.uploading = null
            runsReplaced(replaced)
            refreshed++
            submitBests()
        }
        if (merged.sameProgress(cloud)) {
            client.discardAndClose(snapshot)
            finished(upToDate())
            return
        }
        progress.uploading = merged
        check(snapshot.snapshotContents.writeBytes(merged.encode().toByteArray())) { "not written" }
        client.commitAndClose(snapshot, describe(merged)).addOnCompleteListener {
            if (it.isSuccessful) {
                progress.synced = merged
                progress.uploading = null
            } else {
                GameLog.log("Cloud save upload error: ${it.exception}")
            }
            finished(if (it.isSuccessful) upToDate() else FAILED)
        }
    }

    /** Deletes the copy in the cloud and turns cloud save off. Progress on this device stays. */
    fun deleteCloudSave() {
        if (restartedFor(DELETE)) return
        busy = true
        status = "Deleting..."
        signIn(ask = true) { ok ->
            if (!ok) {
                deleted(false)
                return@signIn
            }
            // Off first, so nothing uploads it again.
            cloudOn = false
            prefs.edit().putBoolean(CLOUD, false).apply()
            val client = PlayGames.getSnapshotsClient(activity)
            client.load(true).addOnCompleteListener { task ->
                try {
                    val buffer = checkNotNull(task.result.get())
                    val saves = try {
                        buffer.map { it.freeze() }.filter { it.uniqueName == NAME }
                    } finally {
                        buffer.release()
                    }
                    if (saves.isEmpty()) deleted(true)
                    else client.delete(saves.first()).addOnCompleteListener {
                        it.exception?.let { e -> GameLog.log("Cloud save delete error: $e") }
                        deleted(it.isSuccessful)
                    }
                } catch (e: Exception) {
                    GameLog.log("Cloud save delete error: $e")
                    deleted(false)
                }
            }
        }
    }

    private fun deleted(ok: Boolean) {
        busy = false
        if (ok) {
            progress.synced = null
            progress.uploading = null
        }
        status = if (ok) "Cloud save deleted and turned off. Your progress on this device is still here."
        else "Couldn't delete the cloud save. Check your connection and try again."
    }

    private fun describe(save: CloudSave): SnapshotMetadataChange {
        val played = Game.entries.count { (save.ints["scores/${it.name}"] ?: 0) > 0 }
        return SnapshotMetadataChange.Builder()
            .setDescription("Best scores in $played games, ${save.runs.size} unfinished games")
            .setCoverImage(cover(save))
            .build()
    }

    /** The picture the Play Games app shows for the save: a small table of best scores. */
    private fun cover(save: CloudSave): Bitmap {
        val bitmap = Bitmap.createBitmap(640, 360, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.rgb(16, 20, 24))
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.color = Color.WHITE
        paint.textSize = 38f
        paint.isFakeBoldText = true
        canvas.drawText("Game Labs", 28f, 56f, paint)
        paint.textSize = 21f
        paint.isFakeBoldText = false
        // Two columns, closer together the more games there are.
        val step = minOf(42f, 240f / ((Game.entries.size - 1) / 2))
        Game.entries.forEachIndexed { i, game ->
            val best = save.ints["scores/${game.name}"] ?: 0
            val x = if (i % 2 == 0) 28f else 332f
            canvas.drawText("${game.title}: " + "%,d".format(best), x, 104f + (i / 2) * step, paint)
        }
        return bitmap
    }

    private class Unreadable : Exception()

    companion object {
        private const val NAME = "progress"
        private const val CLOUD = "cloud_save_on"
        private const val BOARDS = "leaderboards_on"
        private const val DELETE = "delete"
        private const val REQUEST = 9004
        private const val CONFLICT_TRIES = 5
        private const val SIGNED_OUT = "Not signed in to Google Play Games right now. Your progress is safe on this device."
        private const val FAILED = "Couldn't reach the cloud save. Your progress is safe on this device, and it will try again."
        private const val NEWER_APP = "The cloud save is from a newer version. Update Game Labs on this device to sync."

        private fun newId() = UUID.randomUUID().toString().take(13)
        private fun upToDate() = "Saved to the cloud at " + DateFormat.getTimeInstance(DateFormat.SHORT).format(Date()) + "."

        private var started = false

        /** What to carry on with once the screen has opened again. See [restartedFor]. */
        private var afterRestart: String? = null

        /**
         * Whether to offer this at all. It needs the game's ID from Play Console, and test builds
         * have a different package name, which Google would refuse.
         */
        fun available(context: Context) =
            !BuildConfig.DEBUG && context.getString(R.string.game_services_project_id) != "0"

        /** Starts Google's SDK, which signs in by itself. Only call once the player has opted in. */
        private fun startSdk(context: Context) {
            if (started) return
            SignInLog.followScreen(context)
            PlayGamesSdk.initialize(context.applicationContext)
            SignInLog.followAnswers(context)
            started = true
        }

        /** At app start, before any screen: Google wants its SDK up early, for players who opted in. */
        fun startIfOptedIn(context: Context) {
            val prefs = context.getSharedPreferences(LocalProgress.PREFS, Context.MODE_PRIVATE)
            if (!available(context) || !(prefs.getBoolean(CLOUD, false) || prefs.getBoolean(BOARDS, false))) return
            try {
                startSdk(context)
            } catch (e: Exception) {
                GameLog.log("Play Games didn't start: $e")
            }
        }
    }
}
