package dev.bkar81.twowaytalk

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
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

    fun setKeepScreenOn(on: Boolean) {
        if (on) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val app = application as TwoWayApp
        setContent {
            val large by app.prefs.largeText.collectAsState()
            TwoWayTheme {
                CompositionLocalProvider(LocalTextScale provides if (large) 1.45f else 1f) {
                    Box(Modifier.fillMaxSize().background(Bg)) { AppNav(app, this@MainActivity) }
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
private fun AppNav(app: TwoWayApp, activity: MainActivity) {
    val stack = remember { mutableStateListOf(Screen.HOME) }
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
