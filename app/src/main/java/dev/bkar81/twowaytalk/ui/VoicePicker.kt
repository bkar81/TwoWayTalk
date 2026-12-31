package dev.bkar81.twowaytalk.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.bkar81.twowaytalk.TwoWayApp
import dev.bkar81.twowaytalk.data.Languages
import dev.bkar81.twowaytalk.engine.PhoneVoiceInfo
import dev.bkar81.twowaytalk.engine.VoiceCatalog
import dev.bkar81.twowaytalk.engine.VoiceChoice

/** Lets the user pick which voice speaks one language, with a sample button for each. */
@Composable
fun VoicePickerDialog(app: TwoWayApp, lang: String, onDismiss: () -> Unit) {
    val language = Languages.byCode(lang)
    val context = androidx.compose.ui.platform.LocalContext.current
    val packStates by app.packs.states.collectAsState()
    val speaking by app.voiceOut.speaking.collectAsState()
    val saved by app.prefs.voiceChoicesRaw.collectAsState()
    var phoneVoices by remember { mutableStateOf<List<PhoneVoiceInfo>>(emptyList()) }
    // Read the list again when coming back from the install screen.
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current
    var resumed by remember { mutableStateOf(0) }
    androidx.compose.runtime.DisposableEffect(lifecycle) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) resumed++ }
        lifecycle.lifecycle.addObserver(obs)
        onDispose { lifecycle.lifecycle.removeObserver(obs) }
    }
    LaunchedEffect(lang, resumed) { phoneVoices = app.voiceOut.phone.voices(language.locale) }

    val current = remember(saved, packStates) { app.prefs.voiceChoice(lang) }
    val effective = remember(saved, packStates) { app.voiceOut.choiceFor(lang) }
    val sample = Languages.sample(lang) ?: language.nativeName

    @Composable
    fun Option(key: String, title: String, subtitle: String, selected: Boolean, choice: VoiceChoice, onSelect: () -> Unit) {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onSelect).padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RadioButton(selected = selected, onClick = onSelect)
            Column(Modifier.weight(1f)) {
                Text(title, fontSize = 15.sp)
                if (subtitle.isNotBlank()) Text(subtitle, color = TextDim, fontSize = 12.sp)
            }
            val sampleKey = "sample:$key"
            IconButton(onClick = {
                if (speaking == sampleKey) app.voiceOut.stop() else app.voiceOut.speak(sampleKey, sample, lang, choice)
            }) {
                Icon(if (speaking == sampleKey) Icons.Default.Stop else Icons.Default.PlayArrow, "Play a sample")
            }
        }
    }

    AlertDialog(
        onDismissRequest = { app.voiceOut.stop(); onDismiss() },
        containerColor = Surface1,
        title = { Text("Voice for ${language.englishName}") },
        text = {
            Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState())) {
                val installed = VoiceCatalog.forLang(lang).filter { packStates[it.packId]?.installed == true }
                if (installed.isEmpty()) {
                    Text(
                        if (VoiceCatalog.forLang(lang).isEmpty()) "No free natural voice exists for this language yet, so the phone's own voice is used."
                        else "Download a natural voice in Language packs to choose it here.",
                        color = TextDim, fontSize = 13.sp, modifier = Modifier.padding(bottom = 8.dp),
                    )
                }
                installed.forEach { v ->
                    Option(v.key, v.label, "Offline · Licence: ${v.pack.licence}",
                        selected = effective is VoiceChoice.Natural && effective.voice.key == v.key,
                        choice = VoiceChoice.Natural(v)) { app.prefs.setVoiceChoice(lang, "natural:${v.key}") }
                }
                Option("phone-default", "Phone voice (automatic)",
                    "Uses the best ${language.englishName} voice installed in ${app.voiceOut.phone.engineLabel(language.locale)}" +
                        (phoneVoices.firstOrNull { it.auto }?.let { ": " + it.label.substringBefore(" ·") } ?: ""),
                    selected = effective is VoiceChoice.Phone && (effective.voiceName == null),
                    choice = VoiceChoice.Phone(null)) { app.prefs.setVoiceChoice(lang, "phone:") }
                phoneVoices.forEach { v ->
                    Option("phone-${v.name}", v.label, if (v.auto) "Picked automatically" else "",
                        selected = effective is VoiceChoice.Phone && effective.voiceName == v.name,
                        choice = VoiceChoice.Phone(v.name)) { app.prefs.setVoiceChoice(lang, "phone:${v.name}") }
                }
                if (phoneVoices.isNotEmpty()) {
                    Text(
                        "Android does not say which phone voices are male or female, so play each sample to choose.",
                        color = TextDim, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp),
                    )
                }
                Text(
                    "Better phone voices: open the install screen, pick ${language.englishName}, then download the voices it offers.",
                    color = TextDim, fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp),
                )
                TextButton(onClick = {
                    installPhoneVoice(context, app.voiceOut.phone.enginePackageFor(language.locale))
                }) { Text("Install better voices") }
                if (current != null) {
                    TextButton(onClick = { app.prefs.setVoiceChoice(lang, null) }) { Text("Reset to automatic") }
                }
            }
        },
        confirmButton = { TextButton(onClick = { app.voiceOut.stop(); onDismiss() }) { Text("Done") } },
    )
}
