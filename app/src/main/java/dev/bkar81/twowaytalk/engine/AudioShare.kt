package dev.bkar81.twowaytalk.engine

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import dev.bkar81.twowaytalk.data.Languages
import dev.bkar81.twowaytalk.data.Prefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Saves a line as an audio file in the same voice the app speaks it with, and shares it. */
class AudioShare(private val context: Context, private val prefs: Prefs, private val voiceOut: VoiceOut) {
    private val dir get() = File(context.cacheDir, "share").apply { mkdirs() }

    suspend fun makeFile(text: String, lang: String): File {
        // Keep the share folder small: only the newest few files.
        dir.listFiles()?.sortedByDescending { it.lastModified() }?.drop(5)?.forEach { it.delete() }
        val name = "TwoWayTalk-${Languages.byCode(lang).englishName}-${System.currentTimeMillis() / 1000}.wav"
        val file = File(dir, name)
        val speed = prefs.speed.value
        when (val c = voiceOut.choiceFor(lang)) {
            is VoiceChoice.Natural -> try {
                val (samples, rate) = voiceOut.natural.synthesize(text, c.voice, speed)
                withContext(Dispatchers.IO) { writeWav(file, samples, rate) }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                voiceOut.phone.synthesizeToFile(text, Languages.byCode(lang).locale, null, speed, file)
            }
            is VoiceChoice.Phone -> voiceOut.phone.synthesizeToFile(text, Languages.byCode(lang).locale, c.voiceName, speed, file)
        }
        return file
    }

    fun share(file: File, withText: String?) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "audio/wav"
            putExtra(Intent.EXTRA_STREAM, uri)
            if (withText != null) putExtra(Intent.EXTRA_TEXT, withText)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(send, "Share voice").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    companion object {
        /** 16-bit mono WAV. */
        fun writeWav(file: File, samples: FloatArray, rate: Int) {
            val dataLen = samples.size * 2
            val buf = ByteBuffer.allocate(44 + dataLen).order(ByteOrder.LITTLE_ENDIAN)
            buf.put("RIFF".toByteArray()); buf.putInt(36 + dataLen); buf.put("WAVE".toByteArray())
            buf.put("fmt ".toByteArray()); buf.putInt(16); buf.putShort(1); buf.putShort(1)
            buf.putInt(rate); buf.putInt(rate * 2); buf.putShort(2); buf.putShort(16)
            buf.put("data".toByteArray()); buf.putInt(dataLen)
            for (s in samples) buf.putShort((s.coerceIn(-1f, 1f) * 32767f).toInt().toShort())
            FileOutputStream(file).use { it.write(buf.array()) }
        }
    }
}
