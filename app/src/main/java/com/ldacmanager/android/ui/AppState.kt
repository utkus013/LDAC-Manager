package com.ldacmanager.android.ui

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
