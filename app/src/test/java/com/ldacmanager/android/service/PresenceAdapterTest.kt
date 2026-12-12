package com.ldacmanager.android.service

import com.ldacmanager.android.bluetooth.Association
import com.ldacmanager.android.bluetooth.AssociationDirectory
import com.ldacmanager.android.bluetooth.PermissionSession
import org.junit.Assert.*
import org.junit.Test

class PresenceAdapterTest {
    private var granted = true
    private var revokeOnLookup = false
    private val session = PermissionSession { granted }
    private var rows = listOf(Association(7, "AA"), Association(9, "BB"))
    private val enabled = mutableSetOf("AA", "BB")
    private val arrivals = mutableListOf<Arrival>()
    private val scheduled = mutableListOf<String>()
    private val cancelled = mutableListOf<String>()
    private val probes = mutableListOf<(Boolean?) -> Unit>()
    private val logs = mutableListOf<String>()

    private fun adapter(sdk: Int = 36) = PresenceAdapter(sdk, session,
        AssociationDirectory(sdk, session, { listOf("AA", "BB") },
            { if (revokeOnLookup) granted = false; rows }),
        enabled::contains, { enabled.toList() }, { enabled.remove(it) },
        { _, callback -> probes.add(callback) }, { address, arrival ->
            arrivals.add(arrival)
            scheduled.add(address)
        },
        { cancelled.add(it) }, { logs.add(it) }
    )
    private val events = adapter()

    @Test fun overlappingSourcesKeepFirstPendingArrivalWithoutExtraProbe() {
        events.legacy("AA", 7, true, 100L)
        events.modern(7, PresenceEvent.CONNECTED, 200L)
        events.audio("AA", true, 300L)
        probes.single()(true)
        assertEquals(100L, arrivals.single().time)
        assertEquals(Origin.INFO, arrivals.single().source)
        events.audio("AA", false, 400L)
        events.audio("AA", true, 500L)
        assertEquals(500L, arrivals.last().time)
        assertEquals(Origin.A2DP, arrivals.last().source)
    }

    @Test fun coldServiceNeedsNoUiAndRoutesBothBluetoothEdges() {
        events.modern(7, PresenceEvent.CONNECTED)
        events.modern(7, PresenceEvent.DISCONNECTED)
        assertEquals(listOf("AA"), scheduled)
        assertEquals(listOf("AA"), cancelled)
        assertFalse(logs.any { it.contains("AA") || it.contains("7") })
    }

    @Test fun legacyVersionsKeepAddressAndAssociationCallbacks() {
        for (sdk in 31..35) {
            val path = adapter(sdk)
            path.legacy("aa", if (sdk < 33) null else 7, true)
            path.legacy("AA", null, true)
        }
        assertEquals(5, scheduled.size)
    }

    @Test fun modernLegacyAndAudioOverlapInEitherOrder() {
        events.legacy("AA", 7, true)
        events.modern(7, PresenceEvent.CONNECTED)
        events.audio("AA", true)
        probes.single()(true)
        events.audio("BB", true)
        events.modern(9, PresenceEvent.CONNECTED)
        events.legacy("BB", null, true)
        assertEquals(listOf("AA", "BB"), scheduled)
    }

    @Test fun delayedDuplicatesStaySuppressedUntilDisconnect() {
        events.modern(7, PresenceEvent.CONNECTED)
        repeat(4) {
            events.legacy("AA", null, true)
            events.audio("AA", true)
            events.modern(7, PresenceEvent.CONNECTED)
        }
        assertEquals(1, scheduled.size)
        events.audio("AA", false)
        events.audio("AA", true)
        assertEquals(2, scheduled.size)
    }

    @Test fun bleProximityAndLegacyMirrorWithoutAudioDoNotRestore() {
        events.modern(7, PresenceEvent.BLE_NEAR)
        events.legacy("AA", 7, true)
        probes.single()(false)
        assertTrue(scheduled.isEmpty())
    }

    @Test fun bleLossAndAmbiguousLegacyLossDoNotCancelActiveAudio() {
        events.audio("AA", true)
        events.modern(7, PresenceEvent.BLE_AWAY)
        events.legacy("AA", 7, false)
        probes.single()(true)
        assertTrue(cancelled.isEmpty())
    }

    @Test fun modernLegacyFallbackWorksWhenAudioConfirmed() {
        events.legacy("AA", 7, true)
        probes.removeAt(0)(true)
        events.legacy("AA", null, false)
        probes.removeAt(0)(false)
        assertEquals(listOf("AA"), scheduled)
        assertEquals(listOf("AA"), cancelled)
    }

    @Test fun staleProbeCannotCancelRapidReconnection() {
        events.audio("AA", true)
        events.legacy("AA", 7, false)
        events.modern(7, PresenceEvent.DISCONNECTED)
        events.modern(7, PresenceEvent.CONNECTED)
        probes.single()(false)
        assertEquals(2, scheduled.size)
        assertEquals(1, cancelled.size)
    }

    @Test fun independentDevicesCanReconnectImmediately() {
        events.modern(7, PresenceEvent.CONNECTED)
        events.modern(9, PresenceEvent.CONNECTED)
        events.modern(7, PresenceEvent.DISCONNECTED)
        events.modern(7, PresenceEvent.CONNECTED)
        events.audio("BB", true)
        assertEquals(listOf("AA", "BB", "AA"), scheduled)
        assertEquals(listOf("AA"), cancelled)
    }

    @Test fun unrelatedAndUnresolvedEventsAreIgnored() {
        events.modern(7, PresenceEvent.OTHER)
        events.modern(99, PresenceEvent.CONNECTED)
        events.legacy("BB", 7, true)
        assertTrue(scheduled.isEmpty() && cancelled.isEmpty() && probes.isEmpty())
    }

    @Test fun coldRemovalReconcilesOnlyMissingSavedAssociations() {
        rows = rows.filterNot { it.id == 7 }
        events.modern(7, PresenceEvent.REMOVED)
        assertEquals(setOf("BB"), enabled)
        assertEquals(listOf("AA"), cancelled)
    }

    @Test fun staleRemovalDoesNotDisableNewAssociation() {
        events.modern(7, PresenceEvent.CONNECTED)
        rows = listOf(Association(11, "AA"), Association(9, "BB"))
        events.modern(7, PresenceEvent.REMOVED)
        assertTrue(enabled.contains("AA"))
        assertTrue(cancelled.isEmpty())
    }

    @Test fun residualDisabledCallbacksDoNotSchedule() {
        events.legacy("AA", 7, true)
        enabled.remove("AA")
        probes.single()(true)
        events.modern(7, PresenceEvent.CONNECTED)
        events.audio("AA", true)
        assertTrue(scheduled.isEmpty())
    }

    @Test fun lostPermissionDuringLookupRejectsEvent() {
        revokeOnLookup = true
        events.modern(7, PresenceEvent.CONNECTED)
        assertTrue(scheduled.isEmpty())
    }

    @Test fun permissionRegrantCannotRevivePendingAudioProbe() {
        events.legacy("AA", 7, true)
        session.revoke()
        probes.single()(true)
        assertTrue(scheduled.isEmpty())
    }

    @Test fun earlyHintWithNoA2dpDoesNotBlockLaterConnection() {
        val path = adapter(33)
        path.legacy("AA", 7, true)
        path.forget("AA") // AndroidRestorationEnvironment found no matching device.
        path.audio("AA", true)
        assertEquals(listOf("AA", "AA"), scheduled)
    }

    @Test fun replacementIdStartsANewTransitionAndRejectsOldCallback() {
        events.modern(7, PresenceEvent.CONNECTED)
        rows = listOf(Association(11, "AA"))
        events.modern(11, PresenceEvent.CONNECTED)
        events.modern(7, PresenceEvent.DISCONNECTED)
        assertEquals(listOf("AA", "AA"), scheduled)
        assertEquals(listOf("AA"), cancelled)
    }

    @Test fun removalRequiresMinorReleaseAndUnknownEventsRemainInert() {
        val removed = android.companion.DevicePresenceEvent.EVENT_ASSOCIATION_REMOVED
        assertEquals(PresenceEvent.OTHER, classifyPresence(removed, false))
        assertEquals(PresenceEvent.REMOVED, classifyPresence(removed, true))
        assertEquals(PresenceEvent.OTHER, classifyPresence(Int.MAX_VALUE, true))
        assertEquals(PresenceEvent.OTHER, classifyPresence(
            android.companion.DevicePresenceEvent.EVENT_SELF_MANAGED_APPEARED, true))
    }

    @Test fun legacyRapidReconnectSupersedesPendingLoss() {
        val old = adapter(31)
        old.legacy("AA", null, true)
        old.legacy("AA", null, false)
        old.legacy("AA", null, true)
        probes.single()(false)
        assertEquals(2, scheduled.size)
        assertTrue(cancelled.isEmpty())
    }

    @Test fun bluetoothOffDuringLegacyProbeRearmsTheNextConnection() {
        events.audio("AA", true)
        events.legacy("AA", 7, false)
        probes.single()(null)
        events.modern(7, PresenceEvent.CONNECTED)
        assertEquals(2, scheduled.size)
        assertTrue(cancelled.isEmpty())
    }

    @Test fun legacyBleMirrorsCannotReopenAnActiveModernTransition() {
        events.modern(7, PresenceEvent.CONNECTED)
        events.legacy("AA", 7, false)
        events.legacy("AA", null, false)
        events.legacy("AA", 7, true)
        probes.single()(false)
        assertEquals(1, scheduled.size)
        assertTrue(cancelled.isEmpty())
    }
}
