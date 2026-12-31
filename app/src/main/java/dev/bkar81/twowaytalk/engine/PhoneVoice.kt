package dev.bkar81.twowaytalk.engine

import android.content.Context
import android.content.Intent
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
data class PhoneVoiceInfo(val name: String, val label: String, val offline: Boolean, val auto: Boolean = false)

enum class PhoneLangStatus { READY, MISSING_DATA, NOT_SUPPORTED, NO_ENGINE }

/**
 * Android's built-in text-to-speech, used as the backup voice and for languages with no natural pack.
 * For Tamil, Telugu and Kannada it uses Google's speech engine when the phone has it, because it has the
 * smoothest voices for these languages. Unless the user picks a voice, it chooses the best one installed.
 */
class PhoneVoice(private val context: Context) {
    private class Engine(val pkg: String?) {
        var tts: TextToSpeech? = null
        var initDone = CompletableDeferred<Boolean>()
    }

    private val engines = ConcurrentHashMap<String, Engine>()
    private val waits = ConcurrentHashMap<String, CompletableDeferred<Unit>>()

    private val _ready = MutableStateFlow(false)
    val ready: StateFlow<Boolean> = _ready.asStateFlow()

    private val listener = object : UtteranceProgressListener() {
        override fun onStart(utteranceId: String?) {}
        override fun onDone(utteranceId: String?) { utteranceId?.let { waits.remove(it)?.complete(Unit) } }
        @Deprecated("Deprecated in Java")
        override fun onError(utteranceId: String?) { utteranceId?.let { waits.remove(it)?.complete(Unit) } }
        override fun onError(utteranceId: String?, errorCode: Int) { utteranceId?.let { waits.remove(it)?.complete(Unit) } }
        override fun onStop(utteranceId: String?, interrupted: Boolean) { utteranceId?.let { waits.remove(it)?.complete(Unit) } }
    }

    val googleInstalled: Boolean by lazy {
        runCatching {
            context.packageManager.queryIntentServices(Intent(TextToSpeech.Engine.INTENT_ACTION_TTS_SERVICE).setPackage(GOOGLE), 0).isNotEmpty()
        }.getOrDefault(false)
    }

    /** The engine package to use for a language, or null for the phone's default engine. */
    fun enginePackageFor(locale: Locale): String? =
        if (locale.language in GOOGLE_FIRST && googleInstalled) GOOGLE else null

    /** Plain words for which engine speaks this language. */
    fun engineLabel(locale: Locale): String =
        if (enginePackageFor(locale) == GOOGLE) "Google's speech engine" else "the phone's speech engine"

    private fun start(pkg: String?): Engine {
        val key = pkg ?: ""
        engines[key]?.let { if (it.tts != null) return it }
        val e = Engine(pkg)
        val done = e.initDone
        val init = TextToSpeech.OnInitListener { status ->
            val ok = status == TextToSpeech.SUCCESS
            if (pkg == null) _ready.value = ok
            done.complete(ok)
        }
        e.tts = (if (pkg == null) TextToSpeech(context.applicationContext, init) else TextToSpeech(context.applicationContext, init, pkg))
            .also { it.setOnUtteranceProgressListener(listener) }
        engines[key] = e
        return e
    }

    fun init() { start(null) }

    private suspend fun engine(locale: Locale): TextToSpeech? {
        val pkg = enginePackageFor(locale)
        val e = start(pkg)
        val ok = withTimeoutOrNull(6000) { e.initDone.await() } ?: false
        if (ok) return e.tts
        if (pkg != null) {
            // Google's engine didn't start: fall back to the default engine.
            val d = start(null)
            val ok2 = withTimeoutOrNull(6000) { d.initDone.await() } ?: false
            return if (ok2) d.tts else null
        }
        return null
    }

    private fun installedVoices(t: TextToSpeech, locale: Locale): List<Voice> =
        runCatching { t.voices.orEmpty().toList() }.getOrDefault(emptyList())
            .filter { it.locale.language == locale.language }
            .filter { !it.features.orEmpty().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) }
            .sortedWith(compareBy<Voice>({ it.isNetworkConnectionRequired }, { it.locale.country != locale.country }, { -it.quality }, { it.latency }, { it.name }))

    /** The best voice that works offline: same region first, then the highest quality. */
    private fun bestOffline(t: TextToSpeech, locale: Locale): Voice? =
        installedVoices(t, locale).firstOrNull { !it.isNetworkConnectionRequired }

    suspend fun status(locale: Locale): PhoneLangStatus {
        val t = engine(locale) ?: return PhoneLangStatus.NO_ENGINE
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
        val t = engine(locale) ?: return emptyList()
        val all = installedVoices(t, locale)
        val auto = bestOffline(t, locale)?.name
        var offlineN = 0
        var onlineN = 0
        return all.map { v ->
            val region = v.locale.displayCountry.takeIf { it.isNotBlank() }
            if (v.isNetworkConnectionRequired) {
                onlineN++
                PhoneVoiceInfo(v.name, "Online voice $onlineN" + (region?.let { " ($it)" } ?: "") + " · smoother, needs internet", false)
            } else {
                offlineN++
                val q = qualityLabel(v.quality)
                PhoneVoiceInfo(v.name, "Phone voice $offlineN · $q" + (region?.let { ", $it" } ?: "") + ", offline", true, auto = v.name == auto)
            }
        }
    }

    private fun prepare(t: TextToSpeech, locale: Locale, voiceName: String?, speed: Float) {
        val picked = voiceName?.takeIf { it.isNotBlank() }?.let { n -> runCatching { t.voices.orEmpty().firstOrNull { it.name == n } }.getOrNull() }
            ?: bestOffline(t, locale)
        if (picked != null) t.setVoice(picked) else t.setLanguage(locale)
        t.setSpeechRate(speed)
        t.setPitch(1.0f)
    }

    /** Speaks [text] and waits until it is finished or stopped. */
    suspend fun speak(text: String, locale: Locale, voiceName: String?, speed: Float) {
        val t = engine(locale) ?: throw IllegalStateException("No speech engine on this phone")
        prepare(t, locale, voiceName, speed)
        val id = UUID.randomUUID().toString()
        val done = CompletableDeferred<Unit>()
        waits[id] = done
        val r = t.speak(text, TextToSpeech.QUEUE_FLUSH, Bundle(), id)
        if (r != TextToSpeech.SUCCESS) { waits.remove(id); return }
        suspendCancellableCoroutine<Unit> { cont ->
            cont.invokeOnCancellation { runCatching { t.stop() }; waits.remove(id) }
            done.invokeOnCompletion { if (cont.isActive) cont.resume(Unit) }
        }
    }

    /** Writes the spoken text to a WAV file with the phone's voice, for sharing. */
    suspend fun synthesizeToFile(text: String, locale: Locale, voiceName: String?, speed: Float, file: java.io.File) {
        val t = engine(locale) ?: throw IllegalStateException("No speech engine on this phone")
        prepare(t, locale, voiceName, speed)
        val id = UUID.randomUUID().toString()
        val done = CompletableDeferred<Unit>()
        waits[id] = done
        val r = t.synthesizeToFile(text, Bundle(), file, id)
        if (r != TextToSpeech.SUCCESS) { waits.remove(id); throw IllegalStateException("The phone voice could not save audio") }
        withTimeoutOrNull(60_000) { done.await() } ?: throw IllegalStateException("The phone voice took too long")
        if (!file.exists() || file.length() < 100) throw IllegalStateException("The phone voice saved no audio")
    }

    fun stop() { engines.values.forEach { e -> runCatching { e.tts?.stop() } } }

    fun shutdown() {
        engines.values.forEach { e -> runCatching { e.tts?.shutdown() } }
        engines.clear()
        _ready.value = false
    }

    companion object {
        const val GOOGLE = "com.google.android.tts"
        private val GOOGLE_FIRST = setOf("ta", "te", "kn")

        fun qualityLabel(q: Int): String = when {
            q >= Voice.QUALITY_VERY_HIGH -> "best quality"
            q >= Voice.QUALITY_HIGH -> "high quality"
            q >= Voice.QUALITY_NORMAL -> "normal quality"
            else -> "basic quality"
        }
    }
}
