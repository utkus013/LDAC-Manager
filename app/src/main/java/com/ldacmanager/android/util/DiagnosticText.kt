package com.ldacmanager.android.util

import com.ldacmanager.android.bluetooth.CodecUnavailable
import com.ldacmanager.android.bluetooth.ProfileTimeout
import com.ldacmanager.android.bluetooth.ProfileUnavailable

internal object DiagnosticText {
    const val MAX_MESSAGE = 256
    private val hardware = Regex(
        """(?i)(?:[0-9a-f]{2}[:-]){5,7}[0-9a-f]{2}|(?:[0-9a-f]{4}\.){2}[0-9a-f]{4}|[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}|[0-9a-f]{12,}"""
    )
    private val identifier = Regex(
        """(?i)\b(?:association[ _-]?id|device[ _-]?id|android[ _-]?id|serial(?:[ _-]?number)?|imei|uuid|hardware[ _-]?id)\s*[:=#]\s*["']?[\w.-]+|\bassociation(?:[ _-]?id)?\s*[:=#]?\s*\d+"""
    )
    private val controls = Regex("""\p{C}""")
    private val unsafe = Regex("""(?i)\b\w*(?:exception|throwable)\b|(?:^|\s)at [\w.$]+\(|[/\\](?:data|storage|users|home|sdcard)[/\\]|[\r\n]""")

    // Callers supply app-defined messages and categories only. This is a second
    // boundary for identifiers and malformed records, not a Throwable formatter.
    fun sanitize(message: String): String {
        val bounded = message.take(MAX_MESSAGE * 2)
        if (unsafe.containsMatchIn(bounded)) return "Diagnostic details withheld"
        return bounded.replace(hardware, "[hardware]")
            .replace(identifier, "[identifier]")
            .replace(controls, " ")
            .trim().take(MAX_MESSAGE)
    }

    fun codec(name: String) = when (name) {
        "LDAC", "AAC", "SBC", "aptX", "aptX HD" -> name
        else -> "unknown codec"
    }

    fun failure(error: Throwable?): String = when (error) {
        is ProfileTimeout -> "Bluetooth profile acquisition timeout"
        is ProfileUnavailable -> "Bluetooth profile acquisition failed"
        is CodecUnavailable -> error.observedNonLdac?.let { "LDAC inactive (${codec(it)})" }
            ?: "Codec information unavailable"
        is SecurityException -> "Permission or access denied"
        is ReflectiveOperationException, is LinkageError -> "Unsupported codec access"
        is IllegalStateException -> when (error.message) {
            "Device association required", "Device association missing" -> "Companion association missing"
            "Device disconnected" -> "Device disconnected"
            "Bluetooth unavailable" -> "Bluetooth unavailable"
            "LDAC is not currently active" -> "LDAC is not active"
            else -> "Operation unavailable"
        }
        else -> "Unexpected operation failure"
    }
}
