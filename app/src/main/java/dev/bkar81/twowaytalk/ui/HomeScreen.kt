package dev.bkar81.twowaytalk.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.bkar81.twowaytalk.Screen
import dev.bkar81.twowaytalk.TwoWayApp
import dev.bkar81.twowaytalk.data.Languages

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(app: TwoWayApp, onStart: () -> Unit, onOpen: (Screen) -> Unit) {
    val my by app.prefs.myLang.collectAsState()
    val their by app.prefs.theirLang.collectAsState()
    val recentRaw by app.prefs.recentPairsFlow.collectAsState()
    val ready by app.translate.downloaded.collectAsState()
    val packStates by app.packs.states.collectAsState()
    var picking by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) { app.translate.refresh(); app.packs.refresh() }

    val missing = listOf(my, their).distinct().filter { it !in ready }

    Column(Modifier.fillMaxSize()) {
        TopBar("TwoWay Talk", onBack = null) {
            IconButton(onClick = { onOpen(Screen.HISTORY) }) { Icon(Icons.Default.History, "History") }
            IconButton(onClick = { onOpen(Screen.PACKS) }) { Icon(Icons.Default.Download, "Language packs") }
            IconButton(onClick = { onOpen(Screen.SETTINGS) }) { Icon(Icons.Default.Settings, "Settings") }
            IconButton(onClick = { onOpen(Screen.ABOUT) }) { Icon(Icons.Default.Info, "About") }
        }
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .windowInsetsPadding(WindowInsets.navigationBars),
        ) {
            Spacer(Modifier.height(8.dp))
            Text("Speak your language. They hear theirs.", color = TextDim, fontSize = scaled(15))
            Spacer(Modifier.height(16.dp))

            LangBox("I speak", Languages.byCode(my).label, Teal) { picking = "my" }
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                IconButton(
                    onClick = { app.prefs.swap() },
                    modifier = Modifier
                        .padding(vertical = 6.dp)
                        .size(52.dp)
                        .clip(CircleShape)
                        .background(Surface2),
                ) { Icon(Icons.Default.SwapVert, "Swap languages", tint = TextMain) }
            }
            LangBox("They speak", Languages.byCode(their).label, Amber) { picking = "their" }

            Spacer(Modifier.height(20.dp))
            Button(
                onClick = { app.prefs.setPair(my, their); onStart() },
                modifier = Modifier.fillMaxWidth().height(64.dp),
                shape = RoundedCornerShape(20.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Teal, contentColor = Color(0xFF00201C)),
            ) {
                Icon(Icons.Default.Mic, null)
                Spacer(Modifier.width(10.dp))
                Text("Start talking", fontSize = scaled(19), fontWeight = FontWeight.SemiBold)
            }

            if (missing.isNotEmpty()) {
                Spacer(Modifier.height(14.dp))
                Card {
                    Column {
                        Text(
                            "To work without internet, download the translation pack for " +
                                missing.joinToString(" and ") { Languages.byCode(it).englishName } + " (about 30 MB each).",
                            fontSize = scaled(15),
                        )
                        TextButton(onClick = { onOpen(Screen.PACKS) }) { Text("Open language packs") }
                    }
                }
            } else {
                val noNatural = listOf(my, their).distinct().filter { l ->
                    dev.bkar81.twowaytalk.engine.VoiceCatalog.forLang(l).isNotEmpty() &&
                        dev.bkar81.twowaytalk.engine.VoiceCatalog.forLang(l).none { packStates[it.packId]?.installed == true }
                }
                if (noNatural.isNotEmpty()) {
                    Spacer(Modifier.height(14.dp))
                    Card {
                        Column {
                            Text(
                                "Natural voices are available for " + noNatural.joinToString(" and ") { Languages.byCode(it).englishName } +
                                    ". Until you download one, the phone's own voice is used.",
                                fontSize = scaled(15),
                            )
                            TextButton(onClick = { onOpen(Screen.PACKS) }) { Text("Get natural voices") }
                        }
                    }
                }
            }

            val recent = recentRaw.split(",").mapNotNull { p ->
                val a = p.split("|"); if (a.size == 2) a[0] to a[1] else null
            }.filter { it != (my to their) }
            if (recent.isNotEmpty()) {
                SectionTitle("Recent pairs")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    recent.forEach { (a, b) ->
                        Text(
                            "${Languages.byCode(a).englishName} ⇄ ${Languages.byCode(b).englishName}",
                            fontSize = scaled(14),
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(Surface1)
                                .clickable { app.prefs.setPair(a, b) }
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                        )
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    picking?.let { who ->
        LanguagePickerDialog(
            title = if (who == "my") "I speak" else "They speak",
            ready = ready,
            onPick = { lang ->
                if (who == "my") app.prefs.setPair(lang.code, if (lang.code == their) my else their)
                else app.prefs.setPair(if (lang.code == my) their else my, lang.code)
                picking = null
            },
            onDismiss = { picking = null },
        )
    }
}

@Composable
private fun LangBox(caption: String, name: String, accent: Color, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Surface1)
            .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 16.dp),
    ) {
        Text(caption, color = accent, fontSize = scaled(13), fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(4.dp))
        Text(name, fontSize = scaled(22), fontWeight = FontWeight.SemiBold)
        Text("Tap to change", color = TextDim, fontSize = 12.sp)
    }
}
