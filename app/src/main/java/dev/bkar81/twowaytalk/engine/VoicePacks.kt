package dev.bkar81.twowaytalk.engine

import android.content.Context
import android.os.StatFs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.currentCoroutineContext

/** Download state of one natural voice pack. */
data class PackState(
    val installed: Boolean = false,
    val progress: Float? = null,
    val stage: String = "",
    val error: String? = null,
)

/** Downloads, unpacks, lists and deletes natural voice packs. Packs live in the app's private storage. */
class VoicePacks(private val context: Context) {
    private val root = File(context.filesDir, "voices").apply { mkdirs() }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val jobs = HashMap<String, Job>()

    private val _states = MutableStateFlow<Map<String, PackState>>(emptyMap())
    val states: StateFlow<Map<String, PackState>> = _states.asStateFlow()

    init { refresh() }

    fun dir(pack: VoicePack) = File(root, pack.id)
    fun modelFile(pack: VoicePack) = File(dir(pack), pack.modelFile)
    fun isInstalled(pack: VoicePack) = modelFile(pack).exists() && File(dir(pack), "tokens.txt").exists()

    fun refresh() {
        _states.value = VoiceCatalog.packs.associate { p ->
            val old = _states.value[p.id]
            p.id to (if (old?.progress != null) old.copy(installed = isInstalled(p)) else PackState(installed = isInstalled(p)))
        }
    }

    fun installedVoices(lang: String): List<NaturalVoiceInfo> = VoiceCatalog.forLang(lang).filter { isInstalled(it.pack) }

    fun sizeOnDisk(pack: VoicePack): Long = dir(pack).walkBottomUp().filter { it.isFile }.sumOf { it.length() }

    private fun update(id: String, f: (PackState) -> PackState) {
        _states.value = _states.value.toMutableMap().also { it[id] = f(it[id] ?: PackState()) }
    }

    fun download(pack: VoicePack) {
        synchronized(jobs) {
            if (jobs[pack.id]?.isActive == true) return
            jobs[pack.id] = scope.launch {
                update(pack.id) { PackState(installed = false, progress = 0f, stage = "Starting") }
                try {
                    val free = StatFs(context.filesDir.path).availableBytes
                    val need = pack.sizeMb * 1024L * 1024L * 3
                    if (free < need) throw IllegalStateException("Not enough free space. About ${pack.sizeMb * 3} MB is needed while unpacking.")
                    val archive = File(context.cacheDir, "${pack.id}.tar.bz2.part")
                    fetch(pack, archive)
                    update(pack.id) { it.copy(progress = 1f, stage = "Unpacking") }
                    unpack(pack, archive)
                    archive.delete()
                    update(pack.id) { PackState(installed = isInstalled(pack)) }
                    if (!isInstalled(pack)) throw IllegalStateException("The pack was downloaded but its files are not complete.")
                } catch (e: kotlinx.coroutines.CancellationException) {
                    File(context.cacheDir, "${pack.id}.tar.bz2.part").delete()
                    File(root, "${pack.id}.tmp").deleteRecursively()
                    update(pack.id) { PackState(installed = isInstalled(pack)) }
                    throw e
                } catch (e: Exception) {
                    File(root, "${pack.id}.tmp").deleteRecursively()
                    update(pack.id) { PackState(installed = isInstalled(pack), error = e.message ?: "Download failed") }
                }
            }
        }
    }

    fun cancel(pack: VoicePack) { synchronized(jobs) { jobs.remove(pack.id)?.cancel() } }

    fun delete(pack: VoicePack) {
        cancel(pack)
        dir(pack).deleteRecursively()
        update(pack.id) { PackState(installed = false) }
    }

    private suspend fun fetch(pack: VoicePack, out: File) {
        var url = URL(pack.url)
        var conn: HttpURLConnection
        var redirects = 0
        while (true) {
            conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 20000; readTimeout = 30000
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "TwoWayTalk")
            }
            val code = conn.responseCode
            if (code in 300..399 && redirects < 6) {
                val loc = conn.getHeaderField("Location") ?: throw IllegalStateException("Download moved with no address")
                url = URL(url, loc)
                conn.disconnect()
                redirects++
                continue
            }
            if (code != 200) throw IllegalStateException("Download failed (server said $code). Check the internet and try again.")
            break
        }
        val total = conn.contentLengthLong.takeIf { it > 0 } ?: (pack.sizeMb * 1024L * 1024L)
        conn.inputStream.use { input ->
            FileOutputStream(out).use { output ->
                val buf = ByteArray(64 * 1024)
                var done = 0L
                var lastShown = 0L
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val n = input.read(buf)
                    if (n < 0) break
                    output.write(buf, 0, n)
                    done += n
                    if (done - lastShown > 256 * 1024) {
                        lastShown = done
                        val p = (done.toFloat() / total).coerceIn(0f, 0.99f)
                        update(pack.id) { it.copy(progress = p, stage = "Downloading ${done / (1024 * 1024)} of ${total / (1024 * 1024)} MB") }
                    }
                }
            }
        }
        conn.disconnect()
    }

    private suspend fun unpack(pack: VoicePack, archive: File) {
        val tmp = File(root, "${pack.id}.tmp")
        tmp.deleteRecursively(); tmp.mkdirs()
        val base = tmp.canonicalPath + File.separator
        TarArchiveInputStream(BZip2CompressorInputStream(BufferedInputStream(FileInputStream(archive), 1 shl 16))).use { tar ->
            while (true) {
                currentCoroutineContext().ensureActive()
                val e = tar.nextEntry ?: break
                // Drop the top folder name inside the archive.
                val rel = e.name.substringAfter('/', "").trimStart('/')
                if (rel.isBlank()) continue
                if (!keep(rel)) continue
                val target = File(tmp, rel)
                if (!target.canonicalPath.startsWith(base)) continue
                if (e.isDirectory) { target.mkdirs(); continue }
                if (e.isSymbolicLink || e.isLink) continue
                target.parentFile?.mkdirs()
                FileOutputStream(target).use { tar.copyTo(it, 1 shl 16) }
            }
        }
        val final = dir(pack)
        final.deleteRecursively()
        if (!tmp.renameTo(final)) {
            tmp.copyRecursively(final, overwrite = true); tmp.deleteRecursively()
        }
    }

    /** Skip files the voice does not need, like sample audio. */
    private fun keep(rel: String): Boolean {
        val lower = rel.lowercase()
        return !(lower.endsWith(".wav") || lower.endsWith(".mp3") || lower.startsWith("test_wavs/") || lower.startsWith("dict/") || lower.endsWith(".fst"))
    }
}
