package dev.bkar81.twowaytalk.engine

enum class PackKind { PIPER, KOKORO }

/**
 * A downloadable voice pack. Packs are free voice models published for the open-source
 * sherpa-onnx speech engine. Once downloaded they work offline. One pack can hold several voices.
 */
data class VoicePack(
    val id: String,
    val kind: PackKind,
    val modelFile: String,
    val sizeMb: Int,
    val licence: String,
    val source: String,
    /** Where the pack is downloaded from, when it is not one of the sherpa-onnx project's own packs. */
    val urlOverride: String? = null,
) {
    val url: String get() = urlOverride ?: "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/$id.tar.bz2"
    val title: String get() = when (kind) {
        PackKind.KOKORO -> "Kokoro natural voices (English, Hindi, French)"
        PackKind.PIPER -> "Natural voice pack"
    }
}

/** One natural voice for one language. */
data class NaturalVoiceInfo(
    val key: String,
    val name: String,
    val packId: String,
    val lang: String,
    val gender: String,
    val accent: String,
    val speakerId: Int = 0,
    /** Pronunciation language passed to the engine, for packs that speak several languages. */
    val engineLang: String = "",
    val best: Boolean = false,
) {
    val pack: VoicePack get() = VoiceCatalog.pack(packId)
    val label: String get() = "$name · natural $gender" + (if (accent.isNotBlank()) ", $accent" else "")
}

object VoiceCatalog {
    private const val KOKORO = "kokoro-int8-multi-lang-v1_0"
    /** Packs converted for this app from free voices, hosted on the app's own GitHub release. */
    private const val OWN = "https://github.com/bkar81/TwoWayTalk/releases/download/voices-1/"
    private const val TA_M = "vits-piper-ta_IN-rasa_male-medium"
    private const val TA_F = "vits-piper-ta_IN-rasa_female-medium"

    val packs: List<VoicePack> = listOf(
        VoicePack(KOKORO, PackKind.KOKORO, "model.int8.onnx", 127, "Apache 2.0",
            "Kokoro 82M multi-language voice model"),
        VoicePack("vits-piper-en_US-ljspeech-medium", PackKind.PIPER, "en_US-ljspeech-medium.onnx", 64, "Public domain",
            "Piper voice trained on the LJ Speech recordings"),
        VoicePack("vits-piper-en_US-joe-medium", PackKind.PIPER, "en_US-joe-medium.onnx", 64, "CC0 1.0",
            "Piper voice trained on the Joe recordings from Nabu Casa"),
        VoicePack("vits-piper-de_DE-thorsten-medium", PackKind.PIPER, "de_DE-thorsten-medium.onnx", 64, "CC0 1.0",
            "Piper voice trained on the Thorsten German recordings"),
        VoicePack("vits-piper-de_DE-kerstin-low", PackKind.PIPER, "de_DE-kerstin-low.onnx", 63, "CC0 1.0",
            "Piper voice trained on the Kerstin German recordings"),
        VoicePack("vits-piper-fr_FR-siwis-medium", PackKind.PIPER, "fr_FR-siwis-medium.onnx", 64, "CC BY 4.0",
            "Piper voice trained on the SIWIS French recordings"),
        VoicePack("vits-piper-fr_FR-upmc-medium", PackKind.PIPER, "fr_FR-upmc-medium.onnx", 76, "CC BY-SA 4.0",
            "Piper voice trained on the UPMC French recordings"),
        VoicePack(TA_M, PackKind.PIPER, "ta_IN-rasa_male-medium.onnx", 64, "CC BY 4.0",
            "Piper voice (man) trained on the AI4Bharat Rasa Tamil recordings by Varadhan, Sankar, Raju and Khapra (IIT Madras)",
            urlOverride = "$OWN$TA_M.tar.bz2"),
        VoicePack(TA_F, PackKind.PIPER, "ta_IN-rasa_female-medium.onnx", 64, "CC BY 4.0",
            "Piper voice (woman) trained on the AI4Bharat Rasa Tamil recordings by Varadhan, Sankar, Raju and Khapra (IIT Madras)",
            urlOverride = "$OWN$TA_F.tar.bz2"),
    )

    val voices: List<NaturalVoiceInfo> = listOf(
        // English (Kokoro speaker numbers from its v1.0 voice list)
        NaturalVoiceInfo("kokoro-en-f", "Heart", KOKORO, "en", "female", "American", speakerId = 3, engineLang = "en-us", best = true),
        NaturalVoiceInfo("kokoro-en-m", "Michael", KOKORO, "en", "male", "American", speakerId = 16, engineLang = "en-us"),
        NaturalVoiceInfo("kokoro-en-m2", "Adam", KOKORO, "en", "male", "American", speakerId = 11, engineLang = "en-us"),
        NaturalVoiceInfo("kokoro-en-m3", "Puck", KOKORO, "en", "male", "American", speakerId = 18, engineLang = "en-us"),
        NaturalVoiceInfo("kokoro-en-gb-m", "George", KOKORO, "en", "male", "British", speakerId = 26, engineLang = "en-gb-x-rp"),
        NaturalVoiceInfo("kokoro-en-gb-m2", "Lewis", KOKORO, "en", "male", "British", speakerId = 27, engineLang = "en-gb-x-rp"),
        NaturalVoiceInfo("kokoro-en-gb-f", "Emma", KOKORO, "en", "female", "British", speakerId = 21, engineLang = "en-gb-x-rp"),
        NaturalVoiceInfo("kokoro-en-gb-f2", "Lily", KOKORO, "en", "female", "British", speakerId = 23, engineLang = "en-gb-x-rp"),
        NaturalVoiceInfo("piper-en-f", "LJ", "vits-piper-en_US-ljspeech-medium", "en", "female", "American, smaller download"),
        NaturalVoiceInfo("piper-en-m", "Joe", "vits-piper-en_US-joe-medium", "en", "male", "American, smaller download"),
        // Hindi
        NaturalVoiceInfo("kokoro-hi-f", "Alpha", KOKORO, "hi", "female", "", speakerId = 31, engineLang = "hi", best = true),
        NaturalVoiceInfo("kokoro-hi-m", "Omega", KOKORO, "hi", "male", "", speakerId = 33, engineLang = "hi"),
        // French
        NaturalVoiceInfo("piper-fr-f", "Siwis", "vits-piper-fr_FR-siwis-medium", "fr", "female", "", best = true),
        NaturalVoiceInfo("piper-fr-m", "Pierre", "vits-piper-fr_FR-upmc-medium", "fr", "male", "", speakerId = 1),
        NaturalVoiceInfo("kokoro-fr-f", "Siwis (Kokoro)", KOKORO, "fr", "female", "", speakerId = 30, engineLang = "fr"),
        // Tamil
        NaturalVoiceInfo("piper-ta-f", "Rasa", TA_F, "ta", "female", "", best = true),
        NaturalVoiceInfo("piper-ta-m", "Rasa", TA_M, "ta", "male", ""),
        // German
        NaturalVoiceInfo("piper-de-m", "Thorsten", "vits-piper-de_DE-thorsten-medium", "de", "male", "", best = true),
        NaturalVoiceInfo("piper-de-f", "Kerstin", "vits-piper-de_DE-kerstin-low", "de", "female", "lighter quality"),
    )

    fun pack(id: String): VoicePack = packs.first { it.id == id }
    fun forLang(lang: String): List<NaturalVoiceInfo> = voices.filter { it.lang == lang }
    fun packsForLang(lang: String): List<VoicePack> = forLang(lang).map { it.pack }.distinct()
    fun voice(key: String): NaturalVoiceInfo? = voices.firstOrNull { it.key == key }
    fun packById(id: String): VoicePack? = packs.firstOrNull { it.id == id }
}
