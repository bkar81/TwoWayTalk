package dev.bkar81.twowaytalk.data

import com.google.mlkit.nl.translate.TranslateLanguage
import java.util.Locale

/**
 * One language the app can use. [code] is the translation language code,
 * [speechTag] is the BCP-47 tag used for listening and speaking.
 */
data class Lang(
    val code: String,
    val englishName: String,
    val nativeName: String,
    val speechTag: String,
    val featured: Boolean,
) {
    val locale: Locale get() = Locale.forLanguageTag(speechTag)
    val label: String get() = if (nativeName.equals(englishName, true)) englishName else "$nativeName · $englishName"
}

object Languages {
    /** The languages shown first, in this order. */
    private val featuredCodes = listOf("ta", "hi", "en", "te", "kn", "fr", "de")

    /** Languages left out on purpose. */
    private val excluded = setOf("ml")

    /** Region used for listening and speaking when the language alone is not enough. */
    private val regions = mapOf(
        "ta" to "ta-IN", "hi" to "hi-IN", "te" to "te-IN", "kn" to "kn-IN", "mr" to "mr-IN",
        "gu" to "gu-IN", "bn" to "bn-IN", "ur" to "ur-IN",
        "fr" to "fr-FR", "de" to "de-DE", "es" to "es-ES", "it" to "it-IT", "pt" to "pt-PT",
        "nl" to "nl-NL", "ja" to "ja-JP", "ko" to "ko-KR", "zh" to "zh-CN", "ru" to "ru-RU",
        "ar" to "ar-SA", "tr" to "tr-TR", "pl" to "pl-PL", "sv" to "sv-SE", "da" to "da-DK",
        "no" to "nb-NO", "fi" to "fi-FI", "el" to "el-GR", "cs" to "cs-CZ", "hu" to "hu-HU",
        "ro" to "ro-RO", "uk" to "uk-UA", "th" to "th-TH", "vi" to "vi-VN", "id" to "id-ID",
        "ms" to "ms-MY", "he" to "he-IL", "fa" to "fa-IR", "sw" to "sw-KE", "tl" to "fil-PH",
    )

    val all: List<Lang> by lazy {
        val codes = TranslateLanguage.getAllLanguages().filter { it !in excluded }
        val list = codes.map { code ->
            val tag = regions[code] ?: code
            val loc = Locale.forLanguageTag(tag)
            val english = Locale.forLanguageTag(code).getDisplayLanguage(Locale.ENGLISH)
                .replaceFirstChar { it.titlecase(Locale.ENGLISH) }
            val native = Locale.forLanguageTag(code).getDisplayLanguage(loc)
                .replaceFirstChar { it.titlecase(loc) }
            Lang(code, english, native, tag, code in featuredCodes)
        }
        val featured = featuredCodes.mapNotNull { c -> list.firstOrNull { it.code == c } }
        featured + list.filter { !it.featured }.sortedBy { it.englishName }
    }

    fun byCode(code: String): Lang = all.firstOrNull { it.code == code }
        ?: Lang(code, code, code, code, false)

    private val samples = mapOf(
        "en" to "Hello! Nice to meet you. Where is the railway station?",
        "ta" to "வணக்கம்! உங்களைச் சந்தித்ததில் மகிழ்ச்சி. ரயில் நிலையம் எங்கே இருக்கிறது?",
        "hi" to "नमस्ते! आपसे मिलकर खुशी हुई। रेलवे स्टेशन कहाँ है?",
        "te" to "నమస్కారం! మిమ్మల్ని కలవడం సంతోషంగా ఉంది. రైల్వే స్టేషన్ ఎక్కడ ఉంది?",
        "kn" to "ನಮಸ್ಕಾರ! ನಿಮ್ಮನ್ನು ಭೇಟಿಯಾಗಿ ಸಂತೋಷವಾಯಿತು. ರೈಲು ನಿಲ್ದಾಣ ಎಲ್ಲಿದೆ?",
        "fr" to "Bonjour ! Enchanté de vous rencontrer. Où est la gare ?",
        "de" to "Hallo! Schön, Sie kennenzulernen. Wo ist der Bahnhof?",
    )

    /** A short sentence for trying a voice. Null when there is no ready-made sample. */
    fun sample(code: String): String? = samples[code]

    /** English uses the accent chosen in settings for listening. */
    fun listeningTag(lang: Lang, englishAccent: String): String =
        if (lang.code == "en") englishAccent else lang.speechTag
}
