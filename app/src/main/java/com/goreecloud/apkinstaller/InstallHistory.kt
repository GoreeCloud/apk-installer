package com.goreecloud.apkinstaller

import android.content.Context
import android.util.AtomicFile
import java.io.File
import java.net.URLDecoder
import java.net.URLEncoder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** One finished attempt. It stays on the device and is a record, not proof of what is installed now. */
internal data class HistoryEntry(
    val time: Long, val packageName: String, val label: String, val version: String, val versionCode: Long,
    val size: Long, val sha256: String, val signer: String, val parts: Int, val status: Int, val reason: String,
    /** The version that was replaced, empty for a new app, or null when that is not known. */
    val previous: String? = null
) {
    val succeeded: Boolean get() = status == 0
}

internal const val HISTORY_LIMIT = 200
/** Records from before 0.3.0 have no field for the version that was replaced. */
private val HISTORY_FIELDS = 11..12

internal fun encodeHistory(e: HistoryEntry): String =
    listOf(e.time, e.packageName, e.label, e.version, e.versionCode, e.size, e.sha256, e.signer, e.parts, e.status, e.reason, e.previous?.let { "=$it" } ?: "?")
        .joinToString("\t") { URLEncoder.encode(it.toString(), "UTF-8") }

/** Null for a damaged line, so one bad record never hides the others. */
internal fun decodeHistory(line: String): HistoryEntry? = runCatching {
    require(line.length <= 8192)
    val f = line.split('\t').map { URLDecoder.decode(it, "UTF-8") }
    require(f.size in HISTORY_FIELDS)
    HistoryEntry(f[0].toLong(), f[1], f[2], f[3], f[4].toLong(), f[5].toLong(), f[6], f[7], f[8].toInt(), f[9].toInt(), f[10],
        f.getOrNull(11)?.takeIf { it.startsWith("=") }?.drop(1))
}.getOrNull()

internal fun searchHistory(entries: List<HistoryEntry>, query: String): List<HistoryEntry> {
    val q = query.trim()
    return if (q.isEmpty()) entries else entries.filter {
        it.label.contains(q, true) || it.packageName.contains(q, true) || it.version.contains(q, true) ||
            it.sha256.startsWith(q, true)
    }
}

/** Spreadsheet export. A leading formula character is neutralized because labels come from APKs. */
internal fun historyCsv(entries: List<HistoryEntry>): String {
    fun cell(value: Any): String {
        val raw = value.toString()
        val safe = if (raw.firstOrNull() in listOf('=', '+', '-', '@', '\t')) "'$raw" else raw
        return "\"" + safe.replace("\"", "\"\"") + "\""
    }
    val head = listOf("Time (UTC)", "App", "Package", "Version", "Version code", "Result", "Reason", "Parts", "Size", "SHA-256", "Signer SHA-256")
    return (listOf(head) + entries.map { e ->
        listOf(java.time.Instant.ofEpochMilli(e.time), e.label, e.packageName, e.version, e.versionCode,
            if (e.succeeded) "Installed" else "Not installed", e.reason, e.parts, e.size, e.sha256, e.signer)
    }).joinToString("\r\n", postfix = "\r\n") { row -> row.joinToString(",") { cell(it) } }
}

internal object InstallHistory {
    // One writer at a time, off the main thread.
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
    private val mutable = MutableStateFlow<List<HistoryEntry>>(emptyList())
    val entries = mutable.asStateFlow()
    private val broken = MutableStateFlow(false)
    /** The file is there but could not be read. */
    val unreadable = broken.asStateFlow()
    private var loaded = false

    private fun file(c: Context) = AtomicFile(File(c.filesDir, "history.tsv"))

    private fun read(c: Context) {
        if (loaded) return
        val source = file(c)
        mutable.value = runCatching {
            source.openRead().bufferedReader().useLines { lines ->
                lines.take(HISTORY_LIMIT).mapNotNull(::decodeHistory).toList()
            }
        }.onFailure { broken.value = source.baseFile.exists() }.getOrDefault(emptyList())
        loaded = true
    }

    private fun write(c: Context, entries: List<HistoryEntry>) {
        val target = file(c)
        val stream = target.startWrite()
        try {
            stream.write(entries.joinToString("\n") { encodeHistory(it) }.toByteArray())
            target.finishWrite(stream)
            mutable.value = entries
            broken.value = false
        } catch (e: Exception) {
            target.failWrite(stream)
        }
    }

    fun load(c: Context) { scope.launch { read(c) } }
    /** Returns once the records have been read. */
    suspend fun settle(c: Context) = withContext(scope.coroutineContext.minusKey(Job)) { read(c) }
    fun add(c: Context, entry: HistoryEntry) {
        scope.launch { read(c); write(c, (listOf(entry) + mutable.value).take(HISTORY_LIMIT)) }
    }
    fun remove(c: Context, entry: HistoryEntry) { scope.launch { read(c); write(c, mutable.value - entry) } }
    fun clear(c: Context) { scope.launch { read(c); write(c, emptyList()) } }
}
