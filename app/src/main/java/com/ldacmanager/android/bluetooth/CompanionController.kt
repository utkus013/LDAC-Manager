package com.ldacmanager.android.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.companion.AssociationRequest
import android.companion.BluetoothDeviceFilter
import android.companion.CompanionDeviceManager
import android.content.Context
import android.content.IntentSender
import android.os.Build

class CompanionController(context: Context) {

    private val manager = context.getSystemService(
        CompanionDeviceManager::class.java
    )

    @Suppress("DEPRECATION")
    fun startObserving(address: String) {
        val cdm = manager
            ?: error("Companion Device Manager unavailable")

        check(isAssociated(address)) {
            "Device association required"
        }

        cdm.startObservingDevicePresence(address)
    }

    @Suppress("DEPRECATION")
    fun stopObserving(address: String) {
        val cdm = manager
            ?: error("Companion Device Manager unavailable")

        cdm.stopObservingDevicePresence(address)
    }

    @Suppress("DEPRECATION")
    fun isAssociated(address: String): Boolean {
        val cdm = manager ?: return false

        return if (Build.VERSION.SDK_INT >= 33) {
            cdm.myAssociations.any {
                it.deviceMacAddress
                    ?.toString()
                    ?.equals(address, ignoreCase = true) == true
            }
        } else {
            cdm.associations.any {
                it.equals(address, ignoreCase = true)
            }
        }
    }

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    fun associate(
        device: BluetoothDevice,
        onChooser: (IntentSender) -> Unit,
        onError: (String) -> Unit
    ) {
        val cdm = manager

        if (cdm == null) {
            onError("Companion Device Manager unavailable")
            return
        }

        val filter = BluetoothDeviceFilter.Builder()
            .setAddress(device.address)
            .build()

        val request = AssociationRequest.Builder()
            .addDeviceFilter(filter)
            .setSingleDevice(true)
            .build()

        try {
            cdm.associate(
                request,
                object : CompanionDeviceManager.Callback() {

                    override fun onDeviceFound(
                        chooserLauncher: IntentSender
                    ) {
                        onChooser(chooserLauncher)
                    }

                    override fun onFailure(
                        error: CharSequence?
                    ) {
                        onError(
                            error?.toString()
                                ?: "Association failed"
                        )
                    }
                },
                null
            )
        } catch (e: Exception) {
            onError(e.message ?: "Association failed")
        }
    }
}