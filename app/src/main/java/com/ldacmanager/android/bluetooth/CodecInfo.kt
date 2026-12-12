
package com.ldacmanager.android.bluetooth

import com.ldacmanager.android.data.LdacQuality

data class CodecInfo(
    val name: String,
    val type: Int,
    val priority: Int,
    val sampleRate: Int,
    val bitsPerSample: Int,
    val channelMode: Int,
    val codecSpecific1: Long
) {
    val isLdac: Boolean
        get() = type == 4

    val quality: LdacQuality?
        get() = if (isLdac) {
            LdacQuality.fromCodecValue(codecSpecific1)
        } else {
            null
        }

    val sampleRateLabel: String
        get() = when (sampleRate) {
            1 -> "44.1 kHz"
            2 -> "48 kHz"
            4 -> "88.2 kHz"
            8 -> "96 kHz"
            16 -> "176.4 kHz"
            32 -> "192 kHz"
            else -> "Unknown"
        }

    val bitDepthLabel: String
        get() = when (bitsPerSample) {
            1 -> "16-bit"
            2 -> "24-bit"
            4 -> "32-bit"
            else -> "Unknown"
        }

    val channelModeLabel: String
        get() = when (channelMode) {
            1 -> "Mono"
            2 -> "Stereo"
            else -> "Unknown"
        }
}
