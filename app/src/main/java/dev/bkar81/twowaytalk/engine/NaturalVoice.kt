package dev.bkar81.twowaytalk.engine

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.GenerationConfig
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsKokoroModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.Executors

/**
 * Offline neural voices run on the phone with the open-source sherpa-onnx engine (Apache 2.0).
 * Speech is made one sentence at a time: the first sentence plays while the next one is being made,
 * so speaking starts quickly and flows with natural pauses.
 */
class NaturalVoice(private val packs: VoicePacks) {
    private val gen = Executors.newSingleThreadExecutor { r -> Thread(r, "natural-voice").apply { priority = Thread.MAX_PRIORITY } }
        .asCoroutineDispatcher()
    private var loadedId: String? = null
    private var loaded: OfflineTts? = null

    private suspend fun engineFor(pack: VoicePack, firstLang: String): OfflineTts = withContext(gen) {
        loaded?.takeIf { loadedId == pack.id }?.let { return@withContext it }
        loaded?.release()
        loaded = null; loadedId = null
        val dir = packs.dir(pack)
        val espeak = File(dir, "espeak-ng-data")
        val threads = Runtime.getRuntime().availableProcessors().coerceIn(1, 4).let { if (it > 2) it - 1 else it }
        val dataDir = if (espeak.exists()) espeak.absolutePath else ""
        val model = File(dir, pack.modelFile).absolutePath
        val tokens = File(dir, "tokens.txt").absolutePath
        val config = OfflineTtsConfig(
            model = OfflineTtsModelConfig(
                vits = if (pack.kind == PackKind.PIPER) OfflineTtsVitsModelConfig(
                    model = model, tokens = tokens, dataDir = dataDir, lengthScale = 1.0f,
                ) else OfflineTtsVitsModelConfig(),
                kokoro = if (pack.kind == PackKind.KOKORO) OfflineTtsKokoroModelConfig(
                    model = model,
                    voices = File(dir, "voices.bin").absolutePath,
                    tokens = tokens,
                    dataDir = dataDir,
                    lang = firstLang.ifBlank { "en-us" },
                ) else OfflineTtsKokoroModelConfig(),
                numThreads = threads,
                debug = false,
                provider = "cpu",
            ),
            maxNumSentences = 1,
            silenceScale = 0.2f,
        )
        val tts = OfflineTts(assetManager = null, config = config)
        loaded = tts; loadedId = pack.id
        tts
    }

    /** Loads the voice ahead of time so the first line speaks faster. */
    suspend fun warmUp(voice: NaturalVoiceInfo) { runCatching { engineFor(voice.pack, voice.engineLang) } }

    suspend fun speak(text: String, voice: NaturalVoiceInfo, speed: Float) = coroutineScope {
        val pack = voice.pack
        val tts = engineFor(pack, voice.engineLang)
        val sampleRate = withContext(gen) { tts.sampleRate() }
        val sentences = Sentences.split(text)
        if (sentences.isEmpty()) return@coroutineScope
        val audio = Channel<FloatArray>(capacity = 2)
        var made = 0
        launch(gen) {
            try {
                for (s in sentences) {
                    if (!isActive) break
                    val out = if (pack.kind == PackKind.KOKORO && voice.engineLang.isNotBlank()) {
                        tts.generateWithConfig(s, GenerationConfig(sid = voice.speakerId, speed = speed, extra = mapOf("lang" to voice.engineLang)))
                    } else {
                        tts.generate(text = s, sid = voice.speakerId, speed = speed)
                    }
                    val samples: FloatArray? = out.samples
                    if (samples != null && samples.isNotEmpty()) { made++; audio.send(samples) }
                }
            } finally {
                audio.close()
            }
        }
        withContext(Dispatchers.IO) { play(audio, sampleRate) }
        // Nothing could be made (for example, text the voice can't read): let the caller use the phone voice.
        if (made == 0) throw IllegalStateException("The natural voice made no sound for this text")
    }

    /** Makes the whole text as one piece of audio, for sharing. Returns samples and sample rate. */
    suspend fun synthesize(text: String, voice: NaturalVoiceInfo, speed: Float): Pair<FloatArray, Int> = withContext(gen) {
        val pack = voice.pack
        val tts = engineFor(pack, voice.engineLang)
        val rate = tts.sampleRate()
        val pause = FloatArray(rate * 25 / 100)
        val parts = ArrayList<FloatArray>()
        for (s in Sentences.split(text)) {
            val out = if (pack.kind == PackKind.KOKORO && voice.engineLang.isNotBlank()) {
                tts.generateWithConfig(s, GenerationConfig(sid = voice.speakerId, speed = speed, extra = mapOf("lang" to voice.engineLang)))
            } else {
                tts.generate(text = s, sid = voice.speakerId, speed = speed)
            }
            val samples: FloatArray? = out.samples
            if (samples != null && samples.isNotEmpty()) { if (parts.isNotEmpty()) parts.add(pause); parts.add(samples) }
        }
        if (parts.isEmpty()) throw IllegalStateException("The natural voice made no sound for this text")
        val all = FloatArray(parts.sumOf { it.size })
        var o = 0
        for (p in parts) { System.arraycopy(p, 0, all, o, p.size); o += p.size }
        all to rate
    }

    private suspend fun play(audio: Channel<FloatArray>, sampleRate: Int) = coroutineScope {
        val minBuf = AudioTrack.getMinBufferSize(sampleRate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_FLOAT)
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(maxOf(minBuf, sampleRate * 4 / 2))
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
        var written = 0L
        try {
            track.play()
            val pause = FloatArray(sampleRate * 12 / 100) // short breath between sentences
            var first = true
            for (samples in audio) {
                if (!first) written += writeAll(track, pause)
                written += writeAll(track, samples)
                first = false
            }
            if (written > 0) {
                // A little silence so short replies are played out, then let the track finish.
                written += writeAll(track, FloatArray(sampleRate / 4))
                runCatching { track.stop() }
                val deadline = System.currentTimeMillis() + written * 1000 / sampleRate + 2500
                while (isActive && track.playbackHeadPosition.toLong() < written && System.currentTimeMillis() < deadline) delay(25)
            }
        } finally {
            runCatching { track.pause(); track.flush() }
            runCatching { track.release() }
        }
    }

    private suspend fun writeAll(track: AudioTrack, data: FloatArray): Long = coroutineScope {
        var off = 0
        val chunk = 4096
        while (off < data.size && isActive) {
            val n = track.write(data, off, minOf(chunk, data.size - off), AudioTrack.WRITE_BLOCKING)
            if (n <= 0) break
            off += n
        }
        off.toLong()
    }

    fun unload() {
        val t = loaded
        loaded = null; loadedId = null
        if (t != null) runCatching { t.release() }
    }
}

object Sentences {
    private val enders = Regex("(?<=[.!?।॥。？！])\\s+|\\n+")

    fun split(text: String): List<String> {
        val raw = text.trim().split(enders).map { it.trim() }.filter { it.isNotEmpty() }
        val merged = ArrayList<String>()
        var carry = ""
        for (s in raw) {
            val joined = if (carry.isEmpty()) s else "$carry $s"
            if (joined.length < 14) carry = joined else { merged.add(joined); carry = "" }
        }
        if (carry.isNotEmpty()) {
            if (merged.isNotEmpty() && carry.length < 14) merged[merged.size - 1] = merged.last() + " " + carry
            else merged.add(carry)
        }
        return merged.flatMap { breakLong(it) }
    }

    private fun breakLong(s: String, max: Int = 220): List<String> {
        if (s.length <= max) return listOf(s)
        val parts = ArrayList<String>()
        var rest = s
        while (rest.length > max) {
            val window = rest.substring(0, max)
            var cut = maxOf(window.lastIndexOf(", "), window.lastIndexOf("; "), window.lastIndexOf("، "))
            if (cut < max / 3) cut = window.lastIndexOf(' ')
            if (cut < max / 3) cut = max - 1
            parts.add(rest.substring(0, cut + 1).trim())
            rest = rest.substring(cut + 1).trim()
        }
        if (rest.isNotEmpty()) parts.add(rest)
        return parts
    }
}
