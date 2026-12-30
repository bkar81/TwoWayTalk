package dev.bkar81.twowaytalk.engine

import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.translate.TranslateRemoteModel
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await

/** On-device translation. Each language needs a one-time pack download (~30 MB). English is built in. */
class TranslateEngine {
    private val modelManager = RemoteModelManager.getInstance()
    private val clients = HashMap<String, Translator>()

    private val _downloaded = MutableStateFlow<Set<String>>(setOf("en"))
    val downloaded: StateFlow<Set<String>> = _downloaded.asStateFlow()

    private val _downloading = MutableStateFlow<Set<String>>(emptySet())
    val downloading: StateFlow<Set<String>> = _downloading.asStateFlow()

    suspend fun refresh() {
        runCatching {
            val models = modelManager.getDownloadedModels(TranslateRemoteModel::class.java).await()
            _downloaded.value = models.map { it.language }.toSet() + "en"
        }
    }

    fun isReady(code: String) = code == "en" || code in _downloaded.value

    suspend fun download(code: String): Result<Unit> {
        if (code == "en") return Result.success(Unit)
        _downloading.value = _downloading.value + code
        return try {
            val model = TranslateRemoteModel.Builder(code).build()
            modelManager.download(model, DownloadConditions.Builder().build()).await()
            refresh()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            _downloading.value = _downloading.value - code
        }
    }

    suspend fun delete(code: String): Result<Unit> {
        if (code == "en") return Result.success(Unit)
        return try {
            synchronized(clients) {
                clients.keys.filter { it.contains(code) }.forEach { k -> clients.remove(k)?.close() }
            }
            modelManager.deleteDownloadedModel(TranslateRemoteModel.Builder(code).build()).await()
            refresh()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /** Translates [text]. Fails with [MissingPackException] when a pack is not on the phone. */
    suspend fun translate(text: String, from: String, to: String): String {
        if (from == to || text.isBlank()) return text
        val missing = listOf(from, to).filter { !isReady(it) }
        if (missing.isNotEmpty()) {
            refresh()
            val still = missing.filter { !isReady(it) }
            if (still.isNotEmpty()) throw MissingPackException(still)
        }
        val key = "$from>$to"
        val client = synchronized(clients) {
            clients.getOrPut(key) {
                Translation.getClient(
                    TranslatorOptions.Builder().setSourceLanguage(from).setTargetLanguage(to).build()
                )
            }
        }
        runCatching { client.downloadModelIfNeeded(DownloadConditions.Builder().build()).await() }
        return client.translate(text).await()
    }

    class MissingPackException(val langs: List<String>) : Exception("Translation pack missing: $langs")

    companion object {
        const val PACK_SIZE_MB = 30
    }
}
