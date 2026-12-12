package com.ldacmanager.android.service

import com.ldacmanager.android.bluetooth.PermissionSession
import com.ldacmanager.android.data.DevicePreferences

// CDM registration is synchronous. Serialize reentrant requests per address and
// apply only the latest desired state when a platform call returns.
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
                log("Observation cleanup pending: ${e.message}")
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
            log("Observation registration failed: ${e.message}")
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
