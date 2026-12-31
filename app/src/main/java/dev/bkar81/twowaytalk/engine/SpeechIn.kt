package dev.bkar81.twowaytalk.engine

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognitionSupport
import android.speech.RecognitionSupportCallback
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.resume

/** What the phone can do for listening in one language. */
enum class ListenStatus { OFFLINE_READY, OFFLINE_DOWNLOADING, OFFLINE_CAN_DOWNLOAD, ONLINE_ONLY, NOT_SUPPORTED, UNKNOWN, NO_RECOGNIZER }

sealed class HearEvent {
    data class Partial(val text: String) : HearEvent()
    data class Final(val text: String) : HearEvent()
    data class Level(val rms: Float) : HearEvent()
    data class Error(val message: String) : HearEvent()
    data object Ready : HearEvent()
}

/**
 * Listening with Android's own speech recognizer. Tries the phone's offline recognizer first,
 * then the default recognizer preferring offline, then online, so it still works when a pack is missing.
 * Must be used from the main thread.
 */
class SpeechIn(private val context: Context) {
    private val main = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var session = 0

    private data class Attempt(val onDevice: Boolean, val preferOffline: Boolean)

    fun isAvailable(): Boolean = SpeechRecognizer.isRecognitionAvailable(context) ||
        (Build.VERSION.SDK_INT >= 31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(context))

    fun start(tag: String, preferOffline: Boolean, emit: (HearEvent) -> Unit) {
        cancel()
        val mySession = ++session
        val attempts = buildList {
            if (preferOffline && Build.VERSION.SDK_INT >= 33 &&
                SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
            ) add(Attempt(onDevice = true, preferOffline = true))
            if (SpeechRecognizer.isRecognitionAvailable(context)) {
                add(Attempt(onDevice = false, preferOffline = preferOffline))
                if (preferOffline) add(Attempt(onDevice = false, preferOffline = false))
            }
        }
        if (attempts.isEmpty()) {
            emit(HearEvent.Error("This phone has no speech recognition service. Use the keyboard button to type instead."))
            return
        }
        attemptAt(attempts, 0, tag, mySession, busyRetried = false, emit = emit)
    }

    private fun attemptAt(
        attempts: List<Attempt>, index: Int, tag: String, mySession: Int,
        busyRetried: Boolean, emit: (HearEvent) -> Unit,
    ) {
        if (mySession != session) return
        destroyRecognizer()
        val attempt = attempts[index]
        val rec = try {
            if (attempt.onDevice && Build.VERSION.SDK_INT >= 31) SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
            else SpeechRecognizer.createSpeechRecognizer(context)
        } catch (e: Exception) {
            if (index + 1 < attempts.size) { attemptAt(attempts, index + 1, tag, mySession, false, emit) }
            else emit(HearEvent.Error("Could not start listening on this phone."))
            return
        }
        recognizer = rec
        var heardSomething = false
        rec.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) { if (mySession == session) emit(HearEvent.Ready) }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) { if (mySession == session) emit(HearEvent.Level(rmsdB)) }
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onEvent(eventType: Int, params: Bundle?) {}

            override fun onPartialResults(partialResults: Bundle?) {
                if (mySession != session) return
                val t = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (!t.isNullOrBlank()) { heardSomething = true; emit(HearEvent.Partial(t)) }
            }

            override fun onResults(results: Bundle?) {
                if (mySession != session) return
                val t = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                destroyRecognizer()
                if (t.isNullOrBlank()) emit(HearEvent.Error("I didn't catch that. Tap the mic and try again."))
                else emit(HearEvent.Final(t))
            }

            override fun onError(error: Int) {
                if (mySession != session) return
                val tryNext = !heardSomething && index + 1 < attempts.size && error in RETRY_NEXT
                when {
                    error == ERROR_BUSY && !busyRetried -> main.postDelayed({
                        attemptAt(attempts, index, tag, mySession, true, emit)
                    }, 400)
                    tryNext -> main.postDelayed({ attemptAt(attempts, index + 1, tag, mySession, false, emit) }, 200)
                    else -> { destroyRecognizer(); emit(HearEvent.Error(message(error))) }
                }
            }
        })
        val intent = recognizeIntent(tag, attempt.preferOffline)
        try {
            rec.startListening(intent)
        } catch (e: Exception) {
            if (index + 1 < attempts.size) attemptAt(attempts, index + 1, tag, mySession, false, emit)
            else emit(HearEvent.Error("Could not start listening on this phone."))
        }
    }

    /** Stop listening and keep what was heard so far. */
    fun stop() { runCatching { recognizer?.stopListening() } }

    /** Stop listening and throw away what was heard. */
    fun cancel() {
        session++
        destroyRecognizer()
    }

    private fun destroyRecognizer() {
        val r = recognizer ?: return
        recognizer = null
        runCatching { r.cancel() }
        runCatching { r.destroy() }
    }

    private fun recognizeIntent(tag: String, preferOffline: Boolean) =
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, tag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, tag)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, preferOffline)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1200L)
        }

    /** Asks the phone whether this language can be heard offline. Android 13 and newer only. */
    private data class Support(val installed: List<String>, val pending: List<String>, val supported: List<String>, val online: List<String>)

    /** Asks one recognizer which languages it handles. Android 13 and newer only. */
    private suspend fun query(onDevice: Boolean, tag: String): Support? {
        if (Build.VERSION.SDK_INT < 33) return null
        val rec = try {
            if (onDevice) SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
            else SpeechRecognizer.createSpeechRecognizer(context)
        } catch (e: Exception) { return null }
        val support: RecognitionSupport? = withTimeoutOrNull(4000) {
            suspendCancellableCoroutine { cont ->
                try {
                    rec.checkRecognitionSupport(recognizeIntent(tag, onDevice), context.mainExecutor,
                        object : RecognitionSupportCallback {
                            override fun onSupportResult(recognitionSupport: RecognitionSupport) {
                                if (cont.isActive) cont.resume(recognitionSupport)
                            }
                            override fun onError(error: Int) { if (cont.isActive) cont.resume(null) }
                        })
                } catch (e: Exception) { if (cont.isActive) cont.resume(null) }
            }
        }
        runCatching { rec.destroy() }
        if (support == null) return null
        return if (Build.VERSION.SDK_INT >= 34) {
            Support(support.installedOnDeviceLanguages, support.pendingOnDeviceLanguages,
                support.supportedOnDeviceLanguages, support.onlineLanguages)
        } else {
            // Android 13 names, hidden from newer SDKs: read them by name.
            fun list(name: String): List<String> = runCatching {
                @Suppress("UNCHECKED_CAST")
                (support.javaClass.getMethod(name).invoke(support) as? List<String>).orEmpty()
            }.getOrDefault(emptyList())
            Support(list("getInstalledLanguages"), list("getPendingLanguages"), list("getSupportedLanguages"), emptyList())
        }
    }

    /** Whether the phone can listen to this language offline, online only, or not at all. */
    suspend fun status(tag: String): ListenStatus = withContext(Dispatchers.Main) {
        if (!isAvailable()) return@withContext ListenStatus.NO_RECOGNIZER
        if (Build.VERSION.SDK_INT < 33) return@withContext ListenStatus.UNKNOWN
        val parts = buildList {
            if (SpeechRecognizer.isOnDeviceRecognitionAvailable(context)) query(true, tag)?.let { add(it) }
            if (SpeechRecognizer.isRecognitionAvailable(context)) query(false, tag)?.let { add(it) }
        }
        if (parts.isEmpty()) return@withContext ListenStatus.UNKNOWN
        val installed = parts.flatMap { it.installed }
        val pending = parts.flatMap { it.pending }
        val supported = parts.flatMap { it.supported }
        val online = parts.flatMap { it.online }
        when {
            matches(installed, tag) -> ListenStatus.OFFLINE_READY
            matches(pending, tag) -> ListenStatus.OFFLINE_DOWNLOADING
            matches(supported, tag) -> ListenStatus.OFFLINE_CAN_DOWNLOAD
            matches(online, tag) -> ListenStatus.ONLINE_ONLY
            // Only say "can't" when the phone listed its online languages and this one is not there.
            online.isNotEmpty() -> ListenStatus.NOT_SUPPORTED
            else -> ListenStatus.UNKNOWN
        }
    }

    /** Asks the phone to download its offline listening pack for this language (Android 13+). */
    fun downloadOffline(tag: String): Boolean {
        if (Build.VERSION.SDK_INT < 33) return false
        return try {
            val rec = if (SpeechRecognizer.isOnDeviceRecognitionAvailable(context))
                SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
            else SpeechRecognizer.createSpeechRecognizer(context)
            rec.triggerModelDownload(recognizeIntent(tag, true))
            main.postDelayed({ runCatching { rec.destroy() } }, 5000)
            true
        } catch (e: Exception) { false }
    }

    private fun matches(list: List<String>, tag: String): Boolean {
        val want = Locale.forLanguageTag(tag)
        val exact = list.any { it.equals(tag, true) || it.replace('_', '-').equals(tag, true) }
        if (exact) return true
        return list.any { Locale.forLanguageTag(it.replace('_', '-')).language == want.language }
    }

    private fun message(error: Int): String = when (error) {
        SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
            "I didn't catch that. Tap the mic and try again."
        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT, 11 ->
            "Listening needs the internet for this language on this phone. Download the offline listening pack in Language packs, or type instead."
        12, 13 ->
            "This phone can't listen in this language yet. Check Language packs, or type instead."
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission is needed to listen."
        SpeechRecognizer.ERROR_AUDIO -> "The microphone is busy or not working."
        10 -> "The speech service is busy. Wait a moment and try again."
        else -> "Listening stopped (code $error). Tap the mic to try again."
    }

    companion object {
        private const val ERROR_BUSY = 8
        private val RETRY_NEXT = setOf(
            SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT, SpeechRecognizer.ERROR_SERVER,
            SpeechRecognizer.ERROR_CLIENT, 10, 11, 12, 13,
        )
    }
}
