package com.ldacmanager.android.service

import com.ldacmanager.android.bluetooth.PermissionSession
import com.ldacmanager.android.data.DevicePreferences
import org.junit.Assert.*
import org.junit.Test

class ObservationSettingsTest {
    private var granted = true
    private val session = PermissionSession { granted }
    private var associated = true
    private var saved = DevicePreferences("A", "Earbuds")
    private var cleanup = false
    private var starts = 0
    private var schedules = 0
    private var cancelled = false
    private var duringStart: () -> Unit = {}
    private var duringStop: () -> Unit = {}
    private val messages = mutableListOf<String>()
    private val logs = mutableListOf<String>()

    private val settings = ObservationSettings(
        session, { associated },
        { starts++; duringStart() }, { duringStop() },
        { device, pending -> saved = device; cleanup = pending },
        { cancelled = true }, { messages.add(it) }, { logs.add(it) }
    )

    private fun enable() = settings.set(saved, true) { schedules++ }

    @Test fun succeedsBeforePersistingOrScheduling() {
        duringStart = { assertFalse(saved.automatic); assertEquals(0, schedules) }
        enable()
        assertTrue(saved.automatic)
        assertEquals(1, starts)
        assertEquals(1, schedules)
        assertFalse(cleanup)
    }

    @Test fun failedRegistrationStaysOffAndReportsError() {
        duringStart = { throw SecurityException("registration failed") }
        enable()
        assertFalse(saved.automatic)
        assertEquals(0, schedules)
        assertTrue(messages.isNotEmpty() && logs.isNotEmpty())
    }

    @Test fun failedStopRetainsDisabledStateAndCleanupUntilSuccess() {
        enable()
        duringStop = {
            assertTrue(cancelled)
            assertFalse(saved.automatic)
            error("service unavailable")
        }
        settings.set(saved, false)
        assertTrue(cleanup)
        assertFalse(saved.automatic)
        assertTrue(messages.isNotEmpty())
        duringStop = {}
        settings.set(saved, false)
        assertFalse(cleanup)
    }

    @Test fun missingAssociationDuringRecoveryDisablesWithoutStarting() {
        saved = saved.copy(automatic = true)
        associated = false
        enable()
        assertFalse(saved.automatic)
        assertEquals(0, starts)
        assertEquals(0, schedules)
        assertTrue(cancelled)
        assertTrue(messages.isNotEmpty())
    }

    @Test fun disableSupersedesOutstandingEnable() {
        duringStart = { settings.set(saved, false) }
        enable()
        assertFalse(saved.automatic)
        assertFalse(cleanup)
        assertTrue(cancelled)
        assertEquals(0, schedules)
    }

    @Test fun permissionLossDuringRegistrationRejectsObsoleteSuccess() {
        duringStart = { granted = false }
        enable()
        assertFalse(saved.automatic)
        assertEquals(0, schedules)
    }

    @Test fun denialPreservesPreferenceAndRegrantAllowsRegistration() {
        saved = saved.copy(automatic = true)
        granted = false
        enable()
        assertTrue(saved.automatic)
        assertEquals(0, starts)
        granted = true
        enable()
        assertEquals(1, starts)
        assertEquals(1, schedules)
    }

    @Test fun successfulReenableAfterObsoleteStopClearsCleanup() {
        enable()
        duringStop = { enable() }
        settings.set(saved, false)
        assertTrue(saved.automatic)
        assertFalse(cleanup)
        assertEquals(2, starts)
        assertEquals(2, schedules)
    }
}
