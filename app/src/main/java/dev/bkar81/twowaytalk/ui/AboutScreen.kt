package dev.bkar81.twowaytalk.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.bkar81.twowaytalk.BuildConfig
import dev.bkar81.twowaytalk.data.Languages
import dev.bkar81.twowaytalk.engine.VoiceCatalog

@Composable
fun AboutScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    Column(Modifier.fillMaxSize()) {
        TopBar("About", onBack = onBack)
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).windowInsetsPadding(WindowInsets.navigationBars),
        ) {
            Card {
                Column {
                    Text("TwoWay Talk", fontSize = scaled(24), fontWeight = FontWeight.SemiBold)
                    Text("Version ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})", color = TextDim, fontSize = 13.sp)
                    Spacer(Modifier.height(10.dp))
                    Text("Talk with anyone, each in your own language. Free, no ads, no account.", fontSize = scaled(15))
                    Spacer(Modifier.height(12.dp))
                    Text("BYK · All Rights Reserved", fontWeight = FontWeight.Medium, fontSize = scaled(15))
                    TextButton(onClick = {
                        val i = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:bkar.dev@gmail.com"))
                        runCatching { context.startActivity(i) }
                    }) { Text("bkar.dev@gmail.com") }
                }
            }
            SectionTitle("Privacy")
            Card {
                Text(
                    "No account, no ads and no tracking by this app. Your conversations are kept only on this phone. " +
                        "The internet is used only to download language packs and voices. " +
                        "Listening uses your phone's own speech service: if it has no offline pack for a language, that service may send your voice to its provider to turn it into text. " +
                        "Translation runs on the phone with Google ML Kit, which may send basic usage statistics to Google.",
                    fontSize = scaled(14),
                )
            }
            SectionTitle("Free engines and voices used")
            Card {
                Column {
                    Credit("Translation", "Google ML Kit on-device translation (free, Google terms)")
                    Credit("Listening", "Android's built-in speech recognizer")
                    Credit("Natural voices", "sherpa-onnx speech engine (Apache 2.0) with Kokoro and Piper voices")
                    Credit("Phone voices", "Android's built-in text-to-speech")
                    Credit("Unpacking", "Apache Commons Compress (Apache 2.0)")
                    Spacer(Modifier.height(8.dp))
                    VoiceCatalog.packs.forEach { p ->
                        val langs = VoiceCatalog.voices.filter { it.packId == p.id }.map { Languages.byCode(it.lang).englishName }.distinct().joinToString(", ")
                        Text(
                            "$langs: ${p.source}. Licence: ${p.licence}.",
                            color = TextDim, fontSize = 12.sp, modifier = Modifier.padding(vertical = 2.dp),
                        )
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun Credit(what: String, who: String) {
    Column(Modifier.padding(vertical = 4.dp)) {
        Text(what, fontWeight = FontWeight.Medium, fontSize = scaled(14))
        Text(who, color = TextDim, fontSize = 13.sp)
    }
}
