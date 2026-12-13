package com.ldacmanager.android.service

import android.content.Context
import android.os.Build
import com.ldacmanager.android.bluetooth.BluetoothConnectionManager
import com.ldacmanager.android.bluetooth.CompanionController
import com.ldacmanager.android.data.PreferencesRepository
import com.ldacmanager.android.util.DiagnosticLogger

/**
 * Connect service events to saved preferences and restoration even when no UI refresh listener exists.
 */
internal class PresenceEvents(context: Context, restorer: RestorationCoordinator) {
    private val connection = BluetoothConnectionManager(context)
    private val repository = PreferencesRepository(context)
    private val listeners = mutableSetOf<() -> Unit>()

    fun listen(refresh: () -> Unit): () -> Unit {
        listeners.add(refresh)
        return { listeners.remove(refresh) }
    }

    private fun refresh() = listeners.toList().forEach { it() }

    val adapter = PresenceAdapter(
        sdk = Build.VERSION.SDK_INT,
        session = connection.session,
        directory = CompanionController(context).directory,
        enabled = { repository.getDevice(it)?.automatic == true },
        savedAddresses = {
            repository.getDevices().filter { it.automatic || repository.needsCleanup(it.address) }
                .map { it.address }
        },
        disable = { address ->
            repository.getDevice(address)?.let {
                repository.saveDevice(it.copy(automatic = false), cleanup = false)
                DiagnosticLogger.log("Association removed: automatic restoration off")
                refresh()
            }
        },
        probe = { address, done ->
            connection.getConnectedDevices { result ->
                done(result.getOrNull()?.any { it.address.equals(address, true) })
            }
        },
        schedule = { address, arrival -> restorer.scheduleFrom(address, arrival, this, ::refresh) },
        disconnect = restorer::disconnected,
        denied = { repository.permissionRecoveryPending = true },
        log = DiagnosticLogger::log
    )
}
