package com.ldacmanager.android.ui

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal const val VERSION_LABEL = "LDAC Manager · v0.9.4-C"

internal enum class ThemeMode(val label: String) {
    SYSTEM("System default"), LIGHT("Light"), DARK("Dark")
}

internal data class UiPreferences(
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColors: Boolean = false,
    val pureBlack: Boolean = false,
    val haptics: Boolean = true
) {
    fun dark(systemDark: Boolean) = when (theme) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    fun values() = mapOf(
        "theme" to theme.name, "dynamic" to dynamicColors,
        "black" to pureBlack, "haptics" to haptics
    )

    companion object {
        fun decode(values: Map<String, *>) = UiPreferences(
            ThemeMode.entries.firstOrNull { it.name == values["theme"] } ?: ThemeMode.SYSTEM,
            values["dynamic"] as? Boolean ?: false,
            values["black"] as? Boolean ?: false,
            values["haptics"] as? Boolean ?: true
        )
    }
}

internal class UiPreferencesRepository(context: Context) {
    private val app = context.applicationContext
    private val file by lazy { app.getSharedPreferences("ldac_ui", Context.MODE_PRIVATE) }

    suspend fun load() = withContext(Dispatchers.IO) {
        runCatching { UiPreferences.decode(file.all) }.getOrDefault(UiPreferences())
    }

    // apply updates the already-loaded in-process map immediately and queues disk I/O.
    fun save(settings: UiPreferences) {
        val edit = file.edit()
        settings.values().forEach { (key, value) ->
            when (value) {
                is String -> edit.putString(key, value)
                is Boolean -> edit.putBoolean(key, value)
            }
        }
        edit.apply()
    }
}

internal enum class Page {
    MAIN, SETTINGS, DIAGNOSTICS, ABOUT, PRIVACY;

    val parent: Page get() = when (this) {
        MAIN, SETTINGS -> MAIN
        else -> SETTINGS
    }
}

internal val AppState.refreshing get() = hasBluetoothPermission && loading && pendingQuality.isEmpty()

internal fun AppState.requestRefresh(refresh: () -> Unit): Boolean {
    if (!hasBluetoothPermission || loading) return false
    refresh()
    return true
}

internal fun feedbackEnabled(enabled: Boolean, changed: Boolean) = enabled && changed
