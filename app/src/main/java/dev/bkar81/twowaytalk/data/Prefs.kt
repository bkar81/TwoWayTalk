package dev.bkar81.twowaytalk.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** All user settings, kept on the phone only. */
class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    private fun str(key: String, def: String) = MutableStateFlow(sp.getString(key, def) ?: def)
    private fun bool(key: String, def: Boolean) = MutableStateFlow(sp.getBoolean(key, def))
    private fun float(key: String, def: Float) = MutableStateFlow(sp.getFloat(key, def))

    private val _myLang = str("my_lang", "ta")
    private val _theirLang = str("their_lang", "hi")
    private val _speed = float("speed", 1.0f)
    private val _autoSpeak = bool("auto_speak", true)
    private val _largeText = bool("large_text", false)
    private val _splitView = bool("split_view", true)
    private val _keepScreenOn = bool("keep_screen_on", true)
    private val _preferOfflineListening = bool("prefer_offline_listening", true)
    private val _englishAccent = str("english_accent", "en-IN")
    private val _recentPairs = str("recent_pairs", "ta|hi")
    private val _voiceChoices = str("voice_choices", "")
    private val _autoEnglish = bool("auto_english", false)
    private val _autoDetectWorked = bool("auto_detect_worked", false)

    val myLang: StateFlow<String> = _myLang.asStateFlow()
    val theirLang: StateFlow<String> = _theirLang.asStateFlow()
    val speed: StateFlow<Float> = _speed.asStateFlow()
    val autoSpeak: StateFlow<Boolean> = _autoSpeak.asStateFlow()
    val largeText: StateFlow<Boolean> = _largeText.asStateFlow()
    val splitView: StateFlow<Boolean> = _splitView.asStateFlow()
    val keepScreenOn: StateFlow<Boolean> = _keepScreenOn.asStateFlow()
    val preferOfflineListening: StateFlow<Boolean> = _preferOfflineListening.asStateFlow()
    val englishAccent: StateFlow<String> = _englishAccent.asStateFlow()
    val voiceChoicesRaw: StateFlow<String> = _voiceChoices.asStateFlow()
    /** Hear each sentence as the speaker's language or English, whichever was spoken (Android 14+). */
    val autoEnglish: StateFlow<Boolean> = _autoEnglish.asStateFlow()
    /** True once this phone's speech service has reported a detected language. */
    val autoDetectWorked: StateFlow<Boolean> = _autoDetectWorked.asStateFlow()

    fun setAutoEnglish(v: Boolean) { _autoEnglish.value = v; sp.edit().putBoolean("auto_english", v).apply() }
    fun markAutoDetectWorked() {
        if (_autoDetectWorked.value) return
        _autoDetectWorked.value = true; sp.edit().putBoolean("auto_detect_worked", true).apply()
    }

    fun setPair(my: String, their: String) {
        _myLang.value = my; _theirLang.value = their
        sp.edit().putString("my_lang", my).putString("their_lang", their).apply()
        addRecentPair(my, their)
    }

    fun swap() = setPair(_theirLang.value, _myLang.value)

    fun setSpeed(v: Float) { _speed.value = v; sp.edit().putFloat("speed", v).apply() }
    fun setAutoSpeak(v: Boolean) { _autoSpeak.value = v; sp.edit().putBoolean("auto_speak", v).apply() }
    fun setLargeText(v: Boolean) { _largeText.value = v; sp.edit().putBoolean("large_text", v).apply() }
    fun setSplitView(v: Boolean) { _splitView.value = v; sp.edit().putBoolean("split_view", v).apply() }
    fun setKeepScreenOn(v: Boolean) { _keepScreenOn.value = v; sp.edit().putBoolean("keep_screen_on", v).apply() }
    fun setPreferOfflineListening(v: Boolean) {
        _preferOfflineListening.value = v; sp.edit().putBoolean("prefer_offline_listening", v).apply()
    }
    fun setEnglishAccent(v: String) { _englishAccent.value = v; sp.edit().putString("english_accent", v).apply() }

    /** Recent pairs, newest first, as "my|their". */
    fun recentPairs(): List<Pair<String, String>> =
        _recentPairs.value.split(",").mapNotNull { p ->
            val parts = p.split("|")
            if (parts.size == 2 && parts[0].isNotBlank() && parts[1].isNotBlank()) parts[0] to parts[1] else null
        }

    val recentPairsFlow: StateFlow<String> = _recentPairs.asStateFlow()

    private fun addRecentPair(my: String, their: String) {
        val key = "$my|$their"
        val list = (listOf(key) + _recentPairs.value.split(",").filter { it.isNotBlank() && it != key }).take(6)
        val v = list.joinToString(",")
        _recentPairs.value = v
        sp.edit().putString("recent_pairs", v).apply()
    }

    /**
     * Voice choice per language: "natural:<packId>", "phone:<voiceName>" or "phone:" (phone default).
     * No entry means: natural voice if one is installed, otherwise the phone voice.
     */
    fun voiceChoice(lang: String): String? =
        _voiceChoices.value.split(";").firstOrNull { it.startsWith("$lang=") }?.substringAfter("=")

    fun setVoiceChoice(lang: String, choice: String?) {
        val others = _voiceChoices.value.split(";").filter { it.isNotBlank() && !it.startsWith("$lang=") }
        val v = (if (choice == null) others else others + "$lang=$choice").joinToString(";")
        _voiceChoices.value = v
        sp.edit().putString("voice_choices", v).apply()
    }
}
