package dev.bkar81.twowaytalk.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.automirrored.filled.ShortText
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.bkar81.twowaytalk.TwoWayApp
import dev.bkar81.twowaytalk.data.Languages
import dev.bkar81.twowaytalk.data.Line
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Share a line as text, as its spoken audio, or both. The audio uses the same voice the app speaks it with. */
@Composable
fun ShareLineDialog(app: TwoWayApp, line: Line, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var preparing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }
    val bothTexts = "${line.original}\n${line.translated}"

    fun shareVoice(withText: Boolean) {
        preparing = true
        error = null
        job = scope.launch {
            try {
                val file = app.audioShare.makeFile(line.translated, line.toLang)
                app.audioShare.share(file, if (withText) bothTexts else null)
                onDismiss()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                error = "Couldn't make the voice file: ${e.message ?: "unknown error"}"
            } finally {
                preparing = false
            }
        }
    }

    AlertDialog(
        onDismissRequest = { job?.cancel(); onDismiss() },
        containerColor = Surface1,
        title = { Text("Share") },
        text = {
            Column {
                if (preparing) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 12.dp)) {
                        CircularProgressIndicator(color = Teal, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(12.dp))
                        Text("Preparing the voice…", fontSize = scaled(15))
                    }
                } else {
                    Text(
                        "The voice is the ${Languages.byCode(line.toLang).englishName} translation, in the voice you hear: " +
                            app.voiceOut.describe(line.toLang) + ".",
                        color = TextDim, fontSize = 13.sp,
                    )
                    Spacer(Modifier.padding(top = 6.dp))
                    ShareOption(Icons.AutoMirrored.Filled.VolumeUp, "Voice") { shareVoice(false) }
                    ShareOption(Icons.Default.Audiotrack, "Voice and text") { shareVoice(true) }
                    ShareOption(Icons.AutoMirrored.Filled.ShortText, "Text only") { shareText(context, bothTexts); onDismiss() }
                }
                error?.let { Text(it, color = Danger, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp)) }
            }
        },
        confirmButton = { TextButton(onClick = { job?.cancel(); onDismiss() }) { Text(if (preparing) "Cancel" else "Close") } },
    )
}

@Composable
private fun ShareOption(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = Teal)
        Spacer(Modifier.width(14.dp))
        Text(label, fontSize = scaled(16))
    }
}
