package com.ldacmanager.android.service

import com.ldacmanager.android.bluetooth.CodecUnavailable
import com.ldacmanager.android.bluetooth.ProfileTimeout
import com.ldacmanager.android.bluetooth.ProfileUnavailable
import com.ldacmanager.android.data.DevicePreferences
import com.ldacmanager.android.data.LdacQuality

internal interface RestorationProfile {
    fun readQuality(): LdacQuality?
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
}

// All entry points and callbacks run on the main looper. Identity is the generation token.
internal class RestorationCoordinator(private val env: RestorationEnvironment) {
    private class Operation(val address: String, val quality: LdacQuality) {
        var acquisition: Any? = null
        var cancelDelay: (() -> Unit)? = null
        val listeners = mutableMapOf<Any, () -> Unit>()
    }

    private val active = mutableMapOf<String, Operation>()
    private val manual = mutableMapOf<String, Any>()

    fun schedule(address: String, owner: Any? = null, onComplete: () -> Unit = {}) {
        if (!env.permitted() || address in manual) return
        val pref = env.preference(address)?.takeIf { it.automatic } ?: return
        val op = active.getOrPut(address) {
            env.log("Scheduling restoration for ${pref.name}")
            Operation(address, pref.quality).also { operation ->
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

    private fun acquire(op: Operation, attempt: Int = 0, verify: Boolean = false) {
        if (!current(op)) return
        op.cancelDelay = null
        val request = Any()
        op.acquisition = request
        fun valid() = op.acquisition === request && current(op)
        env.withProfile(op.address, action = { profile ->
            if (!valid()) return@withProfile false
            val quality = profile.readQuality()
            if (verify) quality == op.quality
            else valid() && profile.apply(op.quality)
        }, result = { result ->
            if (!valid()) return@withProfile
            op.acquisition = null
            when {
                verify -> {
                    env.log(result.fold(
                        { if (it) "Automatic restoration verified" else "Quality verification mismatch" },
                        { "Verification failed: ${it.message}" }
                    ))
                    complete(op)
                }
                result.isSuccess -> {
                    env.log(if (result.getOrThrow()) "Requested ${op.quality.title}"
                        else "Preferred quality already active")
                    op.cancelDelay = env.delay(1500) { acquire(op, verify = true) }
                }
                else -> {
                    env.log("Restoration attempt ${attempt + 1}: ${result.exceptionOrNull()?.message}")
                    val failure = result.exceptionOrNull()
                    val retryable = failure is CodecUnavailable ||
                        failure is ProfileUnavailable || failure is ProfileTimeout
                    if (retryable && attempt < 3) {
                        op.cancelDelay = env.delay(2000) { acquire(op, attempt + 1) }
                    } else {
                        env.log("Automatic restoration failed")
                        complete(op)
                    }
                }
            }
        })
    }

    private fun complete(op: Operation) {
        active.remove(op.address)
        op.listeners.values.forEach { it() }
        op.listeners.clear()
    }
}
