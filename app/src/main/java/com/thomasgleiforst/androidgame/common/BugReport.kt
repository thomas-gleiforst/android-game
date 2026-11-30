package com.thomasgleiforst.androidgame.common

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.util.Log
import android.view.PixelCopy
import android.widget.Toast
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.core.content.FileProvider
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Set by the activity to whatever sends a bug report for the current screen, or null where
 * reports aren't offered. [GameFrame] reads it to add "Report a bug" to its menu.
 */
val LocalBugReport = staticCompositionLocalOf<(() -> Unit)?> { null }

/** A small in-memory log of what the app did recently, included in bug reports. */
object GameLog {
    private const val MAX = 60
    private val lines = ArrayDeque<String>()
    private val time = SimpleDateFormat("HH:mm:ss", Locale.US)

    @Synchronized
    fun log(message: String) {
        Log.i("GameLab", message)
        if (lines.size >= MAX) lines.removeFirst()
        lines.addLast("${time.format(Date())} $message")
    }

    @Synchronized
    fun recent(): List<String> = lines.toList()
}

/**
 * Builds a bug report (a screenshot plus a text file of game details), copies the text to
 * the clipboard and opens the share sheet. Nothing leaves the phone unless you share it.
 */
object BugReport {
    private const val TAG = "GameLab"

    /** Remembers an uncaught crash so the next report can include it. */
    fun installCrashCatcher(context: Context) {
        val file = crashFile(context)
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                file.writeText("${stamp()} on ${thread.name}\n${Log.getStackTraceString(error)}")
            } catch (_: Exception) {
            }
            previous?.uncaughtException(thread, error)
        }
    }

    fun lastCrash(context: Context): String? = crashFile(context).takeIf { it.exists() }?.readText()

    /**
     * Captures the screen, then calls [details] for the report text (so the caller can pause
     * the game after the screenshot is taken) and shares both.
     */
    fun send(activity: Activity, title: String, details: () -> String) {
        val view = activity.window.decorView
        if (view.width <= 0 || view.height <= 0) {
            share(activity, title, null, details())
            return
        }
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        try {
            PixelCopy.request(activity.window, bitmap, { result ->
                share(activity, title, bitmap.takeIf { result == PixelCopy.SUCCESS }, details())
            }, Handler(Looper.getMainLooper()))
        } catch (e: Exception) {
            Log.w(TAG, "Screenshot failed", e)
            share(activity, title, null, details())
        }
    }

    private fun share(activity: Activity, title: String, screenshot: Bitmap?, details: String) {
        try {
            val dir = File(activity.cacheDir, "reports").apply { mkdirs() }
            // Only the newest report is kept.
            dir.listFiles()?.forEach { it.delete() }
            val name = "game-lab-report-" + SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
            val text = "$title\n\n$details"
            val uris = ArrayList<Uri>()
            val authority = activity.packageName + ".reports"
            screenshot?.let { bmp ->
                val png = File(dir, "$name.png")
                png.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                uris += FileProvider.getUriForFile(activity, authority, png)
            }
            val txt = File(dir, "$name.txt").apply { writeText(text) }
            uris += FileProvider.getUriForFile(activity, authority, txt)

            val clipboard = activity.getSystemService(ClipboardManager::class.java)
            clipboard?.setPrimaryClip(ClipData.newPlainText("Game Lab bug report", text))
            Toast.makeText(activity, "Report copied. Pick where to send it.", Toast.LENGTH_SHORT).show()

            val send = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = if (screenshot != null) "*/*" else "text/plain"
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                putExtra(Intent.EXTRA_SUBJECT, title)
                putExtra(Intent.EXTRA_TEXT, title)
                clipData = ClipData.newRawUri(name, uris[0]).also { clip ->
                    uris.drop(1).forEach { clip.addItem(ClipData.Item(it)) }
                }
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            activity.startActivity(Intent.createChooser(send, "Send bug report"))
        } catch (e: Exception) {
            Log.w(TAG, "Bug report failed", e)
            Toast.makeText(activity, "Couldn't make a report: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    /** The parts of a report every screen shares: app, device and recent log. */
    fun commonDetails(activity: Activity): String = buildString {
        val info = try {
            activity.packageManager.getPackageInfo(activity.packageName, 0)
        } catch (_: Exception) {
            null
        }
        @Suppress("DEPRECATION")
        val code = info?.let { if (Build.VERSION.SDK_INT >= 28) it.longVersionCode else it.versionCode.toLong() }
        val metrics = activity.resources.displayMetrics
        appendLine("== App ==")
        appendLine("Version: ${info?.versionName} ($code), installed ${info?.lastUpdateTime?.let { stamp(it) }}")
        appendLine("Time: ${stamp()}")
        appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
        appendLine("Screen: ${metrics.widthPixels}x${metrics.heightPixels} px, density ${metrics.density}")
        appendLine()
        appendLine("== Recent events ==")
        GameLog.recent().forEach { appendLine(it) }
        lastCrash(activity)?.let {
            appendLine()
            appendLine("== Last crash ==")
            appendLine(it.take(6000))
        }
        appendLine()
        appendLine("== System log (this app) ==")
        appendLine(systemLog())
    }

    /** All values in a SharedPreferences file, for including saved progress. */
    fun prefsDump(context: Context, name: String): String =
        context.getSharedPreferences(name, Context.MODE_PRIVATE).all.toSortedMap()
            .entries.joinToString("\n") { "${it.key} = ${it.value}" }.ifEmpty { "(empty)" }

    private fun systemLog(): String = try {
        val proc = ProcessBuilder("logcat", "-d", "-t", "150", "--pid=${Process.myPid()}")
            .redirectErrorStream(true).start()
        proc.inputStream.bufferedReader().use { it.readText() }.ifBlank { "(empty)" }
    } catch (e: Exception) {
        "(unavailable: ${e.message})"
    }

    private fun crashFile(context: Context) = File(context.filesDir, "last_crash.txt")

    private fun stamp(time: Long = System.currentTimeMillis()) =
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss Z", Locale.US).format(Date(time))
}
