
package com.ldacmanager.android.data

import android.content.Context

class PreferencesRepository(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences(
            "ldac_manager_preferences",
            Context.MODE_PRIVATE
        )

    var permissionRecoveryPending: Boolean
        get() = prefs.getBoolean("permission_recovery", false)
        set(value) { prefs.edit().putBoolean("permission_recovery", value).apply() }

    fun needsCleanup(address: String) = prefs.getBoolean("${address}_cleanup", false)

    fun saveDevice(device: DevicePreferences, cleanup: Boolean = needsCleanup(device.address)) {
        val address = device.address

        val addresses = prefs
            .getStringSet("devices", emptySet())
            .orEmpty()
            .toMutableSet()

        addresses.add(address)

        prefs.edit()
            .putStringSet("devices", addresses)
            .putString("${address}_name", device.name)
            .putString("${address}_quality", device.quality.name)
            .putBoolean("${address}_automatic", device.automatic)
            .putBoolean("${address}_cleanup", cleanup)
            .apply()
    }

    fun getDevice(address: String): DevicePreferences? {
        val name = prefs.getString(
            "${address}_name", null
        ) ?: return null

        val qualityName = prefs.getString(
            "${address}_quality",
            LdacQuality.HIGH.name
        )

        val quality = LdacQuality.entries.firstOrNull {
            it.name == qualityName
        } ?: LdacQuality.HIGH

        return DevicePreferences(
            address = address,
            name = name,
            quality = quality,
            automatic = prefs.getBoolean(
                "${address}_automatic", false
            )
        )
    }

    fun getDevices(): List<DevicePreferences> {
        return prefs
            .getStringSet("devices", emptySet())
            .orEmpty()
            .mapNotNull { getDevice(it) }
            .sortedBy { it.name }
    }
}
