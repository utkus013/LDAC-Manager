package com.ldacmanager.android.service

import com.ldacmanager.android.bluetooth.CodecUnavailable
import com.ldacmanager.android.bluetooth.ProfileTimeout
import com.ldacmanager.android.bluetooth.ProfileUnavailable
import com.ldacmanager.android.data.DevicePreferences
import com.ldacmanager.android.data.LdacQuality
import com.ldacmanager.android.util.DiagnosticText

internal interface RestorationProfile {
    fun readQuality(connected: () -> Unit): LdacQuality?
    fun apply(quality: LdacQuality): Boolean
}

internal interface RestorationEnvironment {
    fun permitted(): Boolean
    fun preference(address: String): DevicePreferences?
    fun delay(ms: Long, task: () -> Unit): () -> Unit
    fun withProfile(
        address: String,
        action: (RestorationProfile) -> Boolean,
        result: (Result<Boolean>) -> Unit
    )
    fun log(message: String)
    fun logDevice(address: String, message: String) = log(message)
}

// All entry points and callbacks run on the main looper. Identity is the generation token.
internal class RestorationCoordinator(
    private val env: RestorationEnvironment,
    private val now: () -> Long = System::nanoTime,
    private val report: (String, String) -> Unit = { _, _ -> }
) {
    private companion object {
        const val MAX_ATTEMPTS = 4
    }

    private class Operation(
        val address: String,
        val quality: LdacQuality,
        val timing: RestorationTiming
    ) {
        var attempts = 0
        var recovering = false
        var acquisition: Any? = null
        var cancelDelay: (() -> Unit)? = null
        val listeners = mutableMapOf<Any, () -> Unit>()
    }

    private val active = mutableMapOf<String, Operation>()
    private val manual = mutableMapOf<String, Any>()

    fun observeUi(address: String, start: Long, read: Long, type: Int) {
        active[address]?.timing?.observe(start, read, type)
    }

    fun schedule(address: String, owner: Any? = null, onComplete: () -> Unit = {}) =
        scheduleFrom(address, Arrival(Origin.APP, now()), owner, onComplete)

    fun scheduleFrom(address: String, arrival: Arrival, owner: Any? = null, onComplete: () -> Unit = {}) {
        val normalized = now()
        if (!env.permitted() || address in manual) return
        val pref = env.preference(address)?.takeIf { it.automatic } ?: return
        val op = active.getOrPut(address) {
            env.logDevice(address, "Scheduling restoration")
            Operation(address, pref.quality, RestorationTiming(arrival, normalized, now)).also { operation ->
                operation.cancelDelay = env.delay(2000) { acquire(operation) }
            }
        }
        if (owner != null) op.listeners[owner] = onComplete
    }

    fun detach(owner: Any) {
        active.values.forEach { it.listeners.remove(owner) }
    }

    fun cancel(address: String) {
        active.remove(address)?.let {
            it.cancelDelay?.invoke()
            it.listeners.clear()
            record(it, "cancelled")
        }
    }

    fun permissionLost() {
        active.keys.toList().forEach(::cancel)
        manual.clear()
    }

    fun disconnected(address: String) {
        cancel(address)
        manual.remove(address)
    }

    fun beginManual(address: String): Any {
        cancel(address)
        return Any().also { manual[address] = it }
    }

    fun isManualCurrent(address: String, token: Any) = manual[address] === token

    fun finishManual(address: String, token: Any): Boolean {
        if (!isManualCurrent(address, token)) return false
        manual.remove(address)
        return true
    }

    private fun current(op: Operation): Boolean {
        if (!env.permitted()) {
            permissionLost()
            return false
        }
        if (active[op.address] !== op) return false
        val pref = env.preference(op.address)
        if (pref?.automatic == true && pref.quality == op.quality) return true
        cancel(op.address)
        return false
    }

    private fun acquire(op: Operation, verify: Boolean = false) {
        if (!current(op)) return
        // Every application attempt, including recovery, consumes the same budget.
        // Read-only verification does not consume an attempt.
        if (!verify) op.attempts++
        op.cancelDelay = null
        val request = Any()
        op.acquisition = request
        fun valid() = op.acquisition === request && current(op)
        op.timing.begin(verify, op.recovering)
        env.withProfile(op.address, action = { profile ->
            if (!valid()) return@withProfile false
            op.timing.acquired()
            val quality = profile.readQuality(op.timing::connected)
            op.timing.active()
            if (verify) quality == op.quality
            else valid() && op.timing.apply { profile.apply(op.quality) }
        }, result = { result ->
            if (!valid()) return@withProfile
            op.timing.acquired()
            if (verify) op.timing.checked()
            op.acquisition = null
            when {
                verify -> verified(op, result)
                result.isSuccess -> {
                    env.logDevice(op.address, if (result.getOrThrow()) "Requested ${op.quality.title}"
                        else "Preferred quality already active")
                    op.cancelDelay = env.delay(1500) { acquire(op, verify = true) }
                }
                else -> {
                    val failure = result.exceptionOrNull()
                    val reason = DiagnosticText.failure(failure)
                    env.logDevice(op.address, "Restoration attempt ${op.attempts}: $reason")
                    val retryable = failure is CodecUnavailable ||
                        failure is ProfileUnavailable || failure is ProfileTimeout
                    if (!op.recovering && retryable && op.attempts < MAX_ATTEMPTS) {
                        op.cancelDelay = env.delay(2000) { acquire(op) }
                    } else {
                        val terminal = when {
                            op.recovering -> "Verification recovery failed: $reason"
                            op.attempts == MAX_ATTEMPTS && failure is CodecUnavailable &&
                                failure.observedNonLdac != null -> "Restoration skipped: LDAC is not active"
                            else -> "Automatic restoration failed: $reason"
                        }
                        env.logDevice(op.address, terminal)
                        complete(op, timingFailure(failure))
                    }
                }
            }
        })
    }

    private fun verified(op: Operation, result: Result<Boolean>) {
        when {
            result.isFailure -> {
                val stage = if (op.recovering) "Recovery verification" else "Verification"
                env.logDevice(op.address, "$stage failed: ${DiagnosticText.failure(result.exceptionOrNull())}")
            }
            result.getOrThrow() -> env.logDevice(op.address,
                if (op.recovering) "Automatic restoration verified after recovery"
                else "Automatic restoration verified"
            )
            op.recovering -> env.logDevice(op.address, "Verification recovery failed: configured LDAC quality still differs")
            op.attempts >= MAX_ATTEMPTS ->
                env.logDevice(op.address, "Quality verification mismatch: all $MAX_ATTEMPTS attempts used, no recovery")
            else -> {
                op.recovering = true
                env.logDevice(op.address, "Quality verification mismatch: scheduling one recovery attempt")
                op.cancelDelay = env.delay(2000) { acquire(op) }
                return
            }
        }
        complete(op, when {
            result.isFailure -> timingFailure(result.exceptionOrNull())
            result.getOrThrow() -> "verified"
            else -> "mismatch"
        })
    }

    private fun record(op: Operation, outcome: String) {
        runCatching { report(op.address, op.timing.summary(op.attempts, outcome)) }
    }

    private fun complete(op: Operation, outcome: String) {
        active.remove(op.address)
        record(op, outcome)
        op.listeners.values.forEach { it() }
        op.listeners.clear()
    }
}
