package dev.bkar81.twowaytalk.engine

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume

/** A voice the phone's own speech engine offers for a language. */
data class PhoneVoiceInfo(val name: String, val label: String, val offline: Boolean)

enum class PhoneLangStatus { READY, MISSING_DATA, NOT_SUPPORTED, NO_ENGINE }

/** Android's built-in text-to-speech, used as the backup voice and for languages with no natural pack. */
class PhoneVoice(private val context: Context) {
    private var tts: TextToSpeech? = null
    private var initDone = CompletableDeferred<Boolean>()
    private val waits = ConcurrentHashMap<String, CompletableDeferred<Unit>>()

    private val _ready = MutableStateFlow(false)
    val ready: StateFlow<Boolean> = _ready.asStateFlow()

    fun init() {
        if (tts != null) return
        initDone = CompletableDeferred()
        tts = TextToSpeech(context.applicationContext) { status ->
            val ok = status == TextToSpeech.SUCCESS
            _ready.value = ok
            initDone.complete(ok)
        }.also { t ->
            t.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {}
                override fun onDone(utteranceId: String?) { utteranceId?.let { waits.remove(it)?.complete(Unit) } }
                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) { utteranceId?.let { waits.remove(it)?.complete(Unit) } }
                override fun onError(utteranceId: String?, errorCode: Int) { utteranceId?.let { waits.remove(it)?.complete(Unit) } }
                override fun onStop(utteranceId: String?, interrupted: Boolean) { utteranceId?.let { waits.remove(it)?.complete(Unit) } }
            })
        }
    }

    private suspend fun engine(): TextToSpeech? {
        init()
        val ok = withTimeoutOrNull(6000) { initDone.await() } ?: false
        return if (ok) tts else null
    }

    suspend fun status(locale: Locale): PhoneLangStatus {
        val t = engine() ?: return PhoneLangStatus.NO_ENGINE
        return when (t.isLanguageAvailable(locale)) {
            TextToSpeech.LANG_MISSING_DATA -> PhoneLangStatus.MISSING_DATA
            TextToSpeech.LANG_NOT_SUPPORTED -> PhoneLangStatus.NOT_SUPPORTED
            else -> {
                // Some engines say "available" for a language with no voice at all.
                val hasVoice = runCatching { t.voices.orEmpty().any { it.locale.language == locale.language } }.getOrDefault(true)
                if (hasVoice) PhoneLangStatus.READY else PhoneLangStatus.MISSING_DATA
            }
        }
    }

    suspend fun voices(locale: Locale): List<PhoneVoiceInfo> {
        val t = engine() ?: return emptyList()
        val all = runCatching { t.voices.orEmpty().toList() }.getOrDefault(emptyList())
            .filter { it.locale.language == locale.language }
            .filter { !it.features.orEmpty().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) }
            .sortedWith(compareBy<Voice>({ it.isNetworkConnectionRequired }, { it.locale.country != locale.country }, { -it.quality }, { it.name }))
        return all.mapIndexed { i, v ->
            val where = if (v.isNetworkConnectionRequired) "needs internet" else "offline"
            val region = v.locale.displayCountry.takeIf { it.isNotBlank() }?.let { "$it, " } ?: ""
            PhoneVoiceInfo(v.name, "Phone voice ${i + 1} ($region$where)", !v.isNetworkConnectionRequired)
        }
    }

    /** Speaks [text] and waits until it is finished or stopped. */
    suspend fun speak(text: String, locale: Locale, voiceName: String?, speed: Float) {
        val t = engine() ?: throw IllegalStateException("No speech engine on this phone")
        val voice = voiceName?.takeIf { it.isNotBlank() }?.let { n -> runCatching { t.voices.orEmpty().firstOrNull { it.name == n } }.getOrNull() }
        if (voice != null) t.setVoice(voice) else t.setLanguage(locale)
        t.setSpeechRate(speed)
        t.setPitch(1.0f)
        val id = UUID.randomUUID().toString()
        val done = CompletableDeferred<Unit>()
        waits[id] = done
        val params = Bundle()
        val r = t.speak(text, TextToSpeech.QUEUE_FLUSH, params, id)
        if (r != TextToSpeech.SUCCESS) { waits.remove(id); return }
        suspendCancellableCoroutine<Unit> { cont ->
            cont.invokeOnCancellation { runCatching { t.stop() }; waits.remove(id) }
            done.invokeOnCompletion { if (cont.isActive) cont.resume(Unit) }
        }
    }

    /** Writes the spoken text to a WAV file with the phone's voice, for sharing. */
    suspend fun synthesizeToFile(text: String, locale: Locale, voiceName: String?, speed: Float, file: java.io.File) {
        val t = engine() ?: throw IllegalStateException("No speech engine on this phone")
        val voice = voiceName?.takeIf { it.isNotBlank() }?.let { n -> runCatching { t.voices.orEmpty().firstOrNull { it.name == n } }.getOrNull() }
        if (voice != null) t.setVoice(voice) else t.setLanguage(locale)
        t.setSpeechRate(speed)
        val id = UUID.randomUUID().toString()
        val done = CompletableDeferred<Unit>()
        waits[id] = done
        val r = t.synthesizeToFile(text, Bundle(), file, id)
        if (r != TextToSpeech.SUCCESS) { waits.remove(id); throw IllegalStateException("The phone voice could not save audio") }
        withTimeoutOrNull(60_000) { done.await() } ?: throw IllegalStateException("The phone voice took too long")
        if (!file.exists() || file.length() < 100) throw IllegalStateException("The phone voice saved no audio")
    }

    fun stop() { runCatching { tts?.stop() } }

    fun shutdown() {
        runCatching { tts?.shutdown() }
        tts = null
        _ready.value = false
    }
}
