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
) {
    val url: String get() = "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/$id.tar.bz2"
    val title: String get() = when (kind) {
        PackKind.KOKORO -> "Kokoro natural voices (English, Hindi, French)"
        PackKind.PIPER -> "Natural voice pack"
    }
}

/** One natural voice for one language. */
data class NaturalVoiceInfo(
    val key: String,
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
    val label: String get() = "Natural $gender voice" + (if (accent.isNotBlank()) " ($accent)" else "") +
        (if (pack.kind == PackKind.KOKORO) " · Kokoro" else "")
}

object VoiceCatalog {
    private const val KOKORO = "kokoro-int8-multi-lang-v1_0"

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
    )

    val voices: List<NaturalVoiceInfo> = listOf(
        // English
        NaturalVoiceInfo("kokoro-en-f", KOKORO, "en", "female", "American", speakerId = 3, engineLang = "en-us", best = true),
        NaturalVoiceInfo("kokoro-en-m", KOKORO, "en", "male", "American", speakerId = 16, engineLang = "en-us"),
        NaturalVoiceInfo("kokoro-en-gb-f", KOKORO, "en", "female", "British", speakerId = 21, engineLang = "en-gb-x-rp"),
        NaturalVoiceInfo("piper-en-f", "vits-piper-en_US-ljspeech-medium", "en", "female", "American, smaller download"),
        NaturalVoiceInfo("piper-en-m", "vits-piper-en_US-joe-medium", "en", "male", "American, smaller download"),
        // Hindi
        NaturalVoiceInfo("kokoro-hi-f", KOKORO, "hi", "female", "", speakerId = 31, engineLang = "hi", best = true),
        NaturalVoiceInfo("kokoro-hi-m", KOKORO, "hi", "male", "", speakerId = 33, engineLang = "hi"),
        // French
        NaturalVoiceInfo("piper-fr-f", "vits-piper-fr_FR-siwis-medium", "fr", "female", "", best = true),
        NaturalVoiceInfo("piper-fr-m", "vits-piper-fr_FR-upmc-medium", "fr", "male", "", speakerId = 1),
        NaturalVoiceInfo("kokoro-fr-f", KOKORO, "fr", "female", "", speakerId = 30, engineLang = "fr"),
        // German
        NaturalVoiceInfo("piper-de-m", "vits-piper-de_DE-thorsten-medium", "de", "male", "", best = true),
        NaturalVoiceInfo("piper-de-f", "vits-piper-de_DE-kerstin-low", "de", "female", "lighter quality"),
    )

    fun pack(id: String): VoicePack = packs.first { it.id == id }
    fun forLang(lang: String): List<NaturalVoiceInfo> = voices.filter { it.lang == lang }
    fun packsForLang(lang: String): List<VoicePack> = forLang(lang).map { it.pack }.distinct()
    fun voice(key: String): NaturalVoiceInfo? = voices.firstOrNull { it.key == key }
    fun packById(id: String): VoicePack? = packs.firstOrNull { it.id == id }
}
