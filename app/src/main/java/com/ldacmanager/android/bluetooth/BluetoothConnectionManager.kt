package com.ldacmanager.android.bluetooth

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.content.pm.PackageManager

class BluetoothConnectionManager(context: Context) {

    private val context = context.applicationContext

    private val adapter
        get() = context.getSystemService(
            BluetoothManager::class.java
        )?.adapter

    fun hasPermission(): Boolean {
        return context.checkSelfPermission(
            Manifest.permission.BLUETOOTH_CONNECT
        ) == PackageManager.PERMISSION_GRANTED
    }

    @SuppressLint("MissingPermission")
    fun <T> withProfile(
        action: (BluetoothProfile) -> T,
        onResult: (Result<T>) -> Unit
    ) {
        if (!hasPermission()) {
            onResult(
                Result.failure(
                    SecurityException("Bluetooth permission required")
                )
            )
            return
        }

        val bluetoothAdapter = adapter

        if (bluetoothAdapter == null ||
            !bluetoothAdapter.isEnabled
        ) {
            onResult(
                Result.failure(
                    IllegalStateException("Bluetooth unavailable")
                )
            )
            return
        }

        try {
            val started = bluetoothAdapter.getProfileProxy(
                context,
                object : BluetoothProfile.ServiceListener {

                    override fun onServiceConnected(
                        profile: Int,
                        proxy: BluetoothProfile
                    ) {
                        val result = try {
                            Result.success(action(proxy))
                        } catch (e: Exception) {
                            Result.failure(e.cause ?: e)
                        } finally {
                            bluetoothAdapter.closeProfileProxy(
                                profile,
                                proxy
                            )
                        }

                        onResult(result)
                    }

                    override fun onServiceDisconnected(
                        profile: Int
                    ) {
                        // Do not overwrite completed results.
                    }
                },
                BluetoothProfile.A2DP
            )

            if (!started) {
                onResult(
                    Result.failure(
                        IllegalStateException(
                            "Could not access A2DP profile"
                        )
                    )
                )
            }
        } catch (e: Exception) {
            onResult(Result.failure(e.cause ?: e))
        }
    }

    @SuppressLint("MissingPermission")
    fun getConnectedDevices(
        onResult: (Result<List<BluetoothDevice>>) -> Unit
    ) {
        withProfile(
            action = { it.connectedDevices.toList() },
            onResult = onResult
        )
    }
}