package com.ldacmanager.android.service

import com.ldacmanager.android.bluetooth.PermissionSession
import com.ldacmanager.android.data.DevicePreferences
import com.ldacmanager.android.util.DiagnosticText

// CDM registration is synchronous. Serialize reentrant requests per address and
// apply only the latest desired state when a platform call returns.
/**
 * Persist enablement after registration succeeds. Disabling takes effect even if Android needs a later cleanup.
 */
internal class ObservationSettings(
    private val session: PermissionSession,
    private val associated: (String) -> Boolean,
    private val start: (String) -> Unit,
    private val stop: (String) -> Unit,
    private val save: (DevicePreferences, Boolean) -> Unit,
    private val cancel: (String) -> Unit,
    private val report: (String) -> Unit,
    private val log: (String) -> Unit
) {
    private class Change(val device: DevicePreferences, val enable: Boolean, val ready: () -> Unit)
    private val changes = mutableMapOf<String, Change>()

    // Called on UI initialization or permission recovery, independently of A2DP connectivity.
    fun reconcile(
        devices: List<DevicePreferences>,
        recovering: Boolean,
        needsCleanup: (String) -> Boolean
    ): Boolean {
        val token = session.current() ?: return false
        for (device in devices) {
            if (!session.valid(token)) return false
            val address = device.address
            when {
                !device.automatic -> if (needsCleanup(address)) set(device, false)
                recovering -> set(device, true)
                else -> {
                    val present = try {
                        associated(address)
                    } catch (e: Exception) {
                        log("Association check failed: ${DiagnosticText.failure(e)}")
                        if (session.valid(token)) report("Could not check association for ${device.name}.")
                        continue
                    }
                    if (!session.valid(token)) return false
                    if (!present) {
                        cancel(address)
                        save(device.copy(automatic = false), false)
                        log("Companion association missing: automatic restoration off")
                        report("Automatic restoration is off. Associate ${device.name} again.")
                    }
                }
            }
        }
        return session.valid(token)
    }

    fun set(device: DevicePreferences, enabled: Boolean, ready: () -> Unit = {}) {
        val address = device.address
        val next = Change(device, enabled, ready)
        val busy = changes.put(address, next) != null
        if (!enabled) {
            cancel(address)
            save(device.copy(automatic = false), true)
        }
        if (busy) return
        try {
            while (true) {
                val change = changes.getValue(address)
                apply(change)
                if (changes[address] === change) return
            }
        } finally {
            changes.remove(address)
        }
    }

    private fun apply(change: Change) {
        val device = change.device
        val address = device.address
        val token = session.current() ?: return
        fun current() = changes[address] === change && session.valid(token)
        if (!change.enable) {
            try {
                if (associated(address) && current()) stop(address)
                if (current()) {
                    save(device.copy(automatic = false), false)
                    log("Background device observation disabled")
                }
            } catch (e: Exception) {
                log("Observation cleanup pending: ${DiagnosticText.failure(e)}")
                if (current()) report("Automatic restoration is off. Android could not stop observation.")
            }
            return
        }

        var missing = false
        try {
            missing = !associated(address)
            if (!current()) return
            check(!missing) { "Device association missing" }
            start(address)
        } catch (e: Exception) {
            log("Observation registration failed: ${DiagnosticText.failure(e)}")
            if (!current()) return
            cancel(address)
            save(device.copy(automatic = false), !missing)
            report(if (missing) "Associate ${device.name} again to enable automatic restoration."
                else "Could not enable background observation for ${device.name}. Automatic restoration is off.")
            return
        }
        if (!current()) return
        save(device.copy(automatic = true), false)
        log("Background device observation enabled")
        change.ready()
    }
}
