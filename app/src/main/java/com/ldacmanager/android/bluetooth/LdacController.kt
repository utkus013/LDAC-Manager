
package com.ldacmanager.android.bluetooth

import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothProfile
import com.ldacmanager.android.data.LdacQuality

/**
 * Read the live configuration again for a write so negotiation fields survive a change of LDAC preference.
 * Successful invocation only submits a request. A later read establishes the configured preference.
 */
object LdacController {

    private fun getConfig(
        proxy: BluetoothProfile,
        device: BluetoothDevice
    ): Any {
        val status = proxy.javaClass
            .getMethod(
                "getCodecStatus",
                BluetoothDevice::class.java
            )
            .invoke(proxy, device)
            ?: throw CodecUnavailable("Codec status unavailable")

        return status.javaClass
            .getMethod("getCodecConfig")
            .invoke(status)
            ?: throw CodecUnavailable("Codec configuration unavailable")
    }

    private fun readInt(
        config: Any,
        method: String
    ): Int {
        return config.javaClass
            .getMethod(method)
            .invoke(config) as Int
    }

    private fun readLong(
        config: Any,
        method: String
    ): Long {
        return config.javaClass
            .getMethod(method)
            .invoke(config) as Long
    }

    fun readCodec(
        proxy: BluetoothProfile,
        device: BluetoothDevice
    ): CodecInfo {
        val config = getConfig(proxy, device)
        val type = readInt(config, "getCodecType")

        val name = when (type) {
            0 -> "SBC"
            1 -> "AAC"
            2 -> "aptX"
            3 -> "aptX HD"
            4 -> "LDAC"
            else -> "Unknown codec ($type)"
        }

        return CodecInfo(
            name = name,
            type = type,
            priority = readInt(config, "getCodecPriority"),
            sampleRate = readInt(config, "getSampleRate"),
            bitsPerSample = readInt(config, "getBitsPerSample"),
            channelMode = readInt(config, "getChannelMode"),
            codecSpecific1 = readLong(
                config, "getCodecSpecific1"
            )
        )
    }

    fun applyQuality(
        proxy: BluetoothProfile,
        device: BluetoothDevice,
        quality: LdacQuality
    ): Boolean {
        val config = getConfig(proxy, device)
        val configClass = config.javaClass

        val codecType = readInt(config, "getCodecType")

        check(codecType == 4) {
            "LDAC is not currently active"
        }

        val currentValue = readLong(
            config, "getCodecSpecific1"
        )

        if (
            LdacQuality.fromCodecValue(currentValue) == quality
        ) {
            return false
        }

        val constructor = configClass.getConstructor(
            Int::class.javaPrimitiveType,
            Int::class.javaPrimitiveType,
            Int::class.javaPrimitiveType,
            Int::class.javaPrimitiveType,
            Int::class.javaPrimitiveType,
            Long::class.javaPrimitiveType,
            Long::class.javaPrimitiveType,
            Long::class.javaPrimitiveType,
            Long::class.javaPrimitiveType
        )

        val newConfig = constructor.newInstance(
            codecType,
            1000000,
            readInt(config, "getSampleRate"),
            readInt(config, "getBitsPerSample"),
            readInt(config, "getChannelMode"),
            quality.codecValue,
            readLong(config, "getCodecSpecific2"),
            readLong(config, "getCodecSpecific3"),
            readLong(config, "getCodecSpecific4")
        )

        proxy.javaClass.getMethod(
            "setCodecConfigPreference",
            BluetoothDevice::class.java,
            configClass
        ).invoke(proxy, device, newConfig)

        return true
    }
}
