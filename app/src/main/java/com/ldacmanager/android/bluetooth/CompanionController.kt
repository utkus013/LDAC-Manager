package com.ldacmanager.android.bluetooth

import android.annotation.SuppressLint
import android.annotation.TargetApi
import android.bluetooth.BluetoothDevice
import android.companion.AssociationRequest
import android.companion.BluetoothDeviceFilter
import android.companion.CompanionDeviceManager
import android.companion.ObservingDevicePresenceRequest
import android.content.Context
import android.content.IntentSender
import android.os.Build

/**
 * Keep Android chooser and observation API differences here so callers can continue using device addresses.
 */
class CompanionController(context: Context) {

    private val manager = context.getSystemService(
        CompanionDeviceManager::class.java
    )

    private val cdm get() = manager ?: error("Companion Device Manager unavailable")

    // Framework exception messages can contain a MAC or association ID.
    private inline fun <T> platformCall(action: () -> T): T = try {
        action()
    } catch (_: SecurityException) {
        throw SecurityException("Companion access denied")
    } catch (e: Exception) {
        error("Companion request failed (${e.javaClass.simpleName})")
    }

    @Suppress("DEPRECATION")
    internal val directory = AssociationDirectory(
        Build.VERSION.SDK_INT, BluetoothConnectionManager(context).session,
        legacy = { platformCall { cdm.associations } },
        records = {
            check(Build.VERSION.SDK_INT >= 33)
            platformCall { modernAssociations() }
        }
    )

    @TargetApi(33)
    private fun modernAssociations() = cdm.myAssociations
        .filterNot { Build.VERSION.SDK_INT >= 35 && it.isSelfManaged }
        .map { Association(it.id, it.deviceMacAddress?.toString()) }

    fun startObserving(address: String) = observe(address, true)
    fun stopObserving(address: String) = observe(address, false)

    @Suppress("DEPRECATION")
    private fun observe(address: String, enabled: Boolean) {
        directory.observe(address, enabled, byAddress = { mac, start ->
            platformCall {
                if (start) cdm.startObservingDevicePresence(mac)
                else cdm.stopObservingDevicePresence(mac)
            }
        }, byId = { id, start ->
            check(Build.VERSION.SDK_INT >= 36)
            platformCall { observeById(id, start) }
        })
    }

    @TargetApi(36)
    private fun observeById(id: Int, start: Boolean) {
        val request = ObservingDevicePresenceRequest.Builder().setAssociationId(id).build()
        if (start) cdm.startObservingDevicePresence(request)
        else cdm.stopObservingDevicePresence(request)
    }

    fun isAssociated(address: String) = directory.resolve(address) != null

    @SuppressLint("MissingPermission")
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

                    override fun onAssociationPending(intentSender: IntentSender) {
                        if (Build.VERSION.SDK_INT >= 33) onChooser(intentSender)
                    }

                    @Suppress("OVERRIDE_DEPRECATION")
                    override fun onDeviceFound(
                        chooserLauncher: IntentSender
                    ) {
                        if (Build.VERSION.SDK_INT < 33) onChooser(chooserLauncher)
                    }

                    override fun onFailure(
                        error: CharSequence?
                    ) {
                        onError("Association failed")
                    }
                },
                null
            )
        } catch (e: Exception) {
            onError("Association failed")
        }
    }
}
