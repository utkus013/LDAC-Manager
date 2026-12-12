package com.ldacmanager.android.ui

import com.ldacmanager.android.bluetooth.CodecInfo
import com.ldacmanager.android.bluetooth.CodecUnavailable
import java.lang.reflect.InvocationTargetException
import com.ldacmanager.android.bluetooth.ConnectedDevice
import com.ldacmanager.android.data.LdacQuality

internal enum class Artwork { EARFUN_4I, BUDS, AUDIO }
private val earfun = Regex("""earfun[ -]+air[ -]+pro[ -]+4i""", RegexOption.IGNORE_CASE)
private val earbuds = Regex("""\b(?:airpods|earbuds?|buds|galaxybuds|tws|earfun)\b""", RegexOption.IGNORE_CASE)

internal fun artworkFor(name: String): Artwork = when {
    earfun.matches(name.trim()) -> Artwork.EARFUN_4I
    earbuds.containsMatchIn(name) -> Artwork.BUDS
    else -> Artwork.AUDIO
}

internal enum class ScreenMode { PERMISSION, LOADING, EMPTY, DEVICES }
internal val AppState.mode get() = when {
    !hasBluetoothPermission -> ScreenMode.PERMISSION
    devices.isNotEmpty() -> ScreenMode.DEVICES
    loading -> ScreenMode.LOADING
    else -> ScreenMode.EMPTY
}

internal enum class DeviceMode { ASSOCIATE, UNAVAILABLE, OTHER_CODEC, LDAC }
internal val ConnectedDevice.mode get() = when {
    !associated -> DeviceMode.ASSOCIATE
    codec == null -> DeviceMode.UNAVAILABLE
    !codec.isLdac -> DeviceMode.OTHER_CODEC
    else -> DeviceMode.LDAC
}

internal val CodecInfo.specs get() = listOf(sampleRateLabel, bitDepthLabel, channelModeLabel)
    .filterNot { it == "Unknown" }.joinToString(" · ")

internal val LdacQuality.label get() = when (this) {
    LdacQuality.HIGH -> "High quality"
    LdacQuality.BALANCED -> "Balanced"
    LdacQuality.CONNECTION -> "Connection priority"
    LdacQuality.ADAPTIVE -> "Adaptive"
}

internal val LdacQuality.subtitle get() = if (this == LdacQuality.ADAPTIVE) "Best effort" else title

internal fun qualityNote(current: LdacQuality?, saved: LdacQuality?, pending: LdacQuality?): String? =
    when {
        pending != null -> "Applying ${pending.label}…"
        current == null -> "Configured quality unavailable" + (saved?.let { " · Saved: ${it.label}" } ?: "")
        saved != null && current != saved -> "Saved: ${saved.label} · Configured: ${current.label}"
        else -> null
    }

internal fun codecError(failure: Throwable): String {
    val cause = if (failure is InvocationTargetException) failure.targetException else failure
    return when (cause) {
        is SecurityException -> "Bluetooth access denied. Check Nearby devices access and device association."
        is CodecUnavailable -> if (cause.observedNonLdac != null) "LDAC is not active."
            else "Codec information is temporarily unavailable. Try refreshing."
        is ReflectiveOperationException, is LinkageError, is UnsupportedOperationException ->
            "Codec information is unavailable on this Android implementation."
        is IllegalStateException -> when (cause.message) {
            "Device association required", "Device association missing" -> "Companion association required."
            "LDAC is not currently active" -> "LDAC is not active."
            else -> "Could not inspect the audio codec. Try refreshing."
        }
        else -> "Could not inspect the audio codec. Try refreshing."
    }
}

internal fun ConnectedDevice.canDisableOnly(automatic: Boolean) =
    associated && automatic && mode != DeviceMode.LDAC
