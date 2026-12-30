package dev.bkar81.twowaytalk.engine

import dev.bkar81.twowaytalk.data.Languages
import dev.bkar81.twowaytalk.data.Prefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** The voice that will speak a language. */
sealed class VoiceChoice {
    data class Natural(val pack: VoicePack) : VoiceChoice()
    data class Phone(val voiceName: String?) : VoiceChoice()
}

/** Speaks translations aloud with the voice chosen for each language. Only one line speaks at a time. */
class VoiceOut(
    private val prefs: Prefs,
    private val packs: VoicePacks,
    val natural: NaturalVoice,
    val phone: PhoneVoice,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var job: Job? = null

    /** Key of what is speaking now (a line id or a sample key), or null. */
    private val _speaking = MutableStateFlow<String?>(null)
    val speaking: StateFlow<String?> = _speaking.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    fun choiceFor(lang: String): VoiceChoice {
        val saved = prefs.voiceChoice(lang)
        if (saved != null) {
            if (saved.startsWith("natural:")) {
                val p = VoiceCatalog.byId(saved.removePrefix("natural:"))
                if (p != null && packs.isInstalled(p)) return VoiceChoice.Natural(p)
            } else if (saved.startsWith("phone:")) {
                return VoiceChoice.Phone(saved.removePrefix("phone:").ifBlank { null })
            }
        }
        val installed = packs.installedFor(lang).firstOrNull()
        return if (installed != null) VoiceChoice.Natural(installed) else VoiceChoice.Phone(null)
    }

    fun describe(lang: String): String = when (val c = choiceFor(lang)) {
        is VoiceChoice.Natural -> c.pack.label
        is VoiceChoice.Phone -> "Phone voice"
    }

    fun speak(key: String, text: String, lang: String, choice: VoiceChoice = choiceFor(lang)) {
        stop()
        if (text.isBlank()) return
        _speaking.value = key
        _lastError.value = null
        job = scope.launch {
            val speed = prefs.speed.value
            val locale = Languages.byCode(lang).locale
            try {
                when (choice) {
                    is VoiceChoice.Natural -> try {
                        natural.speak(text, choice.pack, speed)
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (e: Throwable) {
                        // Natural voice failed (for example, a broken pack): fall back to the phone voice.
                        _lastError.value = "The natural voice could not play, so the phone voice was used."
                        phone.speak(text, locale, null, speed)
                    }
                    is VoiceChoice.Phone -> phone.speak(text, locale, choice.voiceName, speed)
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Throwable) {
                _lastError.value = "This phone could not speak this language. Check Language packs."
            } finally {
                if (_speaking.value == key) _speaking.value = null
            }
        }
    }

    fun stop() {
        job?.cancel()
        job = null
        phone.stop()
        _speaking.value = null
    }

    fun clearError() { _lastError.value = null }

    fun warmUp(lang: String) {
        val c = choiceFor(lang)
        if (c is VoiceChoice.Natural) scope.launch { natural.warmUp(c.pack) }
        else phone.init()
    }
}
