package com.ldacmanager.android.util

import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.Executor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal interface HistoryStore {
    fun read(): List<String>
    fun write(lines: List<String>, current: () -> Boolean)
    fun clear()
}

// Callers update the in-memory snapshot immediately. Only the serial executor
// touches the store. Its lock is never held by a caller waiting for file I/O.
internal class DiagnosticHistory(
    private val worker: Executor,
    private val now: () -> OffsetDateTime = OffsetDateTime::now
) {
    companion object {
        const val LIMIT = 200
        private val format = DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ssXXX")
    }

    private val history = MutableStateFlow<List<String>>(emptyList())
    val entries = history.asStateFlow()
    private val notice = MutableStateFlow<String?>(null)
    val status = notice.asStateFlow()
    private val labels = mutableMapOf<String, Int>()
    private var store: HistoryStore? = null
    private var generation = 0L
    private var needsClear = false
    private var queued = false

    @Synchronized
    fun initialize(storage: HistoryStore) {
        if (store != null) return
        store = storage
        val before = generation
        val hadEvents = history.value.isNotEmpty()
        worker.execute {
            val previous = runCatching {
                storage.read().take(LIMIT).mapNotNull(::validated)
            }
            synchronized(this) {
                if (before != generation || needsClear) return@synchronized
                previous.onSuccess { history.value = (history.value + it).take(LIMIT) }
                    .onFailure { notice.value = "Could not load earlier logs." }
            }
        }
        if (hadEvents || needsClear) enqueue()
    }

    private fun validated(line: String): String? {
        if (!line.startsWith('[') || line.length > DiagnosticText.MAX_MESSAGE + 30) return null
        val stamp = line.substringBefore("] ").drop(1)
        if (runCatching { OffsetDateTime.parse(stamp, format) }.isFailure) return null
        val message = DiagnosticText.sanitize(line.substringAfter("] ", ""))
        return if (message.isEmpty()) null else "[$stamp] $message"
    }

    @Synchronized
    fun log(message: String, address: String? = null) {
        val prefix = if (address == null) "" else {
            val label = labels.getOrPut(address.uppercase()) { labels.size + 1 }
            "Device $label · "
        }
        val event = DiagnosticText.sanitize(prefix + message)
        if (event.isEmpty()) return
        val line = "[${now().format(format)}] $event"
        history.value = (listOf(line) + history.value).take(LIMIT)
        enqueue()
    }

    @Synchronized
    fun clear() {
        generation++
        needsClear = true
        labels.clear()
        history.value = emptyList()
        notice.value = "Clearing saved logs…"
        enqueue()
    }

    @Synchronized
    private fun current(version: Long) = generation == version

    // Coalesce a burst into one snapshot, with at most one follow-up while writing.
    private fun enqueue() {
        val storage = store ?: return
        if (queued) return
        queued = true
        worker.execute {
            val (version, clear, snapshot) = synchronized(this) {
                queued = false
                Triple(generation, needsClear, history.value)
            }
            var cleared = false
            val result = runCatching {
                if (clear) {
                    storage.clear()
                    cleared = true
                }
                if (snapshot.isNotEmpty() && current(version)) {
                    storage.write(snapshot) { current(version) }
                }
            }
            synchronized(this) {
                if (current(version)) {
                    if (cleared) needsClear = false
                    notice.value = when {
                        needsClear -> "Saved logs could not be cleared. Try Clear again."
                        result.isFailure -> "Could not save logs. Recent events are in memory only."
                        else -> null
                    }
                }
            }
        }
    }
}
