package com.ldacmanager.android.bluetooth

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper

class BluetoothConnectionManager(context: Context) {

    private val context = context.applicationContext

    private val handler = Handler(Looper.getMainLooper())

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
        val bluetoothAdapter = try {
            if (!hasPermission()) throw SecurityException("Bluetooth permission required")
            adapter?.takeIf { it.isEnabled } ?: throw IllegalStateException("Bluetooth unavailable")
        } catch (e: Exception) {
            onResult(Result.failure(e))
            return
        }

        val request = ProfileAcquisition(
            action,
            { bluetoothAdapter.closeProfileProxy(BluetoothProfile.A2DP, it) },
            onResult
        )
        request.start(delay = { ms, task ->
            val timer = Runnable { task() }
            handler.postDelayed(timer, ms)
            return@start { handler.removeCallbacks(timer) }
        }) {
            bluetoothAdapter.getProfileProxy(
                context,
                object : BluetoothProfile.ServiceListener {
                    override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) =
                        request.connected(proxy)

                    override fun onServiceDisconnected(profile: Int) = request.disconnected()
                },
                BluetoothProfile.A2DP
            )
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
