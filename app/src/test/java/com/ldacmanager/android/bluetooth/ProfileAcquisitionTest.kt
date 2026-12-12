package com.ldacmanager.android.bluetooth

import org.junit.Assert.*
import org.junit.Test

class ProfileAcquisitionTest {
    private lateinit var timeout: () -> Unit
    private var cancelled = false
    private val results = mutableListOf<Result<String>>()
    private val closed = mutableListOf<String>()
    private var actions = 0

    private fun start(
        bind: () -> Boolean = { true },
        work: (String) -> String = { it }
    ): ProfileAcquisition<String, String> {
        val request = ProfileAcquisition<String, String>(
            { actions++; work(it) },
            { closed.add(it) },
            { results.add(it) }
        )
        request.start({ ms, callback ->
            assertEquals(5000L, ms)
            timeout = callback
            return@start { cancelled = true }
        }, bind)
        return request
    }

    @Test fun successClaimsBeforeActionAndClosesProxy() {
        val request = start(work = {
            assertTrue(cancelled)
            timeout()
            it
        })
        request.connected("first")
        request.connected("repeat")
        request.disconnected()
        assertEquals("first", results.single().getOrThrow())
        assertEquals(1, actions)
        assertEquals(listOf("first", "repeat"), closed)
    }

    @Test fun timeoutRejectsAndClosesLateProxies() {
        val request = start()
        timeout()
        timeout()
        request.connected("late")
        request.disconnected()
        assertTrue(results.single().exceptionOrNull() is ProfileTimeout)
        assertEquals(0, actions)
        assertEquals(listOf("late"), closed)
    }

    @Test fun earlyDisconnectCompletesOnce() {
        val request = start()
        request.disconnected()
        timeout()
        request.connected("late")
        assertTrue(cancelled)
        assertTrue(results.single().exceptionOrNull() is ProfileUnavailable)
        assertEquals(listOf("late"), closed)
    }

    @Test fun rejectedBindClearsTimer() {
        start(bind = { false })
        timeout()
        assertTrue(cancelled)
        assertTrue(results.single().exceptionOrNull() is ProfileUnavailable)
    }

    @Test fun permissionFailureRemainsPermanent() {
        start(bind = { throw SecurityException() })
        timeout()
        assertTrue(results.single().exceptionOrNull() is SecurityException)
    }

    @Test fun cleanupFailureCannotReplayACompletedWrite() {
        val request = ProfileAcquisition<String, String>(
            { actions++; it },
            { throw SecurityException() },
            { results.add(it) }
        )
        request.start({ _, callback ->
            timeout = callback
            return@start {}
        }, { true })
        request.connected("written")
        timeout()
        request.connected("late")
        assertEquals("written", results.single().getOrThrow())
        assertEquals(1, actions)
    }

    @Test fun actionFailureStillReleasesProxy() {
        start(work = { throw NoSuchMethodException() }).connected("proxy")
        assertTrue(results.single().exceptionOrNull() is NoSuchMethodException)
        assertEquals(listOf("proxy"), closed)
    }
}
