package com.ldacmanager.android.service

import com.ldacmanager.android.bluetooth.Association
import com.ldacmanager.android.bluetooth.AssociationDirectory
import com.ldacmanager.android.bluetooth.PermissionSession
import com.ldacmanager.android.bluetooth.CodecUnavailable
import com.ldacmanager.android.bluetooth.ProfileTimeout
import com.ldacmanager.android.data.DevicePreferences
import com.ldacmanager.android.data.LdacQuality
import com.ldacmanager.android.ui.RefreshCoordinator
import org.junit.Assert.*
import org.junit.Test

internal class ReadinessTest : RestorationEnvironment {
    private var ms = 0L
    private fun now() = ms * 1_000_000
    private val arrivals = mutableMapOf<String, Arrival>()
    private val timers = mutableMapOf<() -> Unit, Long>()
    private val callbacks = mutableListOf<() -> Unit>()
    private val calls = mutableListOf<Pair<String, Boolean>>()
    private val summaries = mutableListOf<String>()
    private var allowed = true
    private var enabled = true
    private var saved = LdacQuality.HIGH
    private var configured = saved
    private var absent = false
    private var same = false
    private var error: Throwable? = null
    private var applyError: Throwable? = null
    private var reads = 0
    private var writes = 0
    private var coordinator = create(RestorationPolicy.READINESS_ASSISTED)

    private fun create(policy: RestorationPolicy) =
        RestorationCoordinator(this, ::now, policy) { _, line -> summaries.add(line) }

    override fun permitted() = allowed
    override fun preference(address: String) = DevicePreferences(address, address, saved, enabled)
    override fun log(message: String) {}
    override fun delay(ms: Long, task: () -> Unit): () -> Unit {
        timers[task] = this.ms + ms
        return { timers.remove(task) }
    }

    override fun withProfile(
        address: String, early: Boolean, action: (RestorationProfile) -> Boolean,
        result: (Result<Boolean>) -> Unit
    ) {
        calls.add(address to early)
        callbacks.add {
            result(runCatching {
                error?.let { throw it }
                action(object : RestorationProfile {
                    override fun readQuality(connected: () -> Unit): LdacQuality {
                        if (absent) {
                            if (early) throw EarlyAudioAbsent()
                            error("Device disconnected")
                        }
                        connected()
                        reads++
                        return configured
                    }
                    override fun apply(quality: LdacQuality): Boolean {
                        applyError?.let { throw it }
                        if (!same) writes++
                        return !same
                    }
                })
            })
        }
    }

    private fun connect(address: String = "A"): ReadinessTicket? {
        val arrival = Arrival(Origin.BT, now())
        arrivals[address] = arrival
        coordinator.scheduleFrom(address, arrival)
        return coordinator.pendingTickets(arrivals::get)[address]
    }

    private fun hint(ticket: ReadinessTicket?, type: Int = 4, address: String = "A", start: Long = 1) {
        coordinator.observeUi(address, start * 1_000_000, now(), type, ticket, arrivals[address])
    }

    private fun accelerate(): ReadinessTicket {
        val ticket = connect()!!
        ms = 450
        hint(ticket)
        return ticket
    }

    private fun fire(at: Long) {
        val task = timers.entries.single { it.value == at }.key
        timers.remove(task)
        ms = at
        task()
    }
    private fun deliver() = callbacks.removeAt(0).invoke()
    private fun verify() { fire(3500); deliver() }
    private fun idle() {
        assertTrue(timers.isEmpty())
        assertTrue(callbacks.isEmpty())
    }
    private fun contains(vararg fields: String) {
        val text = summaries.joinToString(" ")
        fields.forEach { assertTrue("Missing $it in $text", it in text) }
    }

    @Test fun realAdapterRetainsIdentityAcrossDuplicatesAndInvalidatesOnRemoval() {
        val session = PermissionSession { allowed }
        var rows = listOf(Association(7, "A"))
        val adapter = PresenceAdapter(
            36, session, AssociationDirectory(36, session, { emptyList() }, { rows }),
            { enabled }, { listOf("A") }, { enabled = false }, { _, _ -> fail("unexpected probe") },
            { address, event -> coordinator.scheduleFrom(address, event) },
            coordinator::disconnected, {}
        )
        adapter.modern(7, PresenceEvent.CONNECTED, now())
        val ticket = coordinator.pendingTickets(adapter::generation).getValue("A")
        ms = 100
        adapter.audio("A", true, now())
        assertSame(ticket.connection, adapter.generation("A"))
        ms = 450
        coordinator.observeUi("A", 100_000_000, now(), 4, ticket, adapter.generation("A"))
        assertEquals(1, calls.size)
        rows = emptyList()
        adapter.modern(7, PresenceEvent.REMOVED, now())
        deliver()
        assertEquals(0, writes)
        assertFalse(enabled)
        assertNull(adapter.generation("A"))
        idle()
    }

    @Test fun lateHintBeforeDelayedRunnableKeepsOrdinaryPath() {
        val t = connect()
        ms = 2000
        hint(t)
        assertTrue(calls.isEmpty())
        fire(2000); deliver(); verify()
        contains("fallback")
    }

    @Test fun fractionalMillisecondsNeverShortenVerificationFloor() {
        val policy = RestorationPolicy.READINESS_ASSISTED
        assertEquals(3050L, policy.verificationMs(true, 450_999_999))
        assertEquals(1500L, policy.verificationMs(true, 2_500_000_001))
        assertEquals(1500L, policy.verificationMs(false, 450_999_999))
    }

    @Test fun eligibleAdvancesSameOperation() {
        accelerate()
        assertEquals(listOf("A" to true), calls)
        assertTrue(timers.isEmpty())
        deliver()
        assertEquals(1, writes)
    }

    @Test fun companionOnlyKeepsFallback() {
        connect()
        assertTrue(calls.isEmpty())
        fire(2000); deliver(); verify()
        assertEquals(listOf("A" to false, "A" to false), calls)
        contains("fallback", "ui=?", "try=2000")
    }

    @Test fun inactiveAndUnknownKeepFallback() {
        val t = connect()
        ms = 500
        hint(t, 1); hint(t, 100)
        assertTrue(calls.isEmpty())
        fire(2000); deliver(); verify()
        contains("ui=off@500", "fallback")
    }

    @Test fun refreshBeginningBeforeGenerationCannotAccelerate() {
        ms = 10
        val t = connect()
        ms = 500
        hint(t, start = 9)
        assertTrue(calls.isEmpty())
    }

    @Test fun coalescedRefreshOnlyPublishesReplacement() {
        val t = connect()
        val done = mutableListOf<(Result<Int>) -> Unit>()
        val refresh = RefreshCoordinator<Int>({ done.add(it) }, { hint(t, it.getOrThrow()) })
        ms = 1
        refresh.request()
        refresh.request(changed = true)
        ms = 450
        done.first()(Result.success(4))
        assertTrue(calls.isEmpty())
        ms = 600
        done.last()(Result.success(4))
        assertEquals(1, calls.size)
    }

    @Test fun identicalTimestampsCannotReplaceConnectionIdentity() {
        val t = connect()
        arrivals["A"] = Arrival(Origin.BT, 0)
        ms = 400
        hint(t)
        assertTrue(calls.isEmpty())
        assertTrue(coordinator.pendingTickets(arrivals::get).isEmpty())
    }

    @Test fun matchingGenerationWithReplacedOperationIsRejected() {
        val t = connect()
        coordinator.cancel("A")
        coordinator.scheduleFrom("A", arrivals.getValue("A"))
        ms = 400
        hint(t)
        assertTrue(calls.isEmpty())
    }

    @Test fun duplicatesCannotStartMoreWork() {
        val t = accelerate()
        hint(t); deliver(); hint(t)
        assertEquals(1, calls.size)
        assertEquals(1, writes)
    }

    @Test fun staleFallbackRunnableIsHarmless() {
        val t = connect()
        val old = timers.keys.single()
        ms = 450
        hint(t)
        old(); deliver(); old()
        verify()
        old()
        assertEquals(2, calls.size)
        idle()
    }

    @Test fun readinessAfterFallbackStartsIsIgnored() {
        val t = connect()
        fire(2000); hint(t)
        assertEquals(listOf("A" to false), calls)
    }

    @Test fun completedOperationCannotReopen() {
        val t = accelerate()
        deliver(); verify(); hint(t)
        idle()
        assertEquals(1, writes)
    }

    @Test fun manualBeforeHint() {
        val t = connect()
        val manual = coordinator.beginManual("A")
        ms = 450
        hint(t)
        assertTrue(coordinator.finishManual("A", manual))
        idle()
    }

    @Test fun manualDuringAcquisition() {
        accelerate()
        coordinator.beginManual("A")
        deliver()
        assertEquals(0, reads)
        idle()
    }

    @Test fun disabledDuringAcquisition() {
        accelerate()
        enabled = false
        deliver()
        contains("cancelled")
        assertEquals(0, writes)
        idle()
    }

    @Test fun changedPreferenceBeforeHint() {
        val t = connect()
        saved = LdacQuality.BALANCED
        ms = 450
        hint(t)
        assertTrue(calls.isEmpty())
        idle()
    }

    @Test fun permissionLossDuringAcquisition() {
        accelerate()
        allowed = false
        deliver()
        contains("cancelled")
        assertEquals(0, writes)
        idle()
    }

    @Test fun associationFailureIsTerminal() {
        accelerate()
        error = IllegalStateException("Device association required")
        deliver()
        contains("permanent")
        idle()
    }

    @Test fun rapidReconnectRejectsOldSnapshotAndProfile() {
        val old = accelerate()
        coordinator.disconnected("A")
        val fresh = connect()
        ms = 900
        hint(old, start = 451); deliver()
        assertEquals(0, reads)
        hint(fresh, start = 451); deliver()
        assertEquals(1, writes)
        assertEquals(listOf(3950L), timers.values.toList())
    }

    @Test fun independentDevicesCannotExchangeTickets() {
        val a = connect()
        connect("B")
        ms = 450
        hint(a, address = "B")
        hint(a); deliver()
        fire(2000); deliver()
        assertEquals(listOf("A" to true, "B" to false), calls)
        assertEquals(2, writes)
    }

    @Test fun earlyAudioAbsenceRetriesAtOriginalFallback() {
        accelerate()
        absent = true
        deliver()
        absent = false
        fire(2000); deliver(); verify()
        contains("verified a=2 retry=1", "loss=audio")
        assertEquals(1, writes)
    }

    @Test fun temporaryCodecLossRetriesWithoutWriting() {
        accelerate()
        error = CodecUnavailable("unknown")
        deliver()
        assertEquals(0, writes)
        error = null
        fire(2000); deliver(); verify()
        contains("loss=codec", "writes=1")
    }

    @Test fun codecChangesInsideProtectedApply() {
        accelerate()
        applyError = IllegalStateException("LDAC is not currently active")
        deliver()
        applyError = null
        fire(2000); deliver(); verify()
        contains("loss=codec", "writes=1")
    }

    @Test fun explicitDisconnectCancelsEarlyRetry() {
        accelerate()
        absent = true
        deliver()
        coordinator.disconnected("A")
        idle()
        contains("cancelled")
    }

    @Test fun ordinaryAbsenceRemainsTerminal() {
        connect()
        absent = true
        fire(2000); deliver()
        idle()
        contains("permanent")
    }

    @Test fun slowNegotiationKeepsEightSecondOpportunity() {
        accelerate()
        error = CodecUnavailable("AAC", "AAC")
        deliver()
        fire(2000); deliver()
        fire(5000); deliver()
        error = null
        fire(8000); deliver()
        fire(9500); deliver()
        contains("verified a=4 retry=3", "writes=1")
        idle()
    }

    @Test fun acceleratedFourthAttemptCannotRecover() {
        accelerate()
        error = CodecUnavailable("AAC", "AAC")
        deliver()
        fire(2000); deliver()
        fire(5000); deliver()
        error = null
        fire(8000); deliver()
        configured = LdacQuality.BALANCED
        fire(9500); deliver()
        contains("mismatch a=4 retry=3 rec=0")
        idle()
    }

    @Test fun missedDeadlineAfterTimeoutDoesNotBurst() {
        accelerate()
        ms += 5000
        error = ProfileTimeout()
        deliver()
        assertEquals(7450L, timers.values.single())
    }

    @Test fun baselinePolicyRetainsRelativeDelays() {
        coordinator = create(RestorationPolicy.BASELINE)
        val t = connect()
        ms = 450
        hint(t)
        assertTrue(calls.isEmpty())
        fire(2000)
        ms += 150
        error = CodecUnavailable("not ready")
        deliver()
        error = null
        fire(4150); deliver()
        fire(5650); deliver()
        contains("base", "try=2000", "ui=LDAC@450")
    }

    @Test fun verificationUsesOriginalFloorAndNoExtraBluetoothCalls() {
        accelerate()
        ms += 2
        deliver()
        verify()
        assertEquals(2, reads)
        assertEquals(2, calls.size)
        assertEquals(1, writes)
        contains("fast@450", "ui=LDAC@450", "try=450", "req=452-452", "due=3500",
            "profiles=2[2,0]", "v=3500-3500", "r2v=3048")
        idle()
    }

    @Test fun lateApplicationKeepsFullVerificationDelay() {
        accelerate()
        ms = 2600
        deliver()
        fire(4100); deliver()
        contains("due=4100")
    }

    @Test fun noOpUsesOriginalVerificationFloor() {
        accelerate()
        same = true
        deliver(); verify()
        contains("writes=0 same=1", "noop=450-450", "due=3500")
        idle()
    }

    private fun overwrite() {
        accelerate()
        deliver()
        configured = LdacQuality.BALANCED
        verify()
        fire(5500); deliver()
    }

    @Test fun overwrittenPreferenceGetsOneRecovery() {
        overwrite()
        configured = saved
        fire(7000); deliver()
        contains("verified a=2 retry=0 rec=1 writes=2", "due=3500/7000", "firstV=3500")
        idle()
    }

    @Test fun persistentMismatchStopsAfterOneRecovery() {
        overwrite()
        fire(7000); deliver()
        contains("mismatch a=2 retry=0 rec=1 writes=2")
        idle()
    }

    @Test fun manualDuringVerificationDoesNotRecover() {
        accelerate()
        deliver()
        coordinator.beginManual("A")
        assertEquals(1, writes)
        idle()
    }

    @Test fun timingLinesFitAndDoNotRevealDevice() {
        val mac = "AA:BB:CC:DD:EE:FF"
        val t = connect(mac)
        ms = 450
        hint(t, address = mac)
        error = CodecUnavailable("association id=123 private name", "AAC")
        deliver()
        for (at in listOf(2000L, 5000L, 8000L)) { fire(at); deliver() }
        contains("inactive a=4", "fast@450", "loss=codec")
        summaries.forEach {
            assertTrue(it.length <= 236)
            assertFalse(mac in it || "private" in it || "association" in it)
        }
        assertEquals(4, calls.size)
        assertEquals(0, writes)
        idle()
    }

    private val losses = mutableListOf<(Boolean?) -> Unit>()
    private fun legacy(): PresenceAdapter {
        val session = PermissionSession { true }
        return PresenceAdapter(31, session, AssociationDirectory(31, session, { listOf("A") }, { emptyList() }),
            { enabled }, { listOf("A") }, {}, { _, done -> losses.add(done) },
            { address, arrival -> coordinator.scheduleFrom(address, arrival) }, coordinator::disconnected, {})
    }

    private fun reconnectAt(stage: Int) {
        val adapter = legacy()
        adapter.legacy("A", null, true, now())
        if (stage >= 1) fire(2000)
        if (stage >= 2) deliver()
        if (stage >= 3) {
            configured = LdacQuality.BALANCED
            verify()
        }
        val before = writes
        ms += 100
        adapter.legacy("A", null, false, now())
        adapter.legacy("A", null, true, now())
        losses.single()(false)
        if (stage == 1) deliver()
        assertEquals(before, writes)
        assertNotNull(coordinator.pendingTickets(adapter::generation)["A"])
        assertEquals(listOf(ms + 2000), timers.values.toList())
        error = CodecUnavailable("waiting")
        repeat(4) { fire(ms + 2000); deliver() }
        idle()
    }

    @Test fun legacyReconnectDuringDelay() = reconnectAt(0)
    @Test fun legacyReconnectDuringAcquisition() = reconnectAt(1)
    @Test fun legacyReconnectDuringVerificationWait() = reconnectAt(2)
    @Test fun legacyReconnectDuringRecoveryWait() = reconnectAt(3)

    @Test fun duplicateAndAmbiguousLossKeepOriginalAttempt() {
        val adapter = legacy()
        adapter.legacy("A", null, true, now())
        adapter.legacy("A", null, true, now())
        adapter.legacy("A", null, false, now())
        losses.single()(true)
        fire(2000)
        deliver()
        verify()
        assertEquals(1, writes)
        idle()
    }

    @Test fun legacyReconnectDoesNotSupersedeManual() {
        val adapter = legacy()
        adapter.legacy("A", null, true, now())
        val manual = coordinator.beginManual("A")
        adapter.legacy("A", null, false, now())
        adapter.legacy("A", null, true, now())
        assertTrue(coordinator.isManualCurrent("A", manual))
        assertTrue(timers.isEmpty())
    }

}
