package com.thomasgleiforst.androidgame.common

import android.app.Activity
import android.content.ClipData
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.util.Log
import android.widget.Toast
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.core.content.FileProvider
import java.io.File
import java.text.DateFormat
import java.util.Date

/**
 * Set by the activity to whatever shares the current game's best score, or null where that
 * isn't offered. [GameFrame] reads it to add "Share best score" to its menu.
 */
val LocalScoreShare = staticCompositionLocalOf<(() -> Unit)?> { null }

/**
 * Shares best scores through the share sheet as a picture card plus the same scores as text.
 * Nothing goes online: the card is drawn on the device and only leaves it if you pick an app.
 */
object ScoreShare {
    private const val TAG = "GameLab"
    private const val WIDTH = 1080
    private const val PAD = 72f
    private const val BG = 0xFF101418.toInt()
    private const val PANEL = 0xFF1C2329.toInt()
    private const val WHITE = 0xFFFFFFFF.toInt()
    private const val MUTED = 0xFF90A4AE.toInt()

    /** Shares one game's best. */
    fun shareGame(activity: Activity, entry: ScoreEntry) =
        share(activity, "${ScoreText.APP}: ${entry.title} best", ScoreText.forGame(entry), listOf(entry), entry.title)

    /** Shares every game's best in one card. */
    fun shareAll(activity: Activity, entries: List<ScoreEntry>) =
        share(activity, "${ScoreText.APP} best scores", ScoreText.overall(entries), entries, "Best scores")

    private fun share(activity: Activity, subject: String, text: String, entries: List<ScoreEntry>, heading: String) {
        try {
            val dir = File(activity.cacheDir, "scores").apply { mkdirs() }
            dir.listFiles()?.forEach { it.delete() }
            val png = File(dir, "game-lab-scores-${System.currentTimeMillis()}.png")
            val card = drawCard(heading, entries)
            png.outputStream().use { card.compress(Bitmap.CompressFormat.PNG, 100, it) }
            card.recycle()
            val uri = FileProvider.getUriForFile(activity, activity.packageName + ".reports", png)
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, subject)
                putExtra(Intent.EXTRA_TEXT, text)
                clipData = ClipData.newRawUri(subject, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            GameLog.log("Shared scores: $heading")
            activity.startActivity(Intent.createChooser(send, "Share best scores"))
        } catch (e: Exception) {
            Log.w(TAG, "Score share failed", e)
            Toast.makeText(activity, "Couldn't share scores: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    /** A dark card in the menu's style: a heading, then one row per game, then the date. */
    private fun drawCard(heading: String, entries: List<ScoreEntry>): Bitmap {
        val played = entries.filter { it.played }
        val rows = played.ifEmpty { entries }
        val rowHeights = rows.map { 150f + it.details.size * 52f }
        val untried = if (played.isNotEmpty()) entries.filterNot { it.played } else emptyList()
        val height = (PAD + 120f + 40f + rowHeights.sum() + rows.size * 24f +
            (if (untried.isNotEmpty()) 80f else 0f) + 80f + PAD).toInt()

        val bitmap = Bitmap.createBitmap(WIDTH, height, Bitmap.Config.ARGB_8888)
        val c = Canvas(bitmap)
        c.drawColor(BG)
        val bold = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        fun paint(color: Int, size: Float, isBold: Boolean = false, align: Paint.Align = Paint.Align.LEFT) =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = color
                textSize = size
                textAlign = align
                if (isBold) typeface = bold
            }

        var y = PAD
        c.drawText(ScoreText.APP, PAD, y + 48f, paint(MUTED, 44f, isBold = true))
        c.drawText(heading, PAD, y + 120f, paint(WHITE, 76f, isBold = true))
        y += 120f + 40f

        val panel = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = PANEL }
        val right = WIDTH - PAD
        rows.forEachIndexed { i, e ->
            val h = rowHeights[i]
            c.drawRoundRect(RectF(PAD, y, right, y + h), 36f, 36f, panel)
            c.drawRoundRect(RectF(PAD, y, PAD + 18f, y + h), 9f, 9f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = e.accent })
            c.drawText(e.title, PAD + 56f, y + 92f, paint(e.accent, 54f, isBold = true))
            val value = if (e.played) ScoreText.value(e.best, e.unit) else "not played yet"
            c.drawText(value, right - 48f, y + 92f, paint(if (e.played) WHITE else MUTED, 54f, isBold = e.played, align = Paint.Align.RIGHT))
            e.details.forEachIndexed { j, line ->
                c.drawText(line, PAD + 56f, y + 150f + j * 52f, paint(MUTED, 38f))
            }
            y += h + 24f
        }
        if (untried.isNotEmpty()) {
            c.drawText("Not tried yet: " + untried.joinToString { it.title }, PAD, y + 50f, paint(MUTED, 36f))
            y += 80f
        }
        c.drawText(
            "Played offline · " + DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date()),
            PAD, y + 56f, paint(MUTED, 36f),
        )
        return bitmap
    }
}
