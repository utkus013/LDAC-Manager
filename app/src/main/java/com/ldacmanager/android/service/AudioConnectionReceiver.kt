package com.ldacmanager.android.service

import android.annotation.SuppressLint
import android.bluetooth.BluetoothA2dp
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import com.ldacmanager.android.util.DiagnosticLogger

class AudioConnectionReceiver(
    private val permitted: () -> Boolean,
    private val onConnected: (String, Long) -> Unit,
    private val onDisconnected: (String) -> Unit
) : BroadcastReceiver() {

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    override fun onReceive(
        context: Context,
        intent: Intent
    ) {
        val delivered = android.os.SystemClock.elapsedRealtimeNanos()
        if (
            intent.action !=
            BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED
        ) return

        if (!permitted()) return
        val device = if (Build.VERSION.SDK_INT >= 33) {
            intent.getParcelableExtra(
                BluetoothDevice.EXTRA_DEVICE,
                BluetoothDevice::class.java
            )
        } else {
            intent.getParcelableExtra<BluetoothDevice>(
                BluetoothDevice.EXTRA_DEVICE
            )
        } ?: return

        val state = intent.getIntExtra(
            BluetoothProfile.EXTRA_STATE,
            BluetoothProfile.STATE_DISCONNECTED
        )

        when (state) {

            BluetoothProfile.STATE_CONNECTED -> {
                DiagnosticLogger.device(device.address,
                    "Audio device connected"
                )

                onConnected(device.address, delivered)
            }

            BluetoothProfile.STATE_DISCONNECTED -> {
                DiagnosticLogger.device(device.address,
                    "Audio device disconnected"
                )

                onDisconnected(device.address)
            }
        }
    }
}
