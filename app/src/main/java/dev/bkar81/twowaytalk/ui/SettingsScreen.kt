package dev.bkar81.twowaytalk.ui

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.bkar81.twowaytalk.Screen
import dev.bkar81.twowaytalk.TwoWayApp
import dev.bkar81.twowaytalk.data.Languages
import java.util.Locale

@Composable
fun SettingsScreen(app: TwoWayApp, onBack: () -> Unit, onOpen: (Screen) -> Unit) {
    val speed by app.prefs.speed.collectAsState()
    val autoSpeak by app.prefs.autoSpeak.collectAsState()
    val large by app.prefs.largeText.collectAsState()
    val split by app.prefs.splitView.collectAsState()
    val keepOn by app.prefs.keepScreenOn.collectAsState()
    val offline by app.prefs.preferOfflineListening.collectAsState()
    val accent by app.prefs.englishAccent.collectAsState()
    val autoEnglish by app.prefs.autoEnglish.collectAsState()
    val autoWorked by app.prefs.autoDetectWorked.collectAsState()
    val my by app.prefs.myLang.collectAsState()
    val their by app.prefs.theirLang.collectAsState()
    val choices by app.prefs.voiceChoicesRaw.collectAsState()
    val packStates by app.packs.states.collectAsState()
    var picking by remember { mutableStateOf<String?>(null) }

    Column(Modifier.fillMaxSize()) {
        TopBar("Settings", onBack = onBack)
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .windowInsetsPadding(WindowInsets.navigationBars),
        ) {
            SectionTitle("Speaking")
            Card {
                Column {
                    Text("Speech speed: ${String.format(Locale.US, "%.1f", speed)}×", fontSize = scaled(16))
                    Slider(value = speed, onValueChange = { app.prefs.setSpeed((it * 10).toInt() / 10f) }, valueRange = 0.6f..1.6f, steps = 9)
                    Row(Modifier.fillMaxWidth()) {
                        Text("Slower", color = TextDim, fontSize = 12.sp, modifier = Modifier.weight(1f))
                        Text("Faster", color = TextDim, fontSize = 12.sp)
                    }
                    Spacer(Modifier.height(8.dp))
                    ToggleRow("Speak translations aloud", "Turn off to only read them", autoSpeak) { app.prefs.setAutoSpeak(it) }
                }
            }

            SectionTitle("Voices")
            Card {
                Column {
                    // Read so the labels update when a voice is picked or downloaded.
                    val refreshKey = choices.length + packStates.count { it.value.installed }
                    val shown = refreshKey.let { _ -> listOf(my, their) + listOf("ta", "hi", "en", "te", "kn", "fr", "de") }.distinct()
                    shown.forEach { code ->
                        Row(
                            Modifier.fillMaxWidth().clickable { picking = code }.padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(Languages.byCode(code).englishName, fontSize = scaled(16), maxLines = 1, softWrap = false,
                                modifier = Modifier.padding(end = 12.dp))
                            Text(app.voiceOut.describe(code), color = Teal, fontSize = 13.sp, maxLines = 2,
                                textAlign = androidx.compose.ui.text.style.TextAlign.End, modifier = Modifier.weight(1f))
                        }
                    }
                    TextButton(onClick = { onOpen(Screen.PACKS) }) { Text("Download natural voices") }
                }
            }

            SectionTitle("Listening")
            Card {
                Column {
                    ToggleRow("Prefer offline listening", "Uses the phone's offline speech pack first, and the internet only if needed", offline) {
                        app.prefs.setPreferOfflineListening(it)
                    }
                    val canAuto = app.speechIn.canAutoPick
                    val autoNote = when {
                        !canAuto -> "Needs Android 14 or newer. This phone can't do it."
                        autoWorked -> "Works on this phone. Each sentence is heard as the speaker's language or English."
                        else -> "Each sentence is heard as the speaker's language or English. It works only if your phone's speech service supports it; once it has worked, this will say so."
                    }
                    ToggleRow("Auto-pick English", autoNote, autoEnglish && canAuto) { if (canAuto) app.prefs.setAutoEnglish(it) }
                    Spacer(Modifier.height(10.dp))
                    Text("English accent to listen for", fontSize = scaled(15))
                    listOf("en-IN" to "Indian English", "en-US" to "American English", "en-GB" to "British English").forEach { (tag, name) ->
                        Row(
                            Modifier.fillMaxWidth().clickable { app.prefs.setEnglishAccent(tag) },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = accent == tag, onClick = { app.prefs.setEnglishAccent(tag) })
                            Text(name, fontSize = scaled(15))
                        }
                    }
                }
            }

            SectionTitle("Screen")
            Card {
                Column {
                    ToggleRow("Split screen", "Their half is shown upside down so they can read it facing you", split) { app.prefs.setSplitView(it) }
                    ToggleRow("Large text", "Bigger words for showing the screen to someone", large) { app.prefs.setLargeText(it) }
                    ToggleRow("Keep screen on while talking", "", keepOn) { app.prefs.setKeepScreenOn(it) }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
    picking?.let { code -> VoicePickerDialog(app, code) { picking = null } }
}

@Composable
fun ToggleRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 8.dp)) {
            Text(title, fontSize = scaled(16))
            if (subtitle.isNotBlank()) Text(subtitle, color = TextDim, fontSize = 13.sp)
        }
        Switch(checked = checked, onCheckedChange = onChange, colors = SwitchDefaults.colors(checkedTrackColor = Teal))
    }
}
