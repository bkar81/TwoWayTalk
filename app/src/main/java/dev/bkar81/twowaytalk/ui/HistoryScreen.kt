package dev.bkar81.twowaytalk.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.bkar81.twowaytalk.TwoWayApp
import dev.bkar81.twowaytalk.data.HistoryStore
import dev.bkar81.twowaytalk.data.Languages
import dev.bkar81.twowaytalk.data.Line
import java.text.DateFormat
import java.util.Date

@Composable
fun HistoryScreen(app: TwoWayApp, onBack: () -> Unit) {
    val context = LocalContext.current
    val lines by app.history.lines.collectAsState()
    val speaking by app.voiceOut.speaking.collectAsState()
    var confirmClear by remember { mutableStateOf(false) }
    val sessions = remember(lines) {
        lines.groupBy { it.session }.toList().sortedByDescending { it.first }
    }
    val fmt = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT) }

    Column(Modifier.fillMaxSize()) {
        TopBar("History", onBack = onBack) {
            IconButton(onClick = { confirmClear = true }, enabled = lines.isNotEmpty()) { Icon(Icons.Default.DeleteSweep, "Clear all history") }
        }
        if (lines.isEmpty()) {
            Text(
                "No conversations yet. Everything you say is saved only on this phone.",
                color = TextDim, fontSize = scaled(15), modifier = Modifier.padding(16.dp),
            )
        }
        LazyColumn(
            Modifier.fillMaxSize().padding(horizontal = 16.dp).windowInsetsPadding(WindowInsets.navigationBars),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(sessions, key = { it.first }) { (session, sLines) ->
                Card {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                val first = sLines.first()
                                val pair = listOf(first.fromLang, first.toLang).joinToString(" ⇄ ") { Languages.byCode(it).englishName }
                                Text(pair, fontWeight = FontWeight.SemiBold, fontSize = scaled(16))
                                Text(fmt.format(Date(session)) + " · ${sLines.size} lines", color = TextDim, fontSize = 12.sp)
                            }
                            IconButton(onClick = { shareText(context, HistoryStore.asText(sLines)) }) { Icon(Icons.Default.Share, "Share conversation", tint = TextDim) }
                            IconButton(onClick = { app.history.deleteSession(session) }) { Icon(Icons.Default.Delete, "Delete conversation", tint = TextDim) }
                        }
                        sLines.forEach { l ->
                            HorizontalDivider(Modifier.padding(vertical = 6.dp))
                            HistoryLine(app, l, speaking)
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            containerColor = Surface1,
            title = { Text("Clear all history?") },
            text = { Text("Every saved conversation on this phone will be deleted. This can't be undone.") },
            confirmButton = { TextButton(onClick = { app.history.clear(); confirmClear = false }) { Text("Clear all", color = Danger) } },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Keep") } },
        )
    }
}

@Composable
private fun HistoryLine(app: TwoWayApp, l: Line, speaking: String?) {
    val context = LocalContext.current
    val key = "${l.id}:${l.toLang}"
    var sharing by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    if (sharing) ShareLineDialog(app, l) { sharing = false }
    Column {
        Text(l.original, color = TextDim, fontSize = scaled(14))
        Text(l.translated, fontSize = scaled(17))
        Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
            IconButton(onClick = { if (speaking == key) app.voiceOut.stop() else app.voiceOut.speak(key, l.translated, l.toLang) }) {
                Icon(if (speaking == key) Icons.Default.Stop else Icons.AutoMirrored.Filled.VolumeUp, "Say again", tint = Teal)
            }
            IconButton(onClick = { copyText(context, "${l.original}\n${l.translated}") }) { Icon(Icons.Default.ContentCopy, "Copy", tint = TextDim) }
            IconButton(onClick = { sharing = true }) { Icon(Icons.Default.Share, "Share voice or text", tint = TextDim) }
            IconButton(onClick = { app.history.delete(l.id) }) { Icon(Icons.Default.Delete, "Delete line", tint = TextDim) }
        }
    }
}
