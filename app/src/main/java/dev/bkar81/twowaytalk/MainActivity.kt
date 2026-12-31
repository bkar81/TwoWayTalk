package dev.bkar81.twowaytalk

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import dev.bkar81.twowaytalk.ui.AboutScreen
import dev.bkar81.twowaytalk.ui.Bg
import dev.bkar81.twowaytalk.ui.ConversationScreen
import dev.bkar81.twowaytalk.ui.HistoryScreen
import dev.bkar81.twowaytalk.ui.HomeScreen
import dev.bkar81.twowaytalk.ui.LocalTextScale
import dev.bkar81.twowaytalk.ui.PacksScreen
import dev.bkar81.twowaytalk.ui.SettingsScreen
import dev.bkar81.twowaytalk.ui.TwoWayTheme
import dev.bkar81.twowaytalk.ui.TextMain
import androidx.compose.material3.LocalContentColor

enum class Screen { HOME, CONVERSATION, PACKS, SETTINGS, HISTORY, ABOUT }

class MainActivity : ComponentActivity() {
    private var pendingMic: (() -> Unit)? = null

    private val micPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val action = pendingMic
        pendingMic = null
        if (granted) action?.invoke()
    }

    /** Runs [action] once the microphone may be used. Returns false if permission must be asked first. */
    fun withMic(action: () -> Unit) {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            action()
        } else {
            pendingMic = action
            micPermission.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    private var pendingVoiceTyping: ((String?) -> Unit)? = null

    private val voiceTyping = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val cb = pendingVoiceTyping
        pendingVoiceTyping = null
        val text = result.data?.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        cb?.invoke(if (result.resultCode == RESULT_OK) text else null)
    }

    /** Opens Android's own voice typing screen for [tag]. Returns false if the phone has none. */
    fun startPhoneVoiceTyping(tag: String, onResult: (String?) -> Unit): Boolean {
        val i = android.content.Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE, tag)
            putExtra(android.speech.RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        return try {
            pendingVoiceTyping = onResult
            voiceTyping.launch(i)
            true
        } catch (e: android.content.ActivityNotFoundException) {
            pendingVoiceTyping = null
            false
        }
    }

    fun setKeepScreenOn(on: Boolean) {
        if (on) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        val app = application as TwoWayApp
        // Debug builds only: open a screen directly and add sample lines, for automatic screenshots.
        val startScreen = if (BuildConfig.DEBUG) intent?.getStringExtra("open")?.let { n -> Screen.entries.firstOrNull { it.name == n } } else null
        if (BuildConfig.DEBUG && intent != null) {
            val i = intent
            if (i.getBooleanExtra("demo", false)) {
                if (app.history.lines.value.isEmpty()) DemoData.add(app)
                else app.demoSession = app.history.lines.value.last().session
            }
            if (i.hasExtra("split")) app.prefs.setSplitView(i.getBooleanExtra("split", true))
            if (i.hasExtra("large")) app.prefs.setLargeText(i.getBooleanExtra("large", false))
            i.getStringExtra("selftest")?.let { DemoData.selfTest(app, it.split(",").filter { s -> s.isNotBlank() }) }
        }
        setContent {
            val large by app.prefs.largeText.collectAsState()
            TwoWayTheme {
                CompositionLocalProvider(
                    LocalTextScale provides if (large) 1.45f else 1f,
                    LocalContentColor provides TextMain,
                ) {
                    Box(Modifier.fillMaxSize().background(Bg)) { AppNav(app, this@MainActivity, startScreen) }
                }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        val app = application as TwoWayApp
        app.speechIn.cancel()
        app.voiceOut.stop()
    }
}

@Composable
private fun AppNav(app: TwoWayApp, activity: MainActivity, start: Screen?) {
    val stack = remember { mutableStateListOf(Screen.HOME).also { if (start != null && start != Screen.HOME) it.add(start) } }
    val current = stack.last()
    val go: (Screen) -> Unit = { s -> if (stack.last() != s) stack.add(s) }
    val back: () -> Unit = { if (stack.size > 1) stack.removeAt(stack.size - 1) else activity.finish() }
    BackHandler(enabled = stack.size > 1) { back() }

    when (current) {
        Screen.HOME -> HomeScreen(app, onStart = { go(Screen.CONVERSATION) }, onOpen = go)
        Screen.CONVERSATION -> ConversationScreen(app, activity, onBack = back, onOpen = go)
        Screen.PACKS -> PacksScreen(app, onBack = back)
        Screen.SETTINGS -> SettingsScreen(app, onBack = back, onOpen = go)
        Screen.HISTORY -> HistoryScreen(app, onBack = back)
        Screen.ABOUT -> AboutScreen(onBack = back)
    }
}
