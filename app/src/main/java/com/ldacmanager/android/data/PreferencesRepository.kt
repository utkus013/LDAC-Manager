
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

    fun removeDevice(address: String) {
        val addresses = prefs
            .getStringSet("devices", emptySet())
            .orEmpty()
            .toMutableSet()

        addresses.remove(address)

        prefs.edit()
            .putStringSet("devices", addresses)
            .remove("${address}_name")
            .remove("${address}_quality")
            .remove("${address}_automatic")
            .remove("${address}_cleanup")
            .apply()
    }

    var restoreAfterBoot: Boolean
        get() = prefs.getBoolean("restore_after_boot", true)
        set(value) {
            prefs.edit()
                .putBoolean("restore_after_boot", value)
                .apply()
        }

    var theme: String
        get() = prefs.getString("theme", "SYSTEM") ?: "SYSTEM"
        set(value) {
            prefs.edit()
                .putString("theme", value)
                .apply()
        }
}
