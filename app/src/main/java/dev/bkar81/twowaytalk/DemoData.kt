package dev.bkar81.twowaytalk

import android.util.Log
import dev.bkar81.twowaytalk.data.Line
import dev.bkar81.twowaytalk.data.Speaker
import dev.bkar81.twowaytalk.engine.VoiceCatalog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Sample lines and self-tests used only in debug builds, for automatic checks on an emulator. */
object DemoData {
    private const val TAG = "TWT_TEST"

    fun add(app: TwoWayApp) {
        val base = System.currentTimeMillis() - 60_000
        val session = base
        app.demoSession = session
        val rows = listOf(
            Triple(Speaker.ME, "வணக்கம்! ரயில் நிலையம் எங்கே இருக்கிறது?", "नमस्ते! रेलवे स्टेशन कहाँ है?"),
            Triple(Speaker.THEM, "सीधे जाइए, फिर बाएँ मुड़िए। पाँच मिनट लगेंगे।", "நேராகச் சென்று, பிறகு இடதுபுறம் திரும்புங்கள். ஐந்து நிமிடங்கள் ஆகும்."),
            Triple(Speaker.ME, "நன்றி! அங்கே டிக்கெட் கிடைக்குமா?", "धन्यवाद! क्या वहाँ टिकट मिलेगा?"),
            Triple(Speaker.THEM, "हाँ, काउंटर नंबर दो पर।", "ஆம், இரண்டாம் எண் கவுண்டரில்."),
        )
        rows.forEachIndexed { i, (who, orig, tr) ->
            val from = if (who == Speaker.ME) "ta" else "hi"
            val to = if (who == Speaker.ME) "hi" else "ta"
            app.history.add(Line(base + i * 1000L, base + i * 1000L, session, who, from, to, orig, tr, false))
        }
    }

    /** Downloads translation packs and natural voices, then translates and speaks, logging each result. */
    fun selfTest(app: TwoWayApp, packIds: List<String>) {
        CoroutineScope(Dispatchers.Main).launch {
            for ((from, to, text) in listOf(
                Triple("ta", "hi", "ரயில் நிலையம் எங்கே இருக்கிறது?"),
                Triple("en", "fr", "Where is the railway station?"),
            )) {
                val t0 = System.currentTimeMillis()
                listOf(from, to).forEach { l -> app.translate.download(l).onFailure { Log.e(TAG, "TRANSLATE_DOWNLOAD_FAIL $l ${it.message}") } }
                val r = runCatching { app.translate.translate(text, from, to) }
                Log.i(TAG, "TRANSLATE $from>$to ${if (r.isSuccess) "OK" else "FAIL"} ${System.currentTimeMillis() - t0}ms: ${r.getOrElse { it.message }}")
            }
            for (id in packIds) {
                val pack = VoiceCatalog.packById(id) ?: continue
                val t0 = System.currentTimeMillis()
                app.packs.download(pack)
                var waited = 0
                while (waited < 600) {
                    delay(1000); waited++
                    val st = app.packs.states.value[id]
                    if (st != null && st.progress == null) break
                }
                val st = app.packs.states.value[id]
                Log.i(TAG, "PACK $id installed=${st?.installed} error=${st?.error} ${System.currentTimeMillis() - t0}ms size=${app.packs.sizeOnDisk(pack) / 1048576}MB")
                Log.i(TAG, "FILES $id " + (app.packs.dir(pack).list()?.joinToString(",") ?: "none"))
                if (st?.installed == true) {
                    for (v in VoiceCatalog.voices.filter { it.packId == id }) {
                        val s0 = System.currentTimeMillis()
                        val text = dev.bkar81.twowaytalk.data.Languages.sample(v.lang) ?: "Hello"
                        val r = runCatching { app.voiceOut.natural.speak(text, v, 1.0f) }
                        Log.i(TAG, "SPEAK ${v.key} ${if (r.isSuccess) "OK" else "FAIL ${r.exceptionOrNull()}"} ${System.currentTimeMillis() - s0}ms")
                    }
                }
            }
            // Share voice: make audio files the way the Share button does, and check the share link works.
            for ((lang, text) in listOf("en" to "Where is the railway station?", "hi" to "रेलवे स्टेशन कहां है?", "fr" to "Où se trouve la gare ?", "ta" to "ரயில் நிலையம் எங்கே?")) {
                val s0 = System.currentTimeMillis()
                val r = runCatching {
                    val f = app.audioShare.makeFile(text, lang)
                    val uri = androidx.core.content.FileProvider.getUriForFile(app, "${app.packageName}.files", f)
                    "${f.name} ${f.length() / 1024}KB voice=${app.voiceOut.describe(lang)} uri=$uri"
                }
                Log.i(TAG, "SHARE_AUDIO $lang ${if (r.isSuccess) "OK ${r.getOrNull()}" else "FAIL ${r.exceptionOrNull()}"} ${System.currentTimeMillis() - s0}ms")
            }
            Log.i(TAG, "AUTO_PICK canAutoPick=${app.speechIn.canAutoPick}")
            Log.i(TAG, "SELFTEST_DONE")
        }
    }
}
