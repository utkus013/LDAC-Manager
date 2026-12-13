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

/**
 * Share restoration ownership across service and UI lifetimes without retaining an Activity.
 */
internal class QualityRestorer private constructor(context: Context) {
    companion object {
        private var instance: QualityRestorer? = null

        @Synchronized
        fun get(context: Context): QualityRestorer =
            instance ?: run {
                DiagnosticLogger.initialize(context.applicationContext)
                QualityRestorer(context.applicationContext).also { instance = it }
            }
    }

    private val env = AndroidRestorationEnvironment(context, ::audioAbsent)
    val coordinator = RestorationCoordinator(
        env, android.os.SystemClock::elapsedRealtimeNanos, RestorationPolicy.buildPolicy, DiagnosticLogger::device
    ).also(env::observePermissionLoss)
    val presence = PresenceEvents(context, coordinator)

    // A companion hint can precede the actual A2DP connection. Re-arm only
    // this device when a live profile proves the earlier hint was premature.
    private fun audioAbsent(address: String) {
        presence.adapter.forget(address)
    }
}

private class AndroidRestorationEnvironment(
    context: Context,
    private val audioAbsent: (String) -> Unit
) : RestorationEnvironment {
    private val connection = BluetoothConnectionManager(context)
    private val companion = CompanionController(context)
    private val repository = PreferencesRepository(context)
    private val handler = Handler(Looper.getMainLooper())

    fun observePermissionLoss(coordinator: RestorationCoordinator) {
        connection.session.onLoss {
            repository.permissionRecoveryPending = true
            DiagnosticLogger.log("Bluetooth permission lost")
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
    override fun logDevice(address: String, message: String) = DiagnosticLogger.device(address, message)

    override fun delay(ms: Long, task: () -> Unit): () -> Unit {
        val runnable = Runnable { task() }
        handler.postDelayed(runnable, ms)
        return { handler.removeCallbacks(runnable) }
    }

    @SuppressLint("MissingPermission")
    override fun withProfile(
        address: String,
        early: Boolean,
        action: (RestorationProfile) -> Boolean,
        result: (Result<Boolean>) -> Unit
    ) {
        // The manager closes even a stale callback's proxy in its finally block.
        connection.withProfile(action = { proxy ->
            action(object : RestorationProfile {
                private fun connectedDevice() = proxy.connectedDevices
                    .firstOrNull { it.address == address }
                    ?: run {
                        if (early) throw EarlyAudioAbsent()
                        audioAbsent(address)
                        error("Device disconnected")
                    }

                override fun readQuality(connected: () -> Unit): LdacQuality? {
                    val device = connectedDevice()
                    connected()
                    check(companion.isAssociated(address)) { "Device association required" }
                    val codec = LdacController.readCodec(proxy, device)
                    if (!codec.isLdac) throw CodecUnavailable(
                        "Waiting for LDAC negotiation", observedNonLdac = codec.name.takeIf { codec.type in 0..3 }
                    )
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
