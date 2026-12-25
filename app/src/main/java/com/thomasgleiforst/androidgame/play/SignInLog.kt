package com.thomasgleiforst.androidgame.play

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.os.Build
import android.os.Bundle
import android.os.ResultReceiver
import android.os.SystemClock
import androidx.annotation.RequiresApi
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Status
import com.google.android.gms.tasks.Task
import com.thomasgleiforst.androidgame.common.GameLog
import java.lang.reflect.Proxy
import java.security.MessageDigest

/**
 * Adds to bug reports why Google turned down a sign-in. Its SDK only tells the app "not signed in".
 * This listens in on the two answers the SDK gets: from Google's sign-in screen (Android 10 and
 * newer) and from Google Play services, which it asks before and after that screen.
 * Both rely on names inside the SDK, so if an update changes them this logs less and sign-in
 * carries on as normal. proguard-rules.pro keeps the names.
 */
object SignInLog {
    private const val SCREEN = "com.google.android.gms.games.internal.v2.resolution.GamesResolutionActivity"
    private const val RECEIVER = "resultReceiver"

    /** The SDK class that hands out its sign-in manager, and the interface that asks Play services. */
    private const val MANAGERS = "com.google.android.gms.internal.games_v2.zzay"
    private const val AUTHENTICATOR = "com.google.android.gms.internal.games_v2.zzbr"

    /** Call before the SDK starts. */
    fun followScreen(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            (context.applicationContext as Application).registerActivityLifecycleCallbacks(Listener())
        }
    }

    /** Call once the SDK has started. Puts a stand-in that logs in front of its authenticator. */
    fun followAnswers(context: Context) {
        try {
            val manager = Class.forName(MANAGERS).declaredMethods
                .single { it.parameterTypes.contentEquals(arrayOf(Application::class.java)) }
                .apply { isAccessible = true }.invoke(null, context.applicationContext)!!
            val type = Class.forName(AUTHENTICATOR)
            val field = manager.javaClass.declaredFields.single { it.type == type }.apply { isAccessible = true }
            val google = field.get(manager)!!
            field.set(manager, Proxy.newProxyInstance(type.classLoader, arrayOf(type)) { _, method, args ->
                method.isAccessible = true
                val answer = method.invoke(google, *args.orEmpty())
                val step = if ("ResolutionResult=null" in "${args?.firstOrNull()}") "first try" else "after its screen"
                (answer as? Task<*>)?.addOnCompleteListener { logAnswer(step, it) }
                answer
            })
        } catch (e: Exception) {
            GameLog.log("Play Games: can't follow Google's answers: $e")
        }
    }

    private fun logAnswer(step: String, task: Task<*>) {
        val result = try {
            task.exception?.toString() ?: task.result.let { answer ->
                val status = answer.javaClass.declaredFields.single { it.type == Status::class.java }
                    .apply { isAccessible = true }.get(answer) as Status
                if (status.isSuccess) "accepted"
                else "${CommonStatusCodes.getStatusCodeString(status.statusCode)} (${status.statusCode}), " +
                    "${status.statusMessage}, has a screen to show: ${status.hasResolution()}"
            }
        } catch (e: Exception) {
            "can't read it: $e"
        }
        // Reports get pasted into GitHub, so leave out anything that might be an email address.
        GameLog.log("Play Games: Google's answer, $step: ${result.replace(Regex("\\S+@\\S+"), "(email)").take(300)}")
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

    /**
     * The keys this install is signed with, to compare with the credentials in Play Console. Google
     * Play signs with a different key for Android 17 and newer, and Google refuses keys it has no
     * credential for.
     */
    fun logSigningKeys(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        try {
            val packages = context.packageManager
            val info = packages.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES).signingInfo
            fun sha1(keys: Array<Signature>?) = keys.orEmpty().joinToString { key ->
                MessageDigest.getInstance("SHA-1").digest(key.toByteArray()).joinToString(":") { "%02X".format(it) }
            }
            GameLog.log("Signed with ${sha1(info?.apkContentsSigners)}, earlier keys: ${sha1(info?.signingCertificateHistory)}")
            GameLog.log("Installed by ${packages.getInstallSourceInfo(context.packageName).installingPackageName}")
        } catch (e: Exception) {
            GameLog.log("Can't read the signing keys: $e")
        }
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
