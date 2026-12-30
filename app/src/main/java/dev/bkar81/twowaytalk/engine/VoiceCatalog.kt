package dev.bkar81.twowaytalk.engine

/**
 * A natural (neural) voice that can be downloaded once and then works offline.
 * Packs are the free voice models published for the open-source sherpa-onnx speech engine.
 */
data class VoicePack(
    val id: String,
    val lang: String,
    val gender: String,
    val accent: String,
    val modelFile: String,
    val sizeMb: Int,
    val licence: String,
    val source: String,
    val speakerId: Int = 0,
) {
    val url: String get() = "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/$id.tar.bz2"
    val label: String get() = "Natural $gender voice" + if (accent.isNotBlank()) " ($accent)" else ""
}

object VoiceCatalog {
    val packs: List<VoicePack> = listOf(
        // English
        VoicePack("vits-piper-en_GB-southern_english_female-medium", "en", "female", "British", "en_GB-southern_english_female-medium.onnx", 64,
            "CC BY-SA 4.0", "Piper voice trained on the OpenSLR 83 UK English dialect recordings"),
        VoicePack("vits-piper-en_GB-southern_english_male-medium", "en", "male", "British", "en_GB-southern_english_male-medium.onnx", 64,
            "CC BY-SA 4.0", "Piper voice trained on the OpenSLR 83 UK English dialect recordings"),
        VoicePack("vits-piper-en_US-ljspeech-medium", "en", "female", "American", "en_US-ljspeech-medium.onnx", 64,
            "Public domain", "Piper voice trained on the LJ Speech recordings"),
        // German
        VoicePack("vits-piper-de_DE-thorsten-medium", "de", "male", "", "de_DE-thorsten-medium.onnx", 64,
            "CC0 1.0", "Piper voice trained on the Thorsten German voice recordings"),
        // French
        VoicePack("vits-piper-fr_FR-siwis-medium", "fr", "female", "", "fr_FR-siwis-medium.onnx", 64,
            "CC BY 4.0", "Piper voice trained on the SIWIS French speech recordings"),
        // Hindi
        VoicePack("vits-piper-hi_IN-priyamvada-medium", "hi", "female", "", "hi_IN-priyamvada-medium.onnx", 64,
            "Check", "Piper Hindi voice"),
        VoicePack("vits-piper-hi_IN-pratham-medium", "hi", "male", "", "hi_IN-pratham-medium.onnx", 64,
            "Check", "Piper Hindi voice"),
    )

    fun forLang(lang: String): List<VoicePack> = packs.filter { it.lang == lang }
    fun byId(id: String): VoicePack? = packs.firstOrNull { it.id == id }
}
