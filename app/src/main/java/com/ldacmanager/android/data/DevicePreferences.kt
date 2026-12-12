package com.ldacmanager.android.data

data class DevicePreferences(
    val address: String,
    val name: String,
    val quality: LdacQuality = LdacQuality.HIGH,
    val automatic: Boolean = false
)