package com.ldacmanager.android.ui

import com.ldacmanager.android.bluetooth.BluetoothDisabled
import com.ldacmanager.android.bluetooth.ConnectedDevice
import com.ldacmanager.android.data.DevicePreferences
import com.ldacmanager.android.data.LdacQuality

data class AppState(
    val devices: List<ConnectedDevice> = emptyList(),
    val preferences: List<DevicePreferences> = emptyList(),
    val loading: Boolean = false,
    val hasBluetoothPermission: Boolean = false,
    val pendingQuality: Map<String, LdacQuality> = emptyMap(),
    val message: String? = null
)

internal fun AppState.disconnected(address: String) = copy(
    devices = devices.filterNot { it.address == address },
    pendingQuality = pendingQuality - address
)

internal fun AppState.refreshFailed(error: Throwable) =
    if (error is BluetoothDisabled) copy(devices = emptyList()) else this
