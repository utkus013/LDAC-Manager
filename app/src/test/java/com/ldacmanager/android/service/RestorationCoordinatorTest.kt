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
            action: (RestorationProfile) -> Boolean,
            result: (Result<Boolean>) -> Unit
        ) {
            callbacks.add {
                result(runCatching {
                    failure?.let { throw it }
                    action(object : RestorationProfile {
                        override fun readQuality(): LdacQuality {
                            reads++
                            afterRead()
                            return configured
                        }
                        override fun apply(quality: LdacQuality): Boolean {
                            writes.add(address)
                            return true
                        }
                    })
                })
            }
        }
    })

    private fun tick(ms: Long = 2000) {
        val timer = timers.removeAt(0)
        assertEquals(ms, timer.first)
        timer.second()
    }

    private fun deliver(index: Int = 0) = callbacks.removeAt(index).invoke()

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
            { enabled = false }, { _, done -> done(true) }, { coordinator.schedule(it) },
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
