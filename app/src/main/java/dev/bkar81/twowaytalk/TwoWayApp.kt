package dev.bkar81.twowaytalk

import android.app.Application
import dev.bkar81.twowaytalk.data.HistoryStore
import dev.bkar81.twowaytalk.data.Prefs
import dev.bkar81.twowaytalk.engine.NaturalVoice
import dev.bkar81.twowaytalk.engine.PhoneVoice
import dev.bkar81.twowaytalk.engine.SpeechIn
import dev.bkar81.twowaytalk.engine.TranslateEngine
import dev.bkar81.twowaytalk.engine.VoiceOut
import dev.bkar81.twowaytalk.engine.VoicePacks

class TwoWayApp : Application() {
    lateinit var prefs: Prefs; private set
    lateinit var history: HistoryStore; private set
    lateinit var translate: TranslateEngine; private set
    lateinit var packs: VoicePacks; private set
    lateinit var voiceOut: VoiceOut; private set
    lateinit var speechIn: SpeechIn; private set
    lateinit var audioShare: dev.bkar81.twowaytalk.engine.AudioShare; private set

    /** Debug builds only: the sample conversation to show. */
    var demoSession: Long? = null

    override fun onCreate() {
        super.onCreate()
        prefs = Prefs(this)
        history = HistoryStore(this)
        translate = TranslateEngine()
        packs = VoicePacks(this)
        val phone = PhoneVoice(this)
        voiceOut = VoiceOut(prefs, packs, NaturalVoice(packs), phone)
        speechIn = SpeechIn(this).also { s -> s.onDetectionWorked = { prefs.markAutoDetectWorked() } }
        audioShare = dev.bkar81.twowaytalk.engine.AudioShare(this, prefs, voiceOut)
        phone.init()
    }
}
