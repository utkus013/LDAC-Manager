package com.ldacmanager.android.bluetooth

import com.ldacmanager.android.data.DevicePreferences
import com.ldacmanager.android.service.ObservationSettings
import org.junit.Assert.*
import org.junit.Test

class AssociationDirectoryTest {
    private var granted = true
    private val session = PermissionSession { granted }
    private var rows = listOf(Association(7, "AA"), Association(8, "BB"))
    private val calls = mutableListOf<String>()
    private var loseAccess = false
    private fun directory(sdk: Int = 36) = AssociationDirectory(sdk, session,
        { check(sdk < 33); listOf("AA") },
        { check(sdk >= 33); if (loseAccess) granted = false; rows }
    )

    @Test fun correctLookupAcrossSdkBoundary() {
        for (sdk in 31..32) assertEquals(Association(null, "AA"), directory(sdk).resolve("aa"))
        for (sdk in 33..37) assertEquals(7, directory(sdk).resolve("aa")?.id)
    }

    @Test fun lookupBothDirectionsChecksIdentity() {
        assertEquals("BB", directory().resolve(id = 8)?.address)
        assertEquals(8, directory().resolve("bb")?.id)
        assertNull(directory().resolve("AA", 8))
    }

    @Test fun missingAndNullAddressesAreNotMatches() {
        rows = listOf(Association(7, null))
        assertNull(directory().resolve("AA"))
        assertNull(directory().resolve(id = 7))
        assertNull(directory().resolve(id = 9))
    }

    @Test fun ambiguousAddressOrIdNeverSelectsFirst() {
        rows = rows + Association(9, "aa")
        assertNull(directory().resolve("AA"))
        assertNull(directory().resolve(id = 7))
        rows = listOf(Association(7, "AA"), Association(7, "BB"))
        assertNull(directory().resolve(id = 7))
        assertNull(directory().resolve("AA"))
    }

    @Test fun replacementUsesNewIdImmediately() {
        val directory = directory()
        assertEquals(7, directory.resolve("AA")?.id)
        rows = listOf(Association(42, "AA"))
        assertNull(directory.resolve(id = 7))
        assertEquals(42, directory.resolve("AA")?.id)
    }

    private fun observe(sdk: Int, enable: Boolean) = directory(sdk).observe("AA", enable,
        { mac, start -> calls.add("address $mac $start") },
        { id, start -> calls.add("id $id $start") }
    )

    @Test fun addressRegistrationThrough35() {
        for (sdk in 31..35) {
            calls.clear()
            observe(sdk, true)
            observe(sdk, false)
            assertEquals(listOf("address AA true", "address AA false"), calls)
        }
    }

    @Test fun modernStartAndStopResolveCurrentId() {
        for (sdk in 36..37) {
            calls.clear()
            rows = listOf(Association(7, "AA"))
            observe(sdk, true)
            rows = listOf(Association(9, "AA"))
            observe(sdk, false)
            assertEquals(listOf("id 7 true", "id 9 false"), calls)
        }
    }

    @Test fun lostPermissionDuringLookupPreventsRegistration() {
        loseAccess = true
        assertTrue(runCatching { observe(36, true) }.exceptionOrNull() is SecurityException)
        assertTrue(calls.isEmpty())
    }

    @Test fun chooserOnlyLaunchesOnce() {
        val gate = ChooserGate()
        val request = gate.begin()
        assertTrue(gate.claim(request))
        assertFalse(gate.claim(request))
    }

    @Test fun supersededAndPausedChooserRequestsAreObsolete() {
        val gate = ChooserGate()
        val old = gate.begin()
        val current = gate.begin()
        assertFalse(gate.claim(old))
        gate.invalidate()
        assertFalse(gate.claim(current))
    }

    private var saved = DevicePreferences("AA", "Earbuds", automatic = true)
    private var cleanup = false
    private val settings = ObservationSettings(session, { directory().resolve(it) != null },
        { observe(36, true); error("registration failed") },
        { observe(36, false); error("stop failed") },
        { device, pending -> saved = device; cleanup = pending }, {}, {}, {})

    @Test fun existingRegistrationSurvivesRepeatedStartupWithoutApiCalls() {
        repeat(3) { assertTrue(settings.reconcile(listOf(saved), false) { cleanup }) }
        assertTrue(saved.automatic)
        assertTrue(calls.isEmpty())
    }

    @Test fun modernRegistrationFailureDoesNotEnable() {
        saved = saved.copy(automatic = false)
        settings.set(saved, true) { fail("scheduled") }
        assertEquals(listOf("id 7 true"), calls)
        assertFalse(saved.automatic)
    }

    @Test fun modernStopFailureRetainsCleanup() {
        settings.set(saved, false)
        assertEquals(listOf("id 7 false"), calls)
        assertFalse(saved.automatic)
        assertTrue(cleanup)
    }

    @Test fun ambiguousStopIsNotMistakenForCompletedCleanup() {
        rows = rows + Association(21, "AA")
        val directory = directory()
        val observation = ObservationSettings(session, directory::associatedForObservation,
            {}, { fail("Must not stop an arbitrary ID") },
            { device, pending -> saved = device; cleanup = pending }, {}, {}, {})
        observation.set(saved, false)
        assertFalse(saved.automatic)
        assertTrue(cleanup)
    }
}
