package com.ldacmanager.android.service

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import com.ldacmanager.android.bluetooth.BluetoothConnectionManager
import com.ldacmanager.android.bluetooth.CodecUnavailable
import com.ldacmanager.android.bluetooth.CompanionController
import com.ldacmanager.android.bluetooth.LdacController
import com.ldacmanager.android.data.PreferencesRepository
import com.ldacmanager.android.util.DiagnosticLogger

import com.ldacmanager.android.data.LdacQuality

internal object QualityRestorer {
    private var instance: RestorationCoordinator? = null

    @Synchronized
    fun get(context: Context): RestorationCoordinator =
        instance ?: AndroidRestorationEnvironment(context.applicationContext).let { env ->
            RestorationCoordinator(env).also {
                env.observePermissionLoss(it)
                instance = it
            }
        }
}

private class AndroidRestorationEnvironment(context: Context) : RestorationEnvironment {
    private val connection = BluetoothConnectionManager(context)
    private val companion = CompanionController(context)
    private val repository = PreferencesRepository(context)
    private val handler = Handler(Looper.getMainLooper())

    fun observePermissionLoss(coordinator: RestorationCoordinator) {
        connection.session.onLoss {
            repository.permissionRecoveryPending = true
            coordinator.permissionLost()
        }
    }

    override fun permitted(): Boolean {
        val granted = connection.hasPermission()
        // A presence callback may be the only component running when access is lost.
        if (!granted && !repository.permissionRecoveryPending) {
            repository.permissionRecoveryPending = true
        }
        return granted
    }

    override fun preference(address: String) = repository.getDevice(address)

    override fun log(message: String) = DiagnosticLogger.log(message)

    override fun delay(ms: Long, task: () -> Unit): () -> Unit {
        val runnable = Runnable { task() }
        handler.postDelayed(runnable, ms)
        return { handler.removeCallbacks(runnable) }
    }

    @SuppressLint("MissingPermission")
    override fun withProfile(
        address: String,
        action: (RestorationProfile) -> Boolean,
        result: (Result<Boolean>) -> Unit
    ) {
        // The manager closes even a stale callback's proxy in its finally block.
        connection.withProfile(action = { proxy ->
            action(object : RestorationProfile {
                private fun connectedDevice() = proxy.connectedDevices
                    .firstOrNull { it.address == address }
                    ?: error("Device disconnected")

                override fun readQuality(): LdacQuality? {
                    val device = connectedDevice()
                    check(companion.isAssociated(address)) { "Device association required" }
                    val codec = LdacController.readCodec(proxy, device)
                    if (!codec.isLdac) throw CodecUnavailable("Waiting for LDAC negotiation")
                    return codec.quality
                }

                override fun apply(quality: LdacQuality): Boolean {
                    val device = connectedDevice()
                    check(companion.isAssociated(address)) { "Device association required" }
                    if (!permitted()) throw SecurityException("Bluetooth permission required")
                    return LdacController.applyQuality(proxy, device, quality)
                }
            })
        }, onResult = result)
    }
}
