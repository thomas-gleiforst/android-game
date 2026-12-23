package com.thomasgleiforst.androidgame.common

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.provider.MediaStore
import android.util.Log
import android.view.PixelCopy
import android.widget.Toast
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.core.content.FileProvider
import java.io.File
import java.net.URLEncoder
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
 * Builds a bug report (a screenshot plus text details), copies the text to the clipboard, saves
 * the screenshot to the gallery and opens the project's bug form in the browser to paste them
 * into. Without a browser it opens the share sheet instead. Only the name of the game goes into
 * the link; the rest leaves the phone only if you paste or attach it.
 */
object BugReport {
    private const val TAG = "GameLab"
    private const val NEW_ISSUE = "https://github.com/thomas-gleiforst/android-game/issues/new"

    /**
     * The GitHub bug form with [where] already picked. The parameter names are the field ids in
     * .github/ISSUE_TEMPLATE/bug_report.yml, and [where] must be one of its "game" options.
     */
    fun issueUrl(where: String): String {
        fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
        return "$NEW_ISSUE?template=bug_report.yml&title=${enc("$where: ")}&game=${enc(where)}"
    }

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
     * the game after the screenshot is taken) and opens the bug form for [where].
     */
    fun send(activity: Activity, where: String, details: () -> String) {
        val view = activity.window.decorView
        if (view.width <= 0 || view.height <= 0) {
            open(activity, where, null, details())
            return
        }
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        try {
            PixelCopy.request(activity.window, bitmap, { result ->
                open(activity, where, bitmap.takeIf { result == PixelCopy.SUCCESS }, details())
            }, Handler(Looper.getMainLooper()))
        } catch (e: Exception) {
            Log.w(TAG, "Screenshot failed", e)
            open(activity, where, null, details())
        }
    }

    private fun open(activity: Activity, where: String, screenshot: Bitmap?, details: String) {
        val title = "Game Lab bug report: $where"
        try {
            copy(activity, "$title\n\n$details")
            activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(issueUrl(where))))
        } catch (e: ActivityNotFoundException) {
            Log.w(TAG, "No browser for the bug form", e)
            share(activity, title, screenshot, details)
            return
        } catch (e: Exception) {
            Log.w(TAG, "Bug report failed", e)
            Toast.makeText(activity, "Couldn't make a report: ${e.message}", Toast.LENGTH_LONG).show()
            return
        }
        val saved = screenshot != null && saveToGallery(activity, screenshot)
        val message = if (saved) "Report copied to paste into the form. Screenshot saved in Pictures." else "Report copied to paste into the form."
        Toast.makeText(activity, message, Toast.LENGTH_LONG).show()
    }

    private fun copy(activity: Activity, text: String) {
        activity.getSystemService(ClipboardManager::class.java)
            ?.setPrimaryClip(ClipData.newPlainText("Game Lab bug report", text))
    }

    /** Saves to Pictures/Game Lab so the form can attach it. Before Android 10 that needs a permission, so it's skipped. */
    private fun saveToGallery(context: Context, screenshot: Bitmap): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
        val resolver = context.contentResolver
        var uri: Uri? = null
        return try {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, "${reportName()}.png")
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Game Lab")
            }
            uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            val out = checkNotNull(uri?.let { resolver.openOutputStream(it) }) { "no output" }
            check(out.use { screenshot.compress(Bitmap.CompressFormat.PNG, 100, it) }) { "not written" }
            true
        } catch (e: Exception) {
            Log.w(TAG, "Couldn't save the screenshot", e)
            uri?.let { runCatching { resolver.delete(it, null, null) } }
            false
        }
    }

    private fun reportName() = "game-lab-report-" + SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())

    /** The fallback without a browser: the share sheet, with the report already on the clipboard. */
    private fun share(activity: Activity, title: String, screenshot: Bitmap?, details: String) {
        try {
            val dir = File(activity.cacheDir, "reports").apply { mkdirs() }
            // Only the newest report is kept.
            dir.listFiles()?.forEach { it.delete() }
            val name = reportName()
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
