package dev.bkar81.twowaytalk.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material.icons.filled.ViewStream
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.bkar81.twowaytalk.MainActivity
import dev.bkar81.twowaytalk.Screen
import dev.bkar81.twowaytalk.TwoWayApp
import dev.bkar81.twowaytalk.data.HistoryStore
import dev.bkar81.twowaytalk.data.Languages
import dev.bkar81.twowaytalk.data.Line
import dev.bkar81.twowaytalk.data.Speaker
import dev.bkar81.twowaytalk.engine.HearEvent
import dev.bkar81.twowaytalk.engine.TranslateEngine
import kotlinx.coroutines.launch

@Composable
fun ConversationScreen(app: TwoWayApp, activity: MainActivity, onBack: () -> Unit, onOpen: (Screen) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val my by app.prefs.myLang.collectAsState()
    val their by app.prefs.theirLang.collectAsState()
    val split by app.prefs.splitView.collectAsState()
    val large by app.prefs.largeText.collectAsState()
    val keepOn by app.prefs.keepScreenOn.collectAsState()
    val all by app.history.lines.collectAsState()
    val speakingKey by app.voiceOut.speaking.collectAsState()
    val voiceError by app.voiceOut.lastError.collectAsState()
    val readyPacks by app.translate.downloaded.collectAsState()

    var session by rememberSaveable { mutableStateOf(app.demoSession ?: System.currentTimeMillis()) }
    val lines = remember(all, session) { all.filter { it.session == session } }

    var listening by remember { mutableStateOf<Speaker?>(null) }
    var partial by remember { mutableStateOf("") }
    var level by remember { mutableFloatStateOf(0f) }
    var busy by remember { mutableStateOf<Speaker?>(null) }
    var typing by remember { mutableStateOf<Speaker?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var missingPacks by remember { mutableStateOf(false) }
    var phoneTypingFor by remember { mutableStateOf<Speaker?>(null) }
    var theirHint by remember { mutableStateOf<String?>(null) }
    var menu by remember { mutableStateOf(false) }
    var sharing by remember { mutableStateOf<Line?>(null) }
    var pickingFor by remember { mutableStateOf<Speaker?>(null) }
    var offerRedo by remember { mutableStateOf(false) }

    DisposableEffect(keepOn) {
        activity.setKeepScreenOn(keepOn)
        onDispose { activity.setKeepScreenOn(false) }
    }
    DisposableEffect(Unit) {
        onDispose { app.speechIn.cancel(); app.voiceOut.stop() }
    }
    LaunchedEffect(my, their) {
        app.translate.refresh()
        app.voiceOut.warmUp(their)
        // The hint on their half, in their own language when the translation pack is on the phone.
        theirHint = runCatching { app.translate.translate(THEIR_HINT, "en", their) }.getOrNull()
    }
    LaunchedEffect(voiceError) {
        voiceError?.let { toast(context, it); app.voiceOut.clearError() }
    }

    fun langOf(s: Speaker) = if (s == Speaker.ME) my else their
    fun otherOf(s: Speaker) = if (s == Speaker.ME) their else my

    fun process(speaker: Speaker, text: String, typed: Boolean, heardLang: String? = null) {
        val from = heardLang ?: langOf(speaker)
        val to = otherOf(speaker)
        busy = speaker
        message = null
        missingPacks = false
        phoneTypingFor = null
        offerRedo = false
        scope.launch {
            try {
                val translated = if (from == to) text.trim() else app.translate.translate(text.trim(), from, to)
                val now = System.currentTimeMillis()
                val line = Line(now, now, session, speaker, from, to, text.trim(), translated, typed)
                app.history.add(line)
                if (app.prefs.autoSpeak.value) app.voiceOut.speak(line.id.toString(), translated, to)
            } catch (e: TranslateEngine.MissingPackException) {
                missingPacks = true
                message = "The translation pack for " + e.langs.joinToString(" and ") { Languages.byCode(it).englishName } +
                    " is not on this phone yet. Download it once in Language packs (about 30 MB)."
            } catch (e: Exception) {
                message = "Translation failed: ${e.message ?: "unknown error"}"
            } finally {
                busy = null
            }
        }
    }

    fun onMic(speaker: Speaker) {
        if (listening == speaker) { app.speechIn.stop(); return }
        app.voiceOut.stop()
        app.speechIn.cancel()
        typing = null
        message = null
        activity.withMic {
            listening = speaker
            partial = ""
            val accentTag = app.prefs.englishAccent.value
            val speakerLang = langOf(speaker)
            val tag = Languages.listeningTag(Languages.byCode(speakerLang), accentTag)
            // Auto-pick: also listen for English, and use whichever the phone says was spoken.
            val also = if (app.prefs.autoEnglish.value && speakerLang != "en") accentTag else null
            app.speechIn.start(tag, app.prefs.preferOfflineListening.value, also) { ev ->
                when (ev) {
                    is HearEvent.Partial -> partial = ev.text
                    is HearEvent.Level -> level = ((ev.rms + 2f) / 12f).coerceIn(0f, 1f)
                    is HearEvent.Final -> {
                        listening = null; partial = ""; level = 0f
                        val heard = if (also != null) heardLangCode(ev.detectedTag, speakerLang) else null
                        process(speaker, ev.text, false, heard)
                    }
                    is HearEvent.Error -> {
                        listening = null; partial = ""; level = 0f; message = ev.message
                        phoneTypingFor = if (ev.canUsePhoneScreen) speaker else null
                    }
                    HearEvent.Ready -> {}
                }
            }
        }
    }

    /** Say a line again: its original words in the speaker's language, or the translation. */
    fun replay(line: Line, original: Boolean) {
        val key = "${line.id}:" + if (original) "o" else "t"
        if (speakingKey == key) { app.voiceOut.stop(); return }
        if (original) app.voiceOut.speak(key, line.original, line.fromLang)
        else app.voiceOut.speak(key, line.translated, line.toLang)
    }

    fun changeLang(who: Speaker, code: String) {
        if (who == Speaker.ME) app.prefs.setPair(code, if (code == their) my else their)
        else app.prefs.setPair(if (code == my) their else my, code)
        // If that person spoke last, offer to hear the last line again in the new language.
        val last = lines.lastOrNull()
        val samePerson = last != null && last.speaker == who
        offerRedo = samePerson
        message = if (samePerson) "Language changed to ${Languages.byCode(code).englishName}. Say the last line again?" else null
        missingPacks = false; phoneTypingFor = null
    }

    fun redoLast() {
        val last = lines.lastOrNull() ?: return
        offerRedo = false; message = null
        app.voiceOut.stop()
        app.history.delete(last.id)
        if (last.typed) { app.speechIn.cancel(); listening = null; typing = last.speaker } else onMic(last.speaker)
    }

    val state = PanelState(
        lines = lines, listening = listening, partial = partial, level = level, busy = busy, typing = typing,
        speakingKey = speakingKey, large = large,
    )
    val actions = PanelActions(
        onMic = ::onMic,
        onType = { s -> app.speechIn.cancel(); listening = null; typing = if (typing == s) null else s },
        onSend = { s, text -> typing = null; if (text.isNotBlank()) process(s, text, true) },
        onReplay = ::replay,
        onCopy = { l -> copyText(context, "${l.original}\n${l.translated}") },
        onShare = { l -> sharing = l },
        onPickLang = { s -> pickingFor = s },
    )

    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.navigationBars).imePadding()) {
        TopBar(
            "${Languages.byCode(my).englishName} ⇄ ${Languages.byCode(their).englishName}",
            onBack = onBack,
        ) {
            IconButton(onClick = { app.prefs.swap() }) { Icon(Icons.Default.SwapVert, "Swap languages") }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "More") }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(
                        text = { Text(if (split) "Single view" else "Split view") },
                        leadingIcon = { Icon(if (split) Icons.Default.ViewStream else Icons.Default.ViewAgenda, null) },
                        onClick = { menu = false; app.prefs.setSplitView(!split) },
                    )
                    DropdownMenuItem(
                        text = { Text(if (large) "Normal text" else "Large text") },
                        leadingIcon = { Icon(Icons.Default.TextFields, null, tint = if (large) Teal else TextMain) },
                        onClick = { menu = false; app.prefs.setLargeText(!large) },
                    )
                    DropdownMenuItem(text = { Text("Redo last line") }, enabled = lines.isNotEmpty() && busy == null, onClick = {
                        menu = false; redoLast()
                    })
                    DropdownMenuItem(text = { Text("New conversation") }, onClick = {
                        menu = false; app.voiceOut.stop(); session = System.currentTimeMillis()
                    })
                    DropdownMenuItem(text = { Text("Share this conversation") }, enabled = lines.isNotEmpty(), onClick = {
                        menu = false; shareText(context, HistoryStore.asText(lines))
                    })
                    DropdownMenuItem(text = { Text("Clear this conversation") }, enabled = lines.isNotEmpty(), onClick = {
                        menu = false; app.voiceOut.stop(); app.history.deleteSession(session); session = System.currentTimeMillis()
                    })
                    DropdownMenuItem(text = { Text("History") }, onClick = { menu = false; onOpen(Screen.HISTORY) })
                    DropdownMenuItem(text = { Text("Language packs") }, onClick = { menu = false; onOpen(Screen.PACKS) })
                    DropdownMenuItem(text = { Text("Settings") }, onClick = { menu = false; onOpen(Screen.SETTINGS) })
                }
            }
        }

        val banner: @Composable () -> Unit = {
            message?.let { m ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Surface2)
                        .padding(start = 14.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(m, fontSize = scaled(14), modifier = Modifier.weight(1f))
                    if (missingPacks) TextButton(onClick = { onOpen(Screen.PACKS) }) { Text("Get") }
                    if (offerRedo) TextButton(onClick = { redoLast() }) { Text("Redo last line") }
                    phoneTypingFor?.let { who ->
                        TextButton(onClick = {
                            val tag = Languages.listeningTag(Languages.byCode(langOf(who)), app.prefs.englishAccent.value)
                            message = null; phoneTypingFor = null
                            val ok = activity.startPhoneVoiceTyping(tag) { text -> if (!text.isNullOrBlank()) process(who, text, false) }
                            if (!ok) message = "Mic: this phone has no voice typing screen. Use the keyboard button to type."
                        }) { Text("Phone voice typing") }
                    }
                    IconButton(onClick = { message = null; offerRedo = false }) { Icon(Icons.Default.Close, "Dismiss") }
                }
            }
        }

        if (split) {
            Box(Modifier.weight(1f).rotate(180f)) {
                PersonPanel(Speaker.THEM, their, my, Amber, state, actions, app.voiceOut.describe(their), theirHint)
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFF2A323D)))
            banner()
            Box(Modifier.weight(1f)) {
                PersonPanel(Speaker.ME, my, their, Teal, state, actions, app.voiceOut.describe(my), null)
            }
        } else {
            Box(Modifier.weight(1f)) { SingleView(my, their, state, actions) }
            banner()
            SingleBottomBar(my, their, state, actions)
        }
    }

    sharing?.let { l -> ShareLineDialog(app, l) { sharing = null } }
    pickingFor?.let { who ->
        LanguagePickerDialog(
            title = if (who == Speaker.ME) "I speak" else "They speak",
            ready = readyPacks,
            onPick = { lang -> pickingFor = null; changeLang(who, lang.code) },
            onDismiss = { pickingFor = null },
        )
    }
}

/** Maps the language the phone heard (like "en-US") to the speaker's language or English. */
private fun heardLangCode(detected: String?, speakerLang: String): String? {
    if (detected.isNullOrBlank()) return null
    val code = java.util.Locale.forLanguageTag(detected.replace('_', '-')).language
    return when (code) {
        "en" -> "en"
        speakerLang -> speakerLang
        else -> null
    }
}

private const val THEIR_HINT = "Tap the microphone and speak. I will hear it in my language."

private data class PanelState(
    val lines: List<Line>,
    val listening: Speaker?,
    val partial: String,
    val level: Float,
    val busy: Speaker?,
    val typing: Speaker?,
    val speakingKey: String?,
    val large: Boolean,
)

private class PanelActions(
    val onMic: (Speaker) -> Unit,
    val onType: (Speaker) -> Unit,
    val onSend: (Speaker, String) -> Unit,
    val onReplay: (Line, Boolean) -> Unit,
    val onCopy: (Line) -> Unit,
    val onShare: (Line) -> Unit,
    val onPickLang: (Speaker) -> Unit,
)

/** One person's half of the split screen, all in that person's language. */
@Composable
private fun PersonPanel(
    owner: Speaker, lang: String, otherLang: String, accent: Color,
    s: PanelState, a: PanelActions, voiceLabel: String, hint: String?,
) {
    val listState = rememberLazyListState()
    val shown = s.lines.asReversed()
    LaunchedEffect(s.lines.size) { if (s.lines.isNotEmpty()) listState.animateScrollToItem(0) }

    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).clickable { a.onPickLang(owner) }.padding(vertical = 4.dp, horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(Languages.byCode(lang).label, color = accent, fontWeight = FontWeight.SemiBold, fontSize = scaled(15))
                Icon(Icons.Default.ArrowDropDown, "Change language", tint = accent)
            }
            Text(voiceLabel, color = TextDim, fontSize = 11.sp)
        }
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            state = listState,
            reverseLayout = true,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (s.listening != null && s.listening != owner) {
                item(key = "other-listening") {
                    Text("Listening to the other person…", color = TextDim, fontStyle = FontStyle.Italic, fontSize = scaled(15), modifier = Modifier.padding(8.dp))
                }
            }
            if (s.busy != null) {
                item(key = "busy") { Text("Translating…", color = TextDim, fontStyle = FontStyle.Italic, fontSize = scaled(15), modifier = Modifier.padding(8.dp)) }
            }
            items(shown, key = { it.id }) { line ->
                val mine = line.speaker == owner
                // Each half shows a line in its owner's language: their own words, or the translation for them.
                val main = if (mine) line.original else line.translated
                val sub = if (mine) line.translated else line.original
                Bubble(
                    main = main, sub = sub, mine = mine, accent = accent,
                    speaking = s.speakingKey == "${line.id}:" + (if (mine) "o" else "t") || (!mine && s.speakingKey == line.id.toString()),
                    onTap = { a.onReplay(line, mine) }, onCopy = { a.onCopy(line) }, onShare = { a.onShare(line) },
                )
            }
            if (shown.isEmpty() && s.listening == null) {
                item(key = "hint") {
                    Text(
                        if (owner == Speaker.ME) "Tap the mic and speak ${Languages.byCode(lang).englishName}."
                        else hint ?: "${Languages.byCode(lang).nativeName}: tap the mic and speak.",
                        color = TextDim, fontSize = scaled(16), modifier = Modifier.padding(12.dp),
                    )
                }
            }
        }
        if (s.listening == owner) {
            Text(
                s.partial.ifBlank { "Listening…" }, fontSize = scaled(19), color = TextMain, fontStyle = FontStyle.Italic,
                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
            )
        }
        if (s.typing == owner) {
            TypeBox(accent, Languages.byCode(lang).nativeName) { a.onSend(owner, it) }
        }
        Row(
            Modifier.fillMaxWidth().padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            IconButton(onClick = { a.onType(owner) }) {
                Icon(Icons.Default.Keyboard, "Type instead", tint = if (s.typing == owner) accent else TextDim)
            }
            MicButton(
                active = s.listening == owner, level = s.level, busy = s.busy == owner, color = accent,
                size = if (s.large) 92.dp else 80.dp, onClick = { a.onMic(owner) },
            )
            val last = s.lines.lastOrNull()
            IconButton(onClick = { last?.let { a.onReplay(it, it.speaker == owner) } }, enabled = last != null) {
                Icon(Icons.AutoMirrored.Filled.VolumeUp, "Say the last line again", tint = TextDim)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Bubble(
    main: String, sub: String, mine: Boolean, accent: Color, speaking: Boolean,
    onTap: () -> Unit, onCopy: () -> Unit, onShare: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth(), contentAlignment = if (mine) Alignment.CenterEnd else Alignment.CenterStart) {
        Column(
            Modifier
                .widthIn(max = 340.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(if (mine) Surface2 else Surface1)
                .border(1.dp, if (speaking) accent else if (mine) Color.Transparent else accent.copy(alpha = 0.25f), RoundedCornerShape(18.dp))
                .combinedClickable(onClick = onTap, onLongClick = { menu = true })
                .padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            Text(main, fontSize = scaled(if (mine) 17 else 21), fontWeight = if (mine) FontWeight.Normal else FontWeight.Medium, color = TextMain)
            if (sub.isNotBlank() && sub != main) {
                Spacer(Modifier.height(4.dp))
                Text(sub, fontSize = scaled(13), color = TextDim)
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text("Say again") }, onClick = { menu = false; onTap() })
                DropdownMenuItem(text = { Text("Copy") }, onClick = { menu = false; onCopy() })
                DropdownMenuItem(text = { Text("Share voice or text") }, onClick = { menu = false; onShare() })
            }
        }
    }
}

@Composable
private fun TypeBox(accent: Color, langName: String, onSend: (String) -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = text, onValueChange = { text = it },
            placeholder = { Text("Type in $langName") },
            modifier = Modifier.weight(1f),
            maxLines = 4,
        )
        IconButton(onClick = { onSend(text); text = "" }, enabled = text.isNotBlank()) {
            Icon(Icons.AutoMirrored.Filled.Send, "Translate", tint = accent)
        }
    }
}

@Composable
fun MicButton(active: Boolean, level: Float, busy: Boolean, color: Color, size: Dp, onClick: () -> Unit) {
    val pulse by animateFloatAsState(if (active) 1f + level * 0.18f else 1f, label = "mic")
    Box(
        Modifier
            .size(size)
            .scale(pulse)
            .clip(CircleShape)
            .background(if (active) color else Surface2)
            .border(2.dp, color, CircleShape)
            .combinedClickableCompat(onClick),
        contentAlignment = Alignment.Center,
    ) {
        when {
            busy -> CircularProgressIndicator(color = color, modifier = Modifier.size(size / 2))
            active -> Icon(Icons.Default.Stop, "Stop listening", tint = Bg, modifier = Modifier.size(size / 2))
            else -> Icon(Icons.Default.Mic, "Speak", tint = color, modifier = Modifier.size(size / 2))
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
private fun Modifier.combinedClickableCompat(onClick: () -> Unit) = this.combinedClickable(onClick = onClick)

/** One list for both people, with a mic for each at the bottom. */
@Composable
private fun SingleView(my: String, their: String, s: PanelState, a: PanelActions) {
    val listState = rememberLazyListState()
    val shown = s.lines.asReversed()
    LaunchedEffect(s.lines.size) { if (s.lines.isNotEmpty()) listState.animateScrollToItem(0) }
    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 12.dp),
        state = listState, reverseLayout = true, verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (s.listening != null) {
            item(key = "partial") {
                Text(
                    s.partial.ifBlank { "Listening…" }, fontSize = scaled(19), fontStyle = FontStyle.Italic,
                    color = if (s.listening == Speaker.ME) Teal else Amber, modifier = Modifier.padding(8.dp),
                )
            }
        }
        if (s.busy != null) item(key = "busy") { Text("Translating…", color = TextDim, fontStyle = FontStyle.Italic, modifier = Modifier.padding(8.dp)) }
        items(shown, key = { it.id }) { line ->
            val mine = line.speaker == Speaker.ME
            val accent = if (mine) Teal else Amber
            Box(Modifier.fillMaxWidth(), contentAlignment = if (mine) Alignment.CenterEnd else Alignment.CenterStart) {
                Column(
                    Modifier
                        .widthIn(max = 360.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(Surface1)
                        .border(1.dp, accent.copy(alpha = if (s.speakingKey?.startsWith(line.id.toString()) == true) 1f else 0.3f), RoundedCornerShape(18.dp))
                        .padding(14.dp),
                ) {
                    Text(line.original, fontSize = scaled(15), color = TextDim)
                    Spacer(Modifier.height(4.dp))
                    Text(line.translated, fontSize = scaled(20), fontWeight = FontWeight.Medium)
                    Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                        IconButton(onClick = { a.onReplay(line, false) }) { Icon(Icons.AutoMirrored.Filled.VolumeUp, "Say again", tint = accent) }
                        IconButton(onClick = { a.onCopy(line) }) { Icon(Icons.Default.ContentCopy, "Copy", tint = TextDim) }
                        IconButton(onClick = { a.onShare(line) }) { Icon(Icons.Default.Share, "Share", tint = TextDim) }
                    }
                }
            }
        }
        if (shown.isEmpty() && s.listening == null) {
            item(key = "hint") {
                Text(
                    "Tap your mic to speak ${Languages.byCode(my).englishName}. " +
                        "The other person taps theirs to speak ${Languages.byCode(their).englishName}.",
                    color = TextDim, fontSize = scaled(16), modifier = Modifier.padding(12.dp),
                )
            }
        }
    }
}

@Composable
private fun SingleBottomBar(my: String, their: String, s: PanelState, a: PanelActions) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        s.typing?.let { who ->
            TypeBox(if (who == Speaker.ME) Teal else Amber, Languages.byCode(if (who == Speaker.ME) my else their).nativeName) { a.onSend(who, it) }
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            SideMic(Speaker.ME, my, Teal, s, a)
            SideMic(Speaker.THEM, their, Amber, s, a)
        }
    }
}

@Composable
private fun SideMic(who: Speaker, lang: String, color: Color, s: PanelState, a: PanelActions) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MicButton(s.listening == who, s.level, s.busy == who, color, if (s.large) 84.dp else 72.dp) { a.onMic(who) }
            Spacer(Modifier.width(4.dp))
            IconButton(onClick = { a.onType(who) }) { Icon(Icons.Default.Keyboard, "Type instead", tint = if (s.typing == who) color else TextDim) }
        }
        Row(
            Modifier.clip(RoundedCornerShape(10.dp)).clickable { a.onPickLang(who) }.padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(Languages.byCode(lang).nativeName, color = color, fontSize = scaled(14), fontWeight = FontWeight.Medium)
            Icon(Icons.Default.ArrowDropDown, "Change language", tint = color, modifier = Modifier.size(18.dp))
        }
    }
}
