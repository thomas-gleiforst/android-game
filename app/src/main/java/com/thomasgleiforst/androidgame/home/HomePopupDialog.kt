package com.thomasgleiforst.androidgame.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** The pop-up over the home page. [onSetUp] opens the screen where Google Play is turned on. */
@Composable
fun HomePopupDialog(popup: HomePopup, onClose: () -> Unit, onSetUp: () -> Unit, onNever: () -> Unit) = when (popup) {
    is HomePopup.WhatsNew -> Popup("What's new", onClose, {
        popup.items.forEach { item ->
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(item.title, color = item.game?.accent ?: Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Text(item.text, color = BODY, fontSize = 15.sp)
            }
        }
    }) {
        MainAction("Got it", onClose)
    }
    HomePopup.PlayGames -> Popup("Link Google Play?", onClose, {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("Leaderboards", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Text("See how your best scores compare.", color = BODY, fontSize = 15.sp)
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("Cloud save", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Text("Keep your scores and unfinished games when you change phones.", color = BODY, fontSize = 15.sp)
        }
        Text("You choose which to turn on. Every game still works offline.", color = BODY, fontSize = 15.sp)
    }) {
        MainAction("Set up", onSetUp)
        TextButton(onClick = onClose, modifier = Modifier.fillMaxWidth()) { Text("Remind me later", color = Color(0xFF90CAF9)) }
        TextButton(onClick = onNever, modifier = Modifier.fillMaxWidth()) { Text("Never show this again", color = Color(0xFF90A4AE)) }
    }
}

private val BODY = Color(0xFFCFD8DC)

@Composable
private fun Popup(title: String, onClose: () -> Unit, content: @Composable () -> Unit, buttons: @Composable () -> Unit) = AlertDialog(
    onDismissRequest = onClose,
    containerColor = Color(0xFF1C2329),
    title = { Text(title, color = Color.White, fontWeight = FontWeight.Bold) },
    text = {
        // Several updates' notes, or a phone on its side, can need more room than there is.
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) { content() }
    },
    confirmButton = { Column(Modifier.fillMaxWidth()) { buttons() } },
)

@Composable
private fun MainAction(text: String, onClick: () -> Unit) = Button(
    onClick = onClick,
    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF90CAF9), contentColor = Color(0xFF101418)),
    modifier = Modifier.fillMaxWidth(),
) { Text(text, fontWeight = FontWeight.Bold) }
