package com.thomasgleiforst.androidgame.saves

import android.content.Context
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.thomasgleiforst.androidgame.BuildConfig
import com.thomasgleiforst.androidgame.Game
import com.thomasgleiforst.androidgame.GameSessions
import com.thomasgleiforst.androidgame.common.GameLog
import com.thomasgleiforst.androidgame.play.CloudSave
import com.thomasgleiforst.androidgame.play.LocalProgress
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Exports all progress to a file and imports it again, to move it between installs or devices. */
@Composable
fun SavesScreen(sessions: GameSessions, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current.applicationContext
    val progress = remember { LocalProgress(context) }
    val scope = rememberCoroutineScope()
    var status by rememberSaveable { mutableStateOf("") }
    // A file that was read and waits for the player to confirm.
    var picked by remember { mutableStateOf<CloudSave?>(null) }

    fun local(): CloudSave {
        sessions.pauseAndSaveAll()
        return progress.collect()
    }

    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val text = local().encode()
        scope.launch {
            val error = withContext(Dispatchers.IO) { runCatching { write(context, uri, text) }.exceptionOrNull() }
            GameLog.log(if (error == null) "Exported saves" else "Export failed: $error")
            status = if (error == null) "Saves exported. Now open the other app, go to this screen and tap Import saves."
            else "Couldn't write the file. Try again and pick another folder, such as Downloads."
        }
    }
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val file = withContext(Dispatchers.IO) { runCatching { SaveFile.read(read(context, uri)) } }
            file.exceptionOrNull()?.let { GameLog.log("Import failed: $it") }
            val save = file.getOrNull()
            status = when {
                file.isFailure -> "Couldn't open that file. Try copying it to Downloads first."
                save == null -> "That isn't a complete Game Labs save file. Its name starts with \"$FILE_NAME\"."
                !SaveFile.changes(local(), save).anything -> "Everything in that file is already here, so nothing changed."
                else -> "".also { picked = save }
            }
        }
    }

    Box(
        Modifier.fillMaxSize().background(Color(0xFF101418)).safeDrawingPadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            Modifier.widthIn(max = 560.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("Move or back up saves", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
            Text(
                "Use a file to move your best scores, unfinished games and Hill Rider garage to another copy of " +
                    "the app, such as from the GitHub version to the Google Play one, or to a new device.",
                color = Color(0xFFB0BEC5),
            )
            if (status.isNotEmpty()) Text(status, color = Color(0xFFFFE082))
            Step("1. In the app that has your progress", "Save everything to a file. Your progress here stays as it is.", "Export saves") {
                status = ""
                export.launch("$FILE_NAME-${LocalDate.now()}.txt")
            }
            Step("2. In the app you're moving to", "Pick the file you exported. You'll see what changes before anything is imported.", "Import saves") {
                status = ""
                // Some file apps lose track of a file's type, so any file can be picked.
                import.launch(arrayOf("*/*"))
            }
            OutlinedButton(onClick = onBack) { Text("Back to menu", color = Color.White) }
        }
    }

    picked?.let { save ->
        val changes = remember(save) { SaveFile.changes(local(), save) }
        AlertDialog(
            onDismissRequest = { picked = null },
            title = { Text("Import these saves?") },
            text = {
                Text(describe(changes, newer = save.appVersion > BuildConfig.VERSION_CODE), Modifier.verticalScroll(rememberScrollState()))
            },
            confirmButton = {
                TextButton(onClick = {
                    picked = null
                    val replaced = progress.apply(SaveFile.combine(local(), save))
                    sessions.reload(replaced)
                    progress.markPlayed()
                    GameLog.log("Imported saves from version ${save.appVersion}")
                    status = "Saves imported. Your progress is ready on the main menu."
                }) { Text("Import") }
            },
            dismissButton = { TextButton(onClick = { picked = null }) { Text("Cancel") } },
        )
    }
}

private const val FILE_NAME = "game-labs-saves"

private fun titles(names: Set<String>) = Game.entries.filter { it.name in names }.joinToString { it.title }

private fun describe(changes: SaveFile.Changes, newer: Boolean) = buildList {
    // Extra bests, like Boomtown's per length, have keys that start with their game's name.
    val scores = Game.entries.filter { g -> changes.betterScores.any { it == g.name || it.startsWith(g.name + "_") } }
    if (scores.isNotEmpty()) add("Better scores: ${scores.joinToString { it.title }}.")
    if (changes.garage) add("Hill Rider garage: coins, parts, maps and cars are added.")
    titles(changes.runsAdded).let { if (it.isNotEmpty()) add("Unfinished games added: $it.") }
    titles(changes.runsReplaced).let { if (it.isNotEmpty()) add("Unfinished games here that will be REPLACED: $it.") }
    if (changes.carsReplaced) add("Some Hill Rider cars here will be REPLACED by the file's cars in the same slots.")
    if (newer) add("This file comes from a newer version of the app. Update this app first if you can, or some unfinished games might not open.")
    add("Scores, coins and unlocks here never go down.")
}.joinToString("\n\n")

@Composable
private fun Step(title: String, about: String, button: String, onClick: () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF1C2329)), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text(about, color = Color(0xFFCFD8DC))
            OutlinedButton(onClick = onClick) { Text(button, color = Color.White) }
        }
    }
}

private fun write(context: Context, uri: Uri, text: String) {
    // "wt" also clears what's left of a longer file that's being overwritten.
    checkNotNull(context.contentResolver.openOutputStream(uri, "wt")).use { it.write(text.toByteArray()) }
}

private fun read(context: Context, uri: Uri): String =
    checkNotNull(context.contentResolver.openInputStream(uri)).use { input ->
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        while (out.size() <= SaveFile.MAX_BYTES) {
            val n = input.read(buffer)
            if (n < 0) break
            out.write(buffer, 0, n)
        }
        out.toString("UTF-8")
    }
