package dev.bkar81.twowaytalk.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.speech.tts.TextToSpeech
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import dev.bkar81.twowaytalk.TwoWayApp
import dev.bkar81.twowaytalk.data.Languages
import dev.bkar81.twowaytalk.engine.ListenStatus
import dev.bkar81.twowaytalk.engine.PhoneLangStatus
import dev.bkar81.twowaytalk.engine.TranslateEngine
import dev.bkar81.twowaytalk.engine.VoiceCatalog
import dev.bkar81.twowaytalk.engine.VoicePack
import dev.bkar81.twowaytalk.engine.PackKind
import kotlinx.coroutines.launch

@Composable
fun PacksScreen(app: TwoWayApp, onBack: () -> Unit) {
    val context = LocalContext.current
    val my by app.prefs.myLang.collectAsState()
    val their by app.prefs.theirLang.collectAsState()
    val downloaded by app.translate.downloaded.collectAsState()
    var extra by remember { mutableStateOf(listOf<String>()) }
    var adding by remember { mutableStateOf(false) }
    var refreshTick by remember { mutableIntStateOf(0) }
    val lifecycle = LocalLifecycleOwner.current

    // Re-check when coming back from the phone's settings.
    LaunchedEffect(Unit) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            app.translate.refresh(); app.packs.refresh(); refreshTick++
        }
    }

    val featured = listOf("ta", "hi", "en", "te", "kn", "fr", "de")
    val langs = (listOf(my, their) + featured + downloaded + extra).distinct()

    Column(Modifier.fillMaxSize()) {
        TopBar("Language packs", onBack = onBack) {
            IconButton(onClick = { adding = true }) { Icon(Icons.Default.Add, "Add a language") }
        }
        LazyColumn(
            Modifier.fillMaxSize().padding(horizontal = 16.dp).windowInsetsPadding(WindowInsets.navigationBars),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Text(
                    "Download each pack once with internet. After that, translation and natural voices work offline. " +
                        "Listening uses the phone's own offline speech pack where the phone has one.",
                    color = TextDim, fontSize = scaled(14),
                )
            }
            items(langs, key = { it }) { code ->
                LangPackCard(app, code, isPair = code == my || code == their, refreshTick = refreshTick)
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    if (adding) {
        LanguagePickerDialog("Add a language", downloaded, onPick = { extra = extra + it.code; adding = false }, onDismiss = { adding = false })
    }
}

@Composable
private fun LangPackCard(app: TwoWayApp, code: String, isPair: Boolean, refreshTick: Int) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lang = Languages.byCode(code)
    val downloaded by app.translate.downloaded.collectAsState()
    val downloading by app.translate.downloading.collectAsState()
    val packStates by app.packs.states.collectAsState()
    var listen by remember { mutableStateOf<ListenStatus?>(null) }
    var phone by remember { mutableStateOf<PhoneLangStatus?>(null) }
    var translateError by remember { mutableStateOf<String?>(null) }
    var picking by remember { mutableStateOf(false) }
    val accent = app.prefs.englishAccent.collectAsState().value
    val tag = Languages.listeningTag(lang, accent)

    LaunchedEffect(code, refreshTick, accent) {
        listen = app.speechIn.status(tag)
        phone = app.voiceOut.phone.status(lang.locale)
    }

    val trReady = code in downloaded
    val naturals = VoiceCatalog.packsForLang(code)
    val naturalReady = naturals.any { packStates[it.id]?.installed == true }
    // Only count listening as missing when the phone says a pack can be fetched or the language can't be heard.
    val listenOk = listen !in setOf(ListenStatus.OFFLINE_CAN_DOWNLOAD, ListenStatus.NOT_SUPPORTED, ListenStatus.NO_RECOGNIZER)
    val speakOk = naturalReady || phone == PhoneLangStatus.READY

    Card {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(lang.label, fontWeight = FontWeight.SemiBold, fontSize = scaled(18))
                    if (isPair) Text("In your current pair", color = Teal, fontSize = 12.sp)
                }
                val missing = listOf(!trReady, !listenOk, !speakOk).count { it }
                when {
                    missing == 0 && listen == ListenStatus.OFFLINE_READY -> Pill("Ready offline", Good)
                    missing == 0 -> Pill("Ready", Good)
                    else -> Pill("$missing missing", Amber)
                }
            }
            Spacer(Modifier.height(10.dp))

            // Translation
            PackRow("Translation", if (trReady) "On this phone" else "Not downloaded · about ${TranslateEngine.PACK_SIZE_MB} MB", trReady) {
                when {
                    code == "en" -> Text("Built in", color = TextDim, fontSize = 13.sp)
                    code in downloading -> CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                    trReady -> TextButton(onClick = { scope.launch { app.translate.delete(code) } }) { Text("Delete") }
                    else -> OutlinedButton(onClick = {
                        translateError = null
                        scope.launch {
                            app.translate.download(code).onFailure { translateError = "Download failed. Check the internet and try again." }
                        }
                    }) { Text("Download") }
                }
            }
            translateError?.let { Text(it, color = Danger, fontSize = 12.sp) }

            HorizontalDivider(Modifier.padding(vertical = 8.dp))

            // Listening
            val (listenText, listenGood) = when (listen) {
                null -> "Checking…" to false
                ListenStatus.OFFLINE_READY -> "Works offline on this phone" to true
                ListenStatus.OFFLINE_DOWNLOADING -> "The phone is downloading its offline pack" to false
                ListenStatus.OFFLINE_CAN_DOWNLOAD -> "Needs internet until you get the phone's offline pack" to false
                ListenStatus.ONLINE_ONLY -> "Works with internet. This phone has no offline pack for it" to false
                ListenStatus.NOT_SUPPORTED -> "This phone can't listen in this language. Typing still works" to false
                ListenStatus.UNKNOWN -> "Works with internet. This phone can't tell the app if it also works offline" to false
                ListenStatus.NO_RECOGNIZER -> "No speech service on this phone. Typing still works" to false
            }
            PackRow("Listening", listenText, listenGood) {
                when (listen) {
                    ListenStatus.OFFLINE_CAN_DOWNLOAD -> OutlinedButton(onClick = {
                        if (!app.speechIn.downloadOffline(tag)) openVoiceSettings(context)
                    }) { Text("Get") }
                    ListenStatus.OFFLINE_READY, ListenStatus.OFFLINE_DOWNLOADING, null -> {}
                    else -> TextButton(onClick = { openVoiceSettings(context) }) { Text("Phone settings") }
                }
            }

            HorizontalDivider(Modifier.padding(vertical = 8.dp))

            // Speaking
            Text("Speaking", fontWeight = FontWeight.Medium, fontSize = scaled(15))
            if (naturals.isEmpty()) {
                Text("No free natural voice exists for this language yet, so the phone's own voice speaks it.", color = TextDim, fontSize = 13.sp)
            }
            naturals.forEach { p -> NaturalRow(app, p, code) }
            val phoneText = when (phone) {
                null -> "Checking…"
                PhoneLangStatus.READY -> "Phone voice is ready (backup)"
                PhoneLangStatus.MISSING_DATA -> "Phone voice data is not installed"
                PhoneLangStatus.NOT_SUPPORTED -> "The phone's speech engine has no voice for this language"
                PhoneLangStatus.NO_ENGINE -> "No speech engine on this phone"
            }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
                Text(phoneText, color = if (phone == PhoneLangStatus.READY) TextMain else TextDim, fontSize = 13.sp, modifier = Modifier.weight(1f))
                if (phone == PhoneLangStatus.MISSING_DATA || phone == PhoneLangStatus.NOT_SUPPORTED) {
                    TextButton(onClick = { installPhoneVoice(context, app.voiceOut.phone.enginePackageFor(lang.locale)) }) { Text("Install") }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { picking = true }) { Text("Choose voice · ${app.voiceOut.describe(code)}") }
            }
        }
    }
    if (picking) VoicePickerDialog(app, code) { picking = false }
}

@Composable
private fun PackRow(title: String, detail: String, good: Boolean, action: @Composable () -> Unit) {
    // Short details sit beside their button; long ones go above it so they don't wrap word by word.
    if (detail.length <= 34) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Medium, fontSize = scaled(15))
                Text(detail, color = if (good) Good else TextDim, fontSize = 13.sp)
            }
            action()
        }
    } else {
        Column(Modifier.fillMaxWidth()) {
            Text(title, fontWeight = FontWeight.Medium, fontSize = scaled(15))
            Text(detail, color = if (good) Good else TextDim, fontSize = 13.sp)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { action() }
        }
    }
}

@Composable
private fun NaturalRow(app: TwoWayApp, p: VoicePack, lang: String) {
    val states by app.packs.states.collectAsState()
    val st = states[p.id]
    Column(Modifier.fillMaxWidth().padding(top = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                val voices = VoiceCatalog.forLang(lang).filter { it.packId == p.id }
                Text(voices.joinToString(", ") { "${it.name} (${it.gender}" + (if (it.accent.isNotBlank()) ", ${it.accent}" else "") + ")" } +
                    (if (p.kind == PackKind.KOKORO) " · Kokoro pack, also speaks English, Hindi and French" else ""), fontSize = scaled(14))
                Text(
                    (if (st?.installed == true) "On this phone" else "About ${p.sizeMb} MB") + " · Licence: ${p.licence}",
                    color = if (st?.installed == true) Good else TextDim, fontSize = 12.sp,
                )
            }
            when {
                st?.progress != null -> TextButton(onClick = { app.packs.cancel(p) }) { Text("Cancel") }
                st?.installed == true -> TextButton(onClick = { app.voiceOut.stop(); app.voiceOut.natural.unload(); app.packs.delete(p) }) { Text("Delete") }
                else -> OutlinedButton(onClick = { app.packs.download(p) }) { Text("Download") }
            }
        }
        st?.progress?.let { pr ->
            LinearProgressIndicator(progress = { pr }, modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
            Text(st.stage, color = TextDim, fontSize = 11.sp)
        }
        st?.error?.let { Text(it, color = Danger, fontSize = 12.sp) }
    }
}

fun openVoiceSettings(context: Context) {
    val intents = listOf(
        Intent(Settings.ACTION_VOICE_INPUT_SETTINGS),
        Intent(Settings.ACTION_INPUT_METHOD_SETTINGS),
        Intent(Settings.ACTION_SETTINGS),
    )
    for (i in intents) {
        try { context.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return } catch (e: ActivityNotFoundException) {}
    }
}

fun installPhoneVoice(context: Context, enginePackage: String? = null) {
    try {
        val i = Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (enginePackage != null) i.setPackage(enginePackage)
        try { context.startActivity(i) } catch (e: ActivityNotFoundException) {
            if (enginePackage == null) throw e
            context.startActivity(i.setPackage(null))
        }
    } catch (e: ActivityNotFoundException) {
        try { context.startActivity(Intent("com.android.settings.TTS_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        catch (e: ActivityNotFoundException) { toast(context, "Open the phone's Settings > Text-to-speech to add voices.") }
    }
}
