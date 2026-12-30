package dev.bkar81.twowaytalk.data

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

enum class Speaker { ME, THEM }

/** One spoken or typed line and its translation. */
data class Line(
    val id: Long,
    val time: Long,
    val session: Long,
    val speaker: Speaker,
    val fromLang: String,
    val toLang: String,
    val original: String,
    val translated: String,
    val typed: Boolean,
) {
    fun toJson() = JSONObject().apply {
        put("id", id); put("time", time); put("session", session); put("speaker", speaker.name)
        put("from", fromLang); put("to", toLang); put("orig", original); put("tr", translated); put("typed", typed)
    }

    companion object {
        fun fromJson(o: JSONObject) = Line(
            id = o.getLong("id"), time = o.getLong("time"), session = o.optLong("session", o.getLong("time")),
            speaker = runCatching { Speaker.valueOf(o.getString("speaker")) }.getOrDefault(Speaker.ME),
            fromLang = o.getString("from"), toLang = o.getString("to"),
            original = o.getString("orig"), translated = o.getString("tr"), typed = o.optBoolean("typed", false),
        )
    }
}

/** Conversation history saved in a private file on the phone. Never leaves the phone unless shared. */
class HistoryStore(context: Context) {
    private val file = File(context.filesDir, "history.json")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _lines = MutableStateFlow<List<Line>>(emptyList())
    val lines: StateFlow<List<Line>> = _lines.asStateFlow()

    init {
        _lines.value = runCatching {
            if (!file.exists()) emptyList() else {
                val arr = JSONArray(file.readText())
                (0 until arr.length()).map { Line.fromJson(arr.getJSONObject(it)) }
            }
        }.getOrDefault(emptyList())
    }

    @Synchronized
    fun add(line: Line) {
        _lines.value = (_lines.value + line).takeLast(MAX_LINES)
        save()
    }

    @Synchronized
    fun delete(id: Long) {
        _lines.value = _lines.value.filter { it.id != id }
        save()
    }

    @Synchronized
    fun deleteSession(session: Long) {
        _lines.value = _lines.value.filter { it.session != session }
        save()
    }

    @Synchronized
    fun clear() {
        _lines.value = emptyList()
        save()
    }

    private fun save() {
        val snapshot = _lines.value
        scope.launch {
            synchronized(file) {
                val arr = JSONArray()
                snapshot.forEach { arr.put(it.toJson()) }
                val tmp = File(file.parentFile, "history.json.tmp")
                tmp.writeText(arr.toString())
                tmp.renameTo(file)
            }
        }
    }

    companion object {
        const val MAX_LINES = 5000

        fun asText(lines: List<Line>): String = lines.joinToString("\n\n") { l ->
            val from = Languages.byCode(l.fromLang).englishName
            val to = Languages.byCode(l.toLang).englishName
            "${l.original}  ($from)\n${l.translated}  ($to)"
        }
    }
}
