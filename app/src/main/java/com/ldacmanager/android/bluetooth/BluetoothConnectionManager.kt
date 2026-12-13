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

internal class BluetoothDisabled : IllegalStateException("Bluetooth unavailable")

/**
 * Lend an A2DP proxy only for the duration of the action. Permission loss invalidates both work and delivery.
 */
class BluetoothConnectionManager(context: Context) {

    private val context = context.applicationContext

    private val handler = Handler(Looper.getMainLooper())

    private val adapter
        get() = context.getSystemService(
            BluetoothManager::class.java
        )?.adapter

    private companion object {
        var sharedSession: PermissionSession? = null
    }

    internal val session = sharedSession ?: this.context.let { app ->
        PermissionSession {
            app.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) ==
                PackageManager.PERMISSION_GRANTED
        }.also { sharedSession = it }
    }

    // A refresh may have started before shutdown. An inaccessible adapter
    // alone is not proof of shutdown.
    internal fun isDisabled() = runCatching { adapter?.isEnabled == false }.getOrDefault(false)

    fun hasPermission() = session.current() != null

    @SuppressLint("MissingPermission")
    fun <T> withProfile(
        action: (BluetoothProfile) -> T,
        onResult: (Result<T>) -> Unit
    ) {
        val token = session.current()
        if (token == null) {
            onResult(Result.failure(SecurityException("Bluetooth permission required")))
            return
        }
        val bluetoothAdapter = try {
            val current = adapter ?: throw IllegalStateException("Bluetooth unavailable")
            if (!current.isEnabled) throw BluetoothDisabled()
            current
        } catch (e: Exception) {
            onResult(Result.failure(e))
            return
        }

        val request = ProfileAcquisition<BluetoothProfile, T>(
            { proxy ->
                if (!session.valid(token)) throw SecurityException("Bluetooth permission changed")
                action(proxy)
            },
            { bluetoothAdapter.closeProfileProxy(BluetoothProfile.A2DP, it) },
            { result ->
                if (session.valid(token)) onResult(result)
                else onResult(Result.failure(SecurityException("Bluetooth permission changed")))
            }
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
