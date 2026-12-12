package com.ldacmanager.android.service

import com.ldacmanager.android.bluetooth.Association
import com.ldacmanager.android.bluetooth.AssociationDirectory
import com.ldacmanager.android.bluetooth.PermissionSession
import com.ldacmanager.android.bluetooth.CodecUnavailable
import com.ldacmanager.android.bluetooth.ProfileTimeout
import com.ldacmanager.android.bluetooth.ProfileUnavailable
import com.ldacmanager.android.data.DevicePreferences
import com.ldacmanager.android.data.LdacQuality
import org.junit.Assert.*
import org.junit.Test

class RestorationCoordinatorTest {
    private val timers = mutableListOf<Pair<Long, () -> Unit>>()
    private val callbacks = mutableListOf<() -> Unit>()
    private val writes = mutableListOf<String>()
    private var permitted = true
    private var enabled = true
    private var quality = LdacQuality.HIGH
    private var configured = LdacQuality.HIGH
    private val logs = mutableListOf<String>()
    private var reads = 0
    private var failure: Exception? = null
    private var afterRead: () -> Unit = {}

    private var elapsed = 100L
    private fun nanos() = elapsed * 1_000_000
    private val summaries = mutableListOf<Pair<String, String>>()
    private var broken = false
    private var same = false
    private var acquisitions = 0
    private val coordinator = RestorationCoordinator(object : RestorationEnvironment {
        override fun permitted() = permitted
        override fun preference(address: String) = DevicePreferences(address, address, quality, enabled)
        override fun log(message: String) { logs.add(message) }
        override fun delay(ms: Long, task: () -> Unit): () -> Unit {
            val timer = ms to task
            timers.add(timer)
            return { timers.remove(timer) }
        }

        override fun withProfile(
            address: String,
            early: Boolean,
            action: (RestorationProfile) -> Boolean,
            result: (Result<Boolean>) -> Unit
        ) {
            acquisitions++
            callbacks.add {
                result(runCatching {
                    failure?.let { throw it }
                    action(object : RestorationProfile {
                        override fun readQuality(connected: () -> Unit): LdacQuality {
                            connected()
                            reads++
                            afterRead()
                            return configured
                        }
                        override fun apply(quality: LdacQuality): Boolean {
                            if (same) return false
                            writes.add(address)
                            return true
                        }
                    })
                })
            }
        }
    }, ::nanos) { address, summary ->
        if (broken) error("storage unavailable")
        summaries.add(address to summary)
    }

    private fun tick(ms: Long = 2000) {
        val timer = timers.removeAt(0)
        assertEquals(ms, timer.first)
        elapsed += ms
        timer.second()
    }

    private fun deliver(index: Int = 0) = callbacks.removeAt(index).invoke()

    private fun connect(address: String = "A") =
        coordinator.scheduleFrom(address, Arrival(Origin.BT, nanos() - 5_000_000))

    private fun summary(vararg fields: String) {
        val line = summaries.single().second
        fields.forEach { assertTrue("$it missing in $line", it in line) }
    }

    @Test fun monotonicOffsetsAndProfileDurations() {
        connect()
        tick()
        elapsed += 22
        afterRead = { elapsed += 3 }
        deliver()
        tick(1500)
        elapsed += 12
        deliver()
        summary("BT verified", "n=5 op=5 try=2005 wait=2000", "profiles=2[22,12]",
            "bt=2027 ldac=2030 req=2030-2030", "v=3530-3545 r2v=1515 end=3545")
    }

    @Test fun duplicateKeepsFirstCallbackAndTimer() {
        connect()
        elapsed += 25
        coordinator.scheduleFrom("A", Arrival(Origin.A2DP, nanos()))
        assertEquals(1, timers.size)
        coordinator.cancel("A")
        summary("BT cancelled", "end=30")
    }

    @Test fun noExtraAcquisitionsReadsOrWrites() {
        connect()
        tick()
        deliver()
        tick(1500)
        deliver()
        assertEquals(2, acquisitions)
        assertEquals(2, reads)
        assertEquals(1, writes.size)
        summary("a=1", "writes=1 same=0 profiles=2")
    }

    @Test fun alreadyCorrectIsNotAWrite() {
        same = true
        connect()
        tick()
        deliver()
        tick(1500)
        deliver()
        summary("verified", "writes=0 same=1", "req=- ")
    }

    @Test fun interruptedFirstWriteDuringRecoveryHasNoPreviousVerification() {
        same = true
        connect()
        tick()
        deliver()
        configured = LdacQuality.BALANCED
        tick(1500)
        deliver()
        same = false
        tick()
        deliver()
        coordinator.cancel("A")
        summary("cancelled", "writes=1 same=1", "v=- r2v=-")
    }

    @Test fun inactiveAfterFourAttemptsIsNotTemporary() {
        connect()
        failure = CodecUnavailable("waiting", "AAC")
        repeat(4) { tick(); deliver() }
        summary("inactive a=4 retry=3", "writes=0 same=0 profiles=4")
        assertTrue(timers.isEmpty())
    }

    @Test fun missingStatusAfterFourAttemptsIsTemporary() {
        connect()
        failure = CodecUnavailable("waiting")
        repeat(4) { tick(); deliver() }
        summary("temporary a=4 retry=3", "ldac=-")
    }

    @Test fun retryAndRecoveryShareBudget() {
        connect()
        failure = ProfileTimeout()
        tick()
        elapsed += 5000
        deliver()
        failure = null
        tick()
        deliver()
        configured = LdacQuality.BALANCED
        tick(1500)
        deliver()
        tick()
        deliver()
        configured = quality
        tick(1500)
        deliver()
        summary("verified a=3 retry=1 rec=1 writes=2", "profiles=5[5000,0,0,0,0]", "next=9005,12505")
    }

    @Test fun cancelledProfileIgnoresLateCallback() {
        connect()
        tick()
        coordinator.beginManual("A")
        deliver()
        summary("cancelled", "profiles=1[?]", "writes=0")
        assertEquals(0, reads)
    }

    @Test fun rapidReconnectRejectsPreviousSnapshot() {
        connect()
        val old = nanos()
        coordinator.disconnected("A")
        elapsed += 100
        connect()
        coordinator.observeUi("A", old, nanos(), 4)
        coordinator.cancel("A")
        assertEquals(2, summaries.size)
        assertTrue(summaries.last().second.contains("ui=?"))
        assertTrue(summaries.last().second.contains("end=5"))
    }

    @Test fun multipleDevicesHaveIndependentOriginsAndObservations() {
        connect()
        elapsed += 30
        connect("B")
        coordinator.observeUi("A", nanos(), nanos(), 4)
        coordinator.cancel("B")
        coordinator.cancel("A")
        assertEquals(listOf("B", "A"), summaries.map { it.first })
        assertTrue(summaries.first().second.contains("ui=?"))
        assertTrue(summaries.last().second.contains("ui=LDAC@35"))
    }

    @Test fun earlyUiDoesNotAdvanceTimer() {
        connect()
        val start = nanos()
        elapsed += 15
        coordinator.observeUi("A", start, nanos(), 4)
        assertEquals(0, acquisitions)
        assertEquals(2000L, timers.single().first)
        tick()
        deliver()
        tick(1500)
        deliver()
        summary("ui=LDAC@20", "ldac=20", "profiles=2")
    }

    @Test fun noUiIsUnknownEvenWhenFirstAttemptFindsLdac() {
        connect()
        tick()
        deliver()
        coordinator.cancel("A")
        summary("ui=?", "ldac=2005")
    }

    @Test fun inactiveUiIsDistinctFromMissing() {
        connect()
        coordinator.observeUi("A", nanos(), nanos(), 1)
        coordinator.cancel("A")
        summary("ui=off@5", "ldac=-")
    }

    @Test fun unknownCodecOrLateUiIsNotEarlyEvidence() {
        connect()
        coordinator.observeUi("A", nanos(), nanos(), 99)
        tick()
        coordinator.observeUi("A", nanos(), nanos(), 4)
        coordinator.cancel("A")
        summary("ui=?", "ldac=2005")
    }

    @Test fun diagnosticFailureCannotBlockCompletionOrNextOperation() {
        broken = true
        var completed = false
        coordinator.schedule("A", this) { completed = true }
        tick()
        deliver()
        tick(1500)
        deliver()
        assertTrue(completed)
        connect()
        assertEquals(1, timers.size)
    }

    @Test fun failureDetailsAndIdentifiersNeverEnterSummary() {
        connect("AA:BB:CC:DD:EE:FF")
        failure = SecurityException("association id=123 and private name")
        tick()
        deliver()
        summary("permanent", "writes=0")
        val line = summaries.single().second
        assertFalse("AA:" in line || "123" in line || "private" in line)
    }

    @Test fun largestSummaryFitsIncludingNeutralPrefix() {
        val timing = RestorationTiming(Arrival(Origin.ADDRESS, 0), 99_999_000_000, { 99_999_000_000 })
        timing.observe(1, 99_999_000_000, 4)
        repeat(6) { index ->
            timing.begin(index == 3 || index == 5, index == 4)
            timing.acquired()
            timing.connected()
            timing.apply { true }
            timing.checked()
        }
        val line = "Device 2147483647 · " + timing.summary(4, "permanent")
        assertTrue(line.length <= 256)
        assertEquals(line, com.ldacmanager.android.util.DiagnosticText.sanitize(line))
    }

    @Test fun duplicateEventsJoinThroughVerification() {
        var completed = 0
        coordinator.schedule("A")
        coordinator.schedule("A", this) { completed++ }
        tick()
        coordinator.schedule("A")
        deliver()
        coordinator.schedule("A")
        tick(1500)
        coordinator.schedule("A")
        deliver()
        assertEquals(1, completed)
        assertEquals(listOf("A"), writes)
        assertTrue(timers.isEmpty())
        assertTrue(callbacks.isEmpty())
    }

    @Test fun repeatedProfileCallbackCannotWriteOrScheduleTwice() {
        coordinator.schedule("A")
        tick()
        val late = callbacks.first()
        deliver()
        late()
        assertEquals(listOf("A"), writes)
        assertEquals(1, timers.size)
        tick(1500)
        deliver()
        assertEquals(2, reads)
    }

    @Test fun cancelledAcquisitionDoesNoWork() {
        coordinator.schedule("A")
        tick()
        coordinator.cancel("A")
        deliver()
        assertEquals(0, reads)
        assertTrue(writes.isEmpty() && timers.isEmpty())
    }

    @Test fun manualWinsEvenWhenOldCallbackArrivesAfterManualCompletes() {
        coordinator.schedule("A")
        tick()
        val token = coordinator.beginManual("A")
        coordinator.schedule("A")
        assertTrue(coordinator.finishManual("A", token))
        deliver()
        assertTrue(writes.isEmpty() && timers.isEmpty())
    }

    @Test fun disabledDuringReadSkipsWrite() {
        afterRead = { enabled = false }
        coordinator.schedule("A")
        tick()
        deliver()
        assertTrue(writes.isEmpty() && timers.isEmpty())
    }

    @Test fun changedPreferenceBeforeWriteInvalidatesRequest() {
        afterRead = { quality = LdacQuality.BALANCED }
        coordinator.schedule("A")
        tick()
        deliver()
        assertTrue(writes.isEmpty() && timers.isEmpty())
    }

    @Test fun reconnectSurvivesOlderCallback() {
        coordinator.schedule("A")
        tick()
        coordinator.disconnected("A")
        coordinator.schedule("A")
        tick()
        deliver(1)
        deliver()
        tick(1500)
        deliver()
        assertEquals(listOf("A"), writes)
        assertEquals(2, reads)
        assertTrue(timers.isEmpty())
    }

    @Test fun cancellationIsPerDevice() {
        coordinator.schedule("A")
        coordinator.schedule("B")
        tick()
        tick()
        coordinator.cancel("A")
        deliver()
        deliver()
        assertEquals(listOf("B"), writes)
    }

    @Test fun detachedListenerDoesNotCancelSharedWork() {
        coordinator.schedule("A", this) { fail("Detached callback") }
        coordinator.schedule("A")
        coordinator.detach(this)
        tick()
        deliver()
        tick(1500)
        deliver()
        assertEquals(listOf("A"), writes)
    }

    @Test fun retryBudgetIsFourAttempts() {
        failure = ProfileUnavailable("busy")
        coordinator.schedule("A")
        repeat(4) {
            tick()
            coordinator.schedule("A")
            deliver()
        }
        assertTrue(timers.isEmpty())
    }

    @Test fun cancelledVerificationCannotComplete() {
        coordinator.schedule("A", this) { fail("Stale verification") }
        tick()
        deliver()
        tick(1500)
        coordinator.cancel("A")
        deliver()
        assertEquals(1, reads)
        assertTrue(timers.isEmpty())
    }

    @Test fun timeoutExhaustsBudgetAndReleasesAddress() {
        failure = ProfileTimeout()
        coordinator.schedule("A")
        repeat(4) { tick(); deliver() }
        assertTrue(timers.isEmpty())
        failure = null
        coordinator.schedule("A")
        tick()
        deliver()
        assertEquals(listOf("A"), writes)
    }

    @Test fun negotiationRetriesAndCancellationStopsFurtherAttempts() {
        failure = CodecUnavailable("negotiating")
        coordinator.schedule("A")
        tick()
        deliver()
        tick()
        coordinator.cancel("A")
        deliver()
        assertTrue(timers.isEmpty())
    }

    @Test fun permanentFailuresTerminateImmediately() {
        for (error in listOf(SecurityException(), NoSuchMethodException(),
            IllegalAccessException(), IllegalStateException("association missing"),
            IllegalStateException("disconnected"))) {
            failure = error
            coordinator.schedule("A")
            tick()
            deliver()
            assertTrue(timers.isEmpty())
        }
    }

    @Test fun disabledDeviceIgnoresResidualPresenceAndLateProfile() {
        coordinator.schedule("A")
        tick()
        coordinator.cancel("A")
        enabled = false
        coordinator.schedule("A")
        deliver()
        assertEquals(0, reads)
        assertTrue(timers.isEmpty() && writes.isEmpty())
    }

    @Test fun permissionLossInvalidatesManualAndAutomaticAcrossRegrant() {
        coordinator.schedule("A")
        tick()
        val token = coordinator.beginManual("B")
        permitted = false
        coordinator.permissionLost()
        coordinator.schedule("A")
        assertTrue(timers.isEmpty())
        permitted = true
        deliver()
        assertTrue(writes.isEmpty())
        assertFalse(coordinator.isManualCurrent("B", token))
        coordinator.schedule("A")
        tick()
        deliver()
        assertEquals(listOf("A"), writes)
    }

    @Test fun permissionLossDuringReadPreventsWriteAndRetry() {
        afterRead = { permitted = false }
        coordinator.schedule("A")
        tick()
        deliver()
        assertTrue(timers.isEmpty() && writes.isEmpty())
    }

    private fun mismatch(priorFailures: Int = 0) {
        coordinator.schedule("A")
        failure = ProfileTimeout()
        repeat(priorFailures) {
            tick()
            deliver()
        }
        failure = null
        tick()
        deliver()
        configured = LdacQuality.BALANCED
        tick(1500)
        deliver()
    }

    @Test fun matchingInitialVerificationEndsWithoutRecovery() {
        coordinator.schedule("A")
        tick()
        deliver()
        tick(1500)
        deliver()
        assertEquals("Automatic restoration verified", logs.last())
        assertEquals(1, writes.size)
        assertTrue(timers.isEmpty() && callbacks.isEmpty())
    }

    @Test fun mismatchRecoversAndVerifiesWithinLastAvailableAttempt() {
        mismatch(priorFailures = 2)
        coordinator.schedule("A")
        tick()
        deliver()
        configured = LdacQuality.HIGH
        tick(1500)
        deliver()
        assertTrue(logs.last().contains("verified after recovery"))
        assertEquals(2, writes.size)
        assertTrue(timers.isEmpty() && callbacks.isEmpty())
    }

    @Test fun secondMismatchTerminatesAndReleasesDevice() {
        mismatch()
        tick()
        deliver()
        tick(1500)
        deliver()
        assertTrue(logs.last().contains("still differs"))
        assertEquals(2, writes.size)
        assertTrue(timers.isEmpty())
        coordinator.schedule("A")
        assertEquals(1, timers.size)
    }

    @Test fun fourthAttemptMismatchCannotExceedBudget() {
        mismatch(priorFailures = 3)
        assertTrue(logs.last().contains("all 4 attempts used"))
        assertTrue(timers.isEmpty() && callbacks.isEmpty())
        assertEquals(1, writes.size)
    }

    @Test fun temporaryRecoveryFailureDoesNotRestartRetries() {
        mismatch()
        tick()
        failure = ProfileTimeout()
        deliver()
        assertTrue(logs.last().contains("recovery failed"))
        assertTrue(timers.isEmpty())
    }

    @Test fun failedVerificationReadIsNotAMismatch() {
        coordinator.schedule("A")
        tick()
        deliver()
        tick(1500)
        failure = ProfileTimeout()
        deliver()
        assertTrue(logs.last().contains("Verification failed"))
        assertTrue(timers.isEmpty())
    }

    @Test fun manualChangeInvalidatesOutstandingRecoveryProfile() {
        mismatch()
        tick()
        coordinator.beginManual("A")
        deliver()
        assertEquals(1, writes.size)
        assertTrue(timers.isEmpty())
    }

    @Test fun disabledAutomationBlocksPendingRecovery() {
        mismatch()
        enabled = false
        tick()
        assertTrue(callbacks.isEmpty())
        assertEquals(1, writes.size)
    }

    @Test fun disconnectCancelsRecoveryDelay() {
        mismatch()
        coordinator.disconnected("A")
        assertTrue(timers.isEmpty() && callbacks.isEmpty())
    }

    @Test fun permissionLossBlocksRecoveryCallback() {
        mismatch()
        tick()
        permitted = false
        deliver()
        assertTrue(timers.isEmpty())
        assertEquals(1, writes.size)
    }

    @Test fun preferenceChangeDuringRecoveryReadPreventsWrite() {
        mismatch()
        tick()
        afterRead = { quality = LdacQuality.CONNECTION }
        deliver()
        assertTrue(timers.isEmpty())
        assertEquals(1, writes.size)
    }

    @Test fun delayedEventsAfterVerificationCannotProduceAnotherWrite() {
        val session = PermissionSession { permitted }
        val directory = AssociationDirectory(36, session, { emptyList() }, { listOf(Association(7, "A")) })
        val adapter = PresenceAdapter(36, session, directory, { enabled }, { listOf("A") },
            { enabled = false }, { _, done -> done(true) }, { address, arrival -> coordinator.scheduleFrom(address, arrival) },
            coordinator::disconnected, logs::add)
        adapter.modern(7, PresenceEvent.CONNECTED)
        adapter.audio("A", true)
        tick()
        deliver()
        tick(1500)
        deliver()
        adapter.legacy("A", 7, true)
        adapter.audio("A", true)
        adapter.modern(7, PresenceEvent.CONNECTED)
        assertTrue(timers.isEmpty())
        assertEquals(listOf("A"), writes)
        adapter.modern(7, PresenceEvent.DISCONNECTED)
        adapter.audio("A", true)
        tick()
        deliver()
        assertEquals(listOf("A", "A"), writes)
    }

    private fun exhaust(error: Exception) {
        failure = error
        coordinator.schedule("A")
        repeat(4) { tick(); deliver() }
        assertTrue(timers.isEmpty() && callbacks.isEmpty() && writes.isEmpty())
        assertEquals(4, logs.count { it.startsWith("Restoration attempt ") })
    }

    @Test fun confirmedAacSkipsAfterFourAttempts() {
        exhaust(CodecUnavailable("negotiation", observedNonLdac = "AAC"))
        assertTrue(logs.any { it.contains("attempt 4: LDAC inactive (AAC)") })
        assertEquals("Restoration skipped: LDAC is not active", logs.last())
    }

    @Test fun unavailableCodecDoesNotClaimLdacIsOff() {
        exhaust(CodecUnavailable("Waiting for LDAC negotiation"))
        assertEquals("Automatic restoration failed: Codec information unavailable", logs.last())
    }

    @Test fun lastObservationMustConfirmInactiveCodec() {
        coordinator.schedule("A")
        failure = CodecUnavailable("negotiation", observedNonLdac = "SBC")
        repeat(3) { tick(); deliver() }
        failure = ProfileTimeout()
        tick()
        deliver()
        assertEquals("Automatic restoration failed: Bluetooth profile acquisition timeout", logs.last())
        assertTrue(timers.isEmpty())
    }

    @Test fun temporaryNegotiationThenLdacStillVerifies() {
        coordinator.schedule("A")
        failure = CodecUnavailable("negotiation", observedNonLdac = "AAC")
        tick()
        deliver()
        failure = null
        tick()
        deliver()
        tick(1500)
        deliver()
        assertEquals("Automatic restoration verified", logs.last())
        assertEquals(1, writes.size)
        assertFalse(logs.any { "skipped" in it })
    }

    @Test fun profileAcquisitionFailureRemainsDistinct() {
        exhaust(ProfileUnavailable("sensitive"))
        assertEquals("Automatic restoration failed: Bluetooth profile acquisition failed", logs.last())
    }

    @Test fun terminalFailureCategoriesHaveNoRetriesOrExceptionDetails() {
        for ((error, category) in listOf(
            SecurityException("private") to "Permission or access denied",
            IllegalStateException("Device association required") to "Companion association missing",
            IllegalStateException("Device disconnected") to "Device disconnected",
            NoSuchMethodException("private") to "Unsupported codec access"
        )) {
            coordinator.schedule("A")
            failure = error
            tick()
            deliver()
            assertEquals("Automatic restoration failed: $category", logs.last())
            assertTrue(timers.isEmpty())
        }
    }

    @Test fun verificationMismatchNeverReportedAsInactiveCodec() {
        mismatch()
        tick()
        deliver()
        tick(1500)
        deliver()
        assertTrue(logs.last().contains("still differs"))
        assertFalse(logs.any { "skipped" in it })
    }
}
