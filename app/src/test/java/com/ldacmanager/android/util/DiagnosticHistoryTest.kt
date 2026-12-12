package com.ldacmanager.android.util

import java.io.IOException
import java.time.OffsetDateTime
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DiagnosticHistoryTest {
    @get:Rule val tmp = TemporaryFolder()
    private val tasks = ConcurrentLinkedQueue<Runnable>()
    private val worker = Executor { tasks.add(it) }
    private val time = OffsetDateTime.parse("2026-12-12T18:31:47+03:00")
    private val disk = DiagnosticFile { tmp.root }
    private val file get() = tmp.root.resolve("diagnostics/history.txt")
    private fun drain() {
        while (true) (tasks.poll() ?: return).run()
    }
    private fun open(store: HistoryStore = disk) =
        DiagnosticHistory(worker) { time }.also { it.initialize(store) }

    @Test fun serviceColdStartMergesNewEventsBeforeLoadAndPreservesOriginalTime() {
        open().log("Companion service started")
        drain()
        val next = DiagnosticHistory(worker) { time.plusDays(1) }
        next.initialize(disk)
        next.log("Companion event: CONNECTED")
        drain()
        assertEquals(listOf(
            "[2026-12-13 18:31:47+03:00] Companion event: CONNECTED",
            "[2026-12-12 18:31:47+03:00] Companion service started"
        ), next.entries.value)
        val reopened = open()
        drain()
        assertEquals(next.entries.value, reopened.entries.value)
    }

    @Test fun newestTwoHundredPersistAndBurstCoalesces() {
        val history = open()
        drain()
        repeat(305) { history.log("event $it") }
        assertEquals(1, tasks.size)
        drain()
        val reopened = open()
        drain()
        val lines = reopened.entries.value
        assertEquals(200, lines.size)
        assertTrue(lines.first().endsWith("event 304"))
        assertTrue(lines.last().endsWith("event 105"))
        assertEquals(history.entries.value, lines)
    }

    @Test fun oversizedMessageBoundedOnDiskAndInMemory() {
        val history = open()
        history.log("x".repeat(100000))
        drain()
        assertEquals(256, history.entries.value.single().substringAfter("] ").length)
        assertTrue(file.length() < 300)
    }

    @Test fun concurrentProducersDoNotLoseOrDuplicateEvents() {
        val history = open()
        val pool = Executors.newFixedThreadPool(6)
        try {
            (1..180).map { n -> pool.submit { history.log("entry $n") } }.forEach { it.get() }
        } finally {
            pool.shutdown()
        }
        drain()
        assertEquals(180, history.entries.value.toSet().size)
        val reopened = open()
        drain()
        assertEquals(history.entries.value, reopened.entries.value)
    }

    @Test fun clearImmediatelyEmptiesUiAndDeletesHistory() {
        val history = open()
        history.log("before")
        drain()
        history.clear()
        assertTrue(history.entries.value.isEmpty())
        drain()
        assertFalse(file.exists())
        val restarted = open()
        drain()
        assertTrue(restarted.entries.value.isEmpty())
    }

    @Test fun clearBeforeColdReadAndPendingSaveKeepsOnlyPostClearEvents() {
        open().log("on disk")
        drain()
        val history = open()
        history.log("queued")
        history.clear()
        history.log("after")
        drain()
        val reopened = open()
        drain()
        assertTrue(reopened.entries.value.single().endsWith("after"))
    }

    @Test fun clearDuringWriteInvalidatesStagedSnapshot() {
        lateinit var history: DiagnosticHistory
        var first = true
        history = open(object : HistoryStore by disk {
            override fun write(lines: List<String>, current: () -> Boolean) {
                if (first) {
                    first = false
                    history.clear()
                    history.log("new event")
                    assertFalse(current())
                }
                disk.write(lines, current)
            }
        })
        history.log("old event")
        drain()
        val restarted = open()
        drain()
        assertTrue(restarted.entries.value.single().endsWith("new event"))
        assertNull(history.status.value)
    }

    @Test fun malformedPartialAndStagingRecordsAreNotRestored() {
        open().log("valid")
        drain()
        file.appendText("garbage\n[bad] invalid\n[2026-12-12 18:31:47+03:00] truncated")
        val staging = file.resolveSibling("history.tmp")
        staging.writeText("interrupted write")
        val restarted = open()
        drain()
        assertTrue(restarted.entries.value.single().endsWith("valid"))
        assertFalse(staging.exists())
    }

    @Test fun storageFailuresAreNonFatalAndFailedClearCanBeRetried() {
        var broken = true
        val history = open(object : HistoryStore by disk {
            override fun read(): List<String> = throw IOException("unreadable")
            override fun write(lines: List<String>, current: () -> Boolean) {
                if (broken) throw IOException("full")
                disk.write(lines, current)
            }
            override fun clear() {
                if (broken) throw IOException("denied")
                disk.clear()
            }
        })
        drain()
        assertNotNull(history.status.value)
        history.log("in memory")
        drain()
        assertTrue(history.entries.value.single().endsWith("in memory"))
        assertNotNull(history.status.value)
        history.clear()
        drain()
        assertTrue(history.entries.value.isEmpty())
        assertTrue(history.status.value!!.contains("cleared"))
        broken = false
        history.log("recovered")
        drain()
        assertNull(history.status.value)
        assertTrue(disk.read().single().endsWith("recovered"))
    }

    @Test fun persistenceReceivesSanitizedMessagesAndSessionLocalLabels() {
        val history = open()
        history.log("associationId=83712 AA:BB:CC:DD:EE:FF", "AA:BB:CC:DD:EE:FF")
        history.log("AAC", "11:22:33:44:55:66")
        history.log("LDAC", "aa:bb:cc:dd:ee:ff")
        drain()
        val text = file.readText()
        assertFalse(text.contains("83712"))
        assertFalse(text.contains("AA:BB"))
        assertFalse(text.contains("11:22"))
        assertTrue(text.contains("Device 2 · AAC"))
        assertTrue(text.contains("Device 1 · LDAC"))
        assertEquals(history.entries.value, disk.read())
    }

    @Test fun retryDeletesOnlyOldHistoryAndCoalescesRequests() {
        var broken = true
        var attempts = 0
        val history = open(object : HistoryStore by disk {
            override fun clear() {
                attempts++
                if (broken) throw IOException("failed")
                disk.clear()
            }
        })
        history.log("old")
        drain()
        history.clear()
        history.clear()
        assertEquals(Cleanup.CLEARING, history.cleanup.value)
        drain()
        assertEquals(1, attempts)
        assertEquals(Cleanup.FAILED, history.cleanup.value)
        assertTrue(history.entries.value.isEmpty())
        history.log("new")
        drain()
        broken = false
        history.retryClear()
        history.retryClear()
        drain()
        assertEquals(3, attempts)
        assertEquals(Cleanup.IDLE, history.cleanup.value)
        assertNull(history.status.value)
        assertTrue(disk.read().single().endsWith("new"))
    }

}
