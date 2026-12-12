package com.ldacmanager.android.service

import android.annotation.TargetApi
import android.companion.AssociationInfo
import android.companion.CompanionDeviceService
import android.companion.DevicePresenceEvent
import android.os.Build
import android.os.SystemClock
import com.ldacmanager.android.util.DiagnosticLogger

// Retain legacy overrides for older releases and framework compatibility delivery.
@Suppress("OVERRIDE_DEPRECATION")
class LdacCompanionService : CompanionDeviceService() {

    private lateinit var presence: PresenceAdapter

    override fun onCreate() {
        super.onCreate()

        presence = QualityRestorer.get(applicationContext).presence.adapter

        DiagnosticLogger.log(
            "Companion service started"
        )
    }

    // Never call super: the framework can bridge association callbacks to String callbacks.
    override fun onDeviceAppeared(address: String) = presence.legacy(address, null, true, SystemClock.elapsedRealtimeNanos())

    override fun onDeviceDisappeared(address: String) = presence.legacy(address, null, false, SystemClock.elapsedRealtimeNanos())

    @TargetApi(33)
    override fun onDeviceAppeared(associationInfo: AssociationInfo) = legacy(associationInfo, true)

    @TargetApi(33)
    override fun onDeviceDisappeared(associationInfo: AssociationInfo) = legacy(associationInfo, false)

    @TargetApi(33)
    private fun legacy(info: AssociationInfo, appeared: Boolean) {
        val delivered = SystemClock.elapsedRealtimeNanos()
        if (Build.VERSION.SDK_INT >= 35 && info.isSelfManaged) return
        val address = info.deviceMacAddress?.toString() ?: return
        presence.legacy(address, info.id, appeared, delivered)
    }

    @TargetApi(36)
    override fun onDevicePresenceEvent(event: DevicePresenceEvent) {
        val delivered = SystemClock.elapsedRealtimeNanos()
        if (event.associationId == DevicePresenceEvent.NO_ASSOCIATION) return
        val supportsRemoval = Build.VERSION.SDK_INT_FULL >= Build.VERSION_CODES_FULL.BAKLAVA_1
        presence.modern(event.associationId, classifyPresence(event.event, supportsRemoval), delivered)
    }

    override fun onDestroy() {
        DiagnosticLogger.log(
            "Companion service stopped"
        )

        super.onDestroy()
    }
}

// The framework integer constants are inlined. Removal was introduced in 36.1.
@TargetApi(36)
internal fun classifyPresence(event: Int, supportsRemoval: Boolean): PresenceEvent = when (event) {
    DevicePresenceEvent.EVENT_BT_CONNECTED -> PresenceEvent.CONNECTED
    DevicePresenceEvent.EVENT_BT_DISCONNECTED -> PresenceEvent.DISCONNECTED
    DevicePresenceEvent.EVENT_BLE_APPEARED -> PresenceEvent.BLE_NEAR
    DevicePresenceEvent.EVENT_BLE_DISAPPEARED -> PresenceEvent.BLE_AWAY
    else -> if (supportsRemoval && event == DevicePresenceEvent.EVENT_ASSOCIATION_REMOVED)
        PresenceEvent.REMOVED else PresenceEvent.OTHER
}
