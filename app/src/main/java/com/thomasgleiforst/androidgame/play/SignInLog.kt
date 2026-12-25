package com.thomasgleiforst.androidgame.play

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.ResultReceiver
import android.os.SystemClock
import androidx.annotation.RequiresApi
import com.thomasgleiforst.androidgame.common.GameLog

/**
 * Adds to bug reports why Google turned down a sign-in. Its SDK only tells the app "not signed in",
 * and drops the answer that Google's sign-in screen gives it. This listens in on that answer.
 * It relies on names inside the SDK, so if an update changes them it logs nothing and sign-in
 * carries on as normal. Before Android 10 there's no way to listen in, so it does nothing.
 */
object SignInLog {
    private const val SCREEN = "com.google.android.gms.games.internal.v2.resolution.GamesResolutionActivity"
    private const val RECEIVER = "resultReceiver"

    fun install(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            (context.applicationContext as Application).registerActivityLifecycleCallbacks(Listener())
        }
    }

    /** The versions of the two Google apps that sign-in goes through. */
    fun logGoogleApps(context: Context) {
        fun version(name: String) = try {
            context.packageManager.getPackageInfo(name, 0).versionName
        } catch (_: PackageManager.NameNotFoundException) {
            "not found"
        }
        GameLog.log("Play Games app: ${version("com.google.android.play.games")}, Play services: ${version("com.google.android.gms")}")
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private class Listener : Application.ActivityLifecycleCallbacks {
        override fun onActivityPreCreated(activity: Activity, savedInstanceState: Bundle?) {
            // After a rotation the screen reuses the receiver it saved, which is already ours.
            if (activity.javaClass.name != SCREEN || savedInstanceState != null) return
            try {
                @Suppress("DEPRECATION")
                val google = activity.intent.getParcelableExtra<ResultReceiver>(RECEIVER) ?: return
                activity.intent.putExtra(RECEIVER, Relay(google))
                GameLog.log("Play Games: Google's sign-in opened")
            } catch (e: Exception) {
                GameLog.log("Play Games: can't follow the sign-in: $e")
            }
        }

        override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
        override fun onActivityStarted(activity: Activity) = Unit
        override fun onActivityResumed(activity: Activity) = Unit
        override fun onActivityPaused(activity: Activity) = Unit
        override fun onActivityStopped(activity: Activity) = Unit
        override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
        override fun onActivityDestroyed(activity: Activity) = Unit
    }

    /** Logs the answer and passes it on to Google's SDK unchanged. */
    private class Relay(private val google: ResultReceiver) : ResultReceiver(null) {
        private val opened = SystemClock.elapsedRealtime()

        override fun onReceiveResult(code: Int, data: Bundle?) {
            try {
                val ms = SystemClock.elapsedRealtime() - opened
                // A successful answer holds sign-in details, so only a refusal is looked into.
                val details = if (code == Activity.RESULT_OK) "" else ", ${describe(data)}"
                GameLog.log("Play Games: Google's sign-in closed after $ms ms with ${name(code)}$details")
            } catch (e: Exception) {
                GameLog.log("Play Games: can't read the sign-in answer: $e")
            }
            google.send(code, data)
        }
    }

    /** Result codes from Google's GamesActivityResultCodes. */
    private fun name(code: Int) = when (code) {
        Activity.RESULT_OK -> "OK"
        Activity.RESULT_CANCELED -> "CANCELED"
        10001 -> "RECONNECT_REQUIRED"
        10002 -> "SIGN_IN_FAILED"
        10003 -> "LICENSE_FAILED"
        10004 -> "APP_MISCONFIGURED"
        10005 -> "LEFT_ROOM"
        10006 -> "NETWORK_FAILURE"
        else -> "code"
    } + " ($code)"

    /** Reports get pasted into GitHub, so text is left out unless it's about an error. */
    private fun describe(data: Bundle?): String {
        @Suppress("DEPRECATION")
        val extras = data?.getParcelable<Intent>("resultData")?.extras ?: return "no details"
        return extras.keySet().joinToString(prefix = "details: ") { key ->
            @Suppress("DEPRECATION")
            val value = extras.get(key)
            val aboutError = listOf("error", "status", "reason").any { key.contains(it, ignoreCase = true) }
            val shown = value is Number || value is Boolean || (aboutError && '@' !in value.toString())
            "$key=" + if (shown) "$value" else "(${value?.javaClass?.simpleName})"
        }
    }
}
