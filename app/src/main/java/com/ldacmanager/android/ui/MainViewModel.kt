package com.ldacmanager.android.ui

import android.annotation.SuppressLint
import android.app.Application
import android.content.IntentSender
import androidx.lifecycle.AndroidViewModel
import com.ldacmanager.android.bluetooth.*
import com.ldacmanager.android.data.*
import com.ldacmanager.android.util.DiagnosticLogger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import android.bluetooth.BluetoothA2dp
import android.content.Context
import android.content.IntentFilter
import android.os.Build
import com.ldacmanager.android.service.AudioConnectionReceiver
import com.ldacmanager.android.service.QualityRestorer

class MainViewModel(application: Application) :
    AndroidViewModel(application) {

    private val connection =
        BluetoothConnectionManager(application)

    private val companion =
        CompanionController(application)

    private val repository =
        PreferencesRepository(application)

    private val _state = MutableStateFlow(AppState())

    val state = _state.asStateFlow()

    val logs = DiagnosticLogger.entries
    private val restorer = QualityRestorer.get(application)

    private val refreshes = RefreshCoordinator<List<ConnectedDevice>>(::fetchDevices, ::publishDevices)
    private val manualRequests = mutableMapOf<String, Any>()
    private var receiverRegistered = false

    private val audioReceiver = AudioConnectionReceiver(
        onConnected = { address ->
            refreshChanged()
            restorer.schedule(address, this) {
                refreshChanged()
            }
        },
        onDisconnected = { address ->
            manualRequests.remove(address)
            restorer.disconnected(address)
            refreshChanged()
        }
    )

    init {
        refresh()
    }

    fun refresh() = refreshes.request(connection.hasPermission() != _state.value.hasBluetoothPermission)

    fun refreshChanged() = refreshes.request(changed = true)

    @SuppressLint("MissingPermission")
    private fun fetchDevices(done: (Result<List<ConnectedDevice>>) -> Unit) {
        val permitted = connection.hasPermission()

        _state.update {
            it.copy(
                hasBluetoothPermission = permitted,
                preferences = repository.getDevices(),
                loading = permitted
            )
        }

        if (!permitted) {
            done(Result.success(emptyList()))
            return
        }
        try {
            registerAudioReceiver()
        } catch (e: Exception) {
            done(Result.failure(e))
            return
        }

        connection.withProfile(
            action = { proxy ->
                proxy.connectedDevices.map { device ->

                    val address = device.address
                    val name = device.name ?: "Unknown device"
                    val associated =
                        companion.isAssociated(address)

                    var codec: CodecInfo? = null
                    var error: String? = null

                    if (associated) {
                        try {
                            codec = LdacController.readCodec(
                                proxy, device
                            )
                        } catch (e: Exception) {
                            error = (e.cause ?: e).message
                        }
                    }

                    ConnectedDevice(
                        address = address,
                        name = name,
                        associated = associated,
                        codec = codec,
                        error = error
                    )
                }
            },
            onResult = done
        )
    }

    private fun publishDevices(result: Result<List<ConnectedDevice>>) {
        result.onSuccess { devices ->
            _state.update {
                it.copy(
                    devices = devices,
                    loading = manualRequests.isNotEmpty(),
                    preferences = repository.getDevices()
                )
            }
            if (_state.value.hasBluetoothPermission) {
                DiagnosticLogger.log("Detected ${devices.size} audio device(s)")
            }
        }.onFailure { showMessage(it.message ?: "Bluetooth check failed") }
    }

    @SuppressLint("MissingPermission")
    fun associate(
        address: String,
        onChooser: (IntentSender) -> Unit
    ) {
        connection.getConnectedDevices { result ->
            result.onSuccess { devices ->
                val device = devices.firstOrNull {
                    it.address == address
                }

                if (device == null) {
                    showMessage("Device is no longer connected")
                    return@onSuccess
                }

                companion.associate(
                    device = device,
                    onChooser = onChooser,
                    onError = { showMessage(it) }
                )
            }

            result.onFailure {
                showMessage(it.message ?: "Association failed")
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun applyQuality(
        address: String,
        quality: LdacQuality
    ) {
        val token = restorer.beginManual(address)
        manualRequests[address] = token
        _state.update {
            it.copy(loading = true, message = null)
        }

        connection.withProfile(
            action = { proxy ->
                if (!restorer.isManualCurrent(address, token)) return@withProfile false
                val device = proxy.connectedDevices
                    .firstOrNull { it.address == address }
                    ?: error("Device disconnected")

                check(companion.isAssociated(address)) {
                    "Device association required"
                }

                val changed = LdacController.applyQuality(
                    proxy, device, quality
                )

                val previous = repository.getDevice(address)

                repository.saveDevice(
                    DevicePreferences(
                        address = address,
                        name = device.name ?: "Unknown device",
                        quality = quality,
                        automatic = previous?.automatic ?: false
                    )
                )

                changed
            },
            onResult = { result ->
                if (manualRequests[address] === token) manualRequests.remove(address)
                if (!restorer.finishManual(address, token)) {
                    _state.update {
                        it.copy(loading = refreshes.running || manualRequests.isNotEmpty())
                    }
                    return@withProfile
                }
                result.onSuccess { changed ->
                    val message = if (changed) {
                        "Requested ${quality.title}"
                    } else {
                        "${quality.title} already selected"
                    }

                    showMessage(message)
                    refreshChanged()
                }

                result.onFailure {
                    showMessage(
                        it.message ?: "Quality change failed"
                    )
                }
            }
        )
    }

    fun setAutomatic(
        address: String,
        enabled: Boolean
    ) {
        if (!enabled) restorer.cancel(address)
        val device = _state.value.devices.firstOrNull {
            it.address == address
        } ?: return

        val previous = repository.getDevice(address)
            ?: DevicePreferences(
                address = address,
                name = device.name,
                quality = device.codec?.quality
                    ?: LdacQuality.HIGH
            )

        repository.saveDevice(
            previous.copy(automatic = enabled)
        )

        _state.update {
            it.copy(preferences = repository.getDevices())
        }

        DiagnosticLogger.log(
            "Automatic restoration preference: $enabled"
        )

        if (enabled) {
            try {
                companion.startObserving(address)

                DiagnosticLogger.log(
                    "Background device observation enabled"
                )
            } catch (e: Exception) {
                showMessage(
                    "Background observation failed: ${e.message}"
                )
            }

            restorer.schedule(address, this) {
                refreshChanged()
            }
        } else {
            try {
                companion.stopObserving(address)

                DiagnosticLogger.log(
                    "Background device observation disabled"
                )
            } catch (e: Exception) {
                DiagnosticLogger.log(
                    "Could not stop observation: ${e.message}"
                )
            }
        }
    }

    private fun registerAudioReceiver() {
        if (receiverRegistered) return
        if (!connection.hasPermission()) return

        val context = getApplication<Application>()

        val filter = IntentFilter(
            BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED
        )

        if (Build.VERSION.SDK_INT >= 33) {
            context.registerReceiver(
                audioReceiver,
                filter,
                Context.RECEIVER_EXPORTED
            )
        } else {
            context.registerReceiver(
                audioReceiver,
                filter
            )
        }

        receiverRegistered = true
    }

    override fun onCleared() {
        refreshes.dispose()
        restorer.detach(this)

        if (receiverRegistered) {
            getApplication<Application>()
                .unregisterReceiver(audioReceiver)

            receiverRegistered = false
        }

        super.onCleared()
    }

    fun showMessage(message: String) {
        DiagnosticLogger.log(message)

        _state.update {
            it.copy(
                message = message,
                loading = refreshes.running || manualRequests.isNotEmpty()
            )
        }
    }

    fun clearMessage() {
        _state.update { it.copy(message = null) }
    }

    fun clearLogs() {
        DiagnosticLogger.clear()
    }
}
