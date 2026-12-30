package tools.fmc.companion

import java.io.File
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Pictures from the web on disk, under cacheDir/images: a file per URL, the least recently used ones dropped past
 * [MAX] bytes. Includes in-flight request deduplication and skips per-write directory scans until past [MAX].
 */
object ImageCache {
    const val MAX = 150L shl 20
    @Volatile private var dir: File? = null
    /** Bytes on disk as last added up; null until the first put. */
    private var total: Long? = null
    private val inFlight = ConcurrentHashMap<String, CompletableDeferred<ByteArray>>()

    fun init(cacheDir: File) {
        if (dir == null) dir = File(cacheDir, "images")
    }

    private fun file(url: String) = dir?.let { d ->
        File(d, MessageDigest.getInstance("SHA-1").digest(url.toByteArray()).joinToString("") { "%02x".format(it) })
    }

    /** The bytes saved for [url], else downloaded once (shared across concurrent callers) and saved. */
    suspend fun bytes(url: String): ByteArray = withContext(Dispatchers.IO) {
        val f = file(url)
        if (f != null && f.isFile) {
            runCatching { f.readBytes() }.getOrNull()?.let { return@withContext it }
        }
        val mine = CompletableDeferred<ByteArray>()
        val existing = inFlight.putIfAbsent(url, mine)
        if (existing != null) return@withContext existing.await()
        try {
            val raw = download(url)
            if (f != null) put(f, raw)
            mine.complete(raw)
            raw
        } catch (t: Throwable) {
            mine.completeExceptionally(t)
            throw t
        } finally {
            inFlight.remove(url, mine)
        }
    }

    @Synchronized private fun put(f: File, raw: ByteArray) {
        runCatching {
            f.parentFile?.mkdirs()
            val tmp = File(f.path + ".tmp")
            tmp.writeBytes(raw)
            tmp.renameTo(f)
        }
        val current = total
        if (current != null && current + raw.size <= MAX) {
            total = current + raw.size
            return
        }
        val files = f.parentFile?.listFiles()?.filter { it.isFile } ?: return
        val sum = files.sumOf { it.length() }
        total = sum
        if (sum <= MAX) return
        val entries = files.map { it.length() to it.lastModified() }
        evict(entries, MAX).forEach { files[it].delete() }
        total = files.filter { it.exists() }.sumOf { it.length() }
    }

    /** Which of (size, last used) to drop, oldest first, to be back under [max] with room to spare (90%). */
    fun evict(entries: List<Pair<Long, Long>>, max: Long): List<Int> {
        var sum = entries.sumOf { it.first }
        if (sum <= max) return emptyList()
        val out = mutableListOf<Int>()
        for (i in entries.indices.sortedBy { entries[it].second }) {
            if (sum <= max * 9 / 10) break
            out += i
            sum -= entries[i].first
        }
        return out
    }
}
