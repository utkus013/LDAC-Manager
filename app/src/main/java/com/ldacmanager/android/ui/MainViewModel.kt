package com.ldacmanager.android.ui

import android.annotation.SuppressLint
import android.app.Application
import android.content.IntentSender
import androidx.lifecycle.AndroidViewModel
import com.ldacmanager.android.bluetooth.*
import com.ldacmanager.android.data.*
import com.ldacmanager.android.util.DiagnosticLogger
import com.ldacmanager.android.util.DiagnosticText
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import android.bluetooth.BluetoothA2dp
import android.content.Context
import android.content.IntentFilter
import android.os.Build
import android.os.SystemClock
import com.ldacmanager.android.service.AudioConnectionReceiver
import com.ldacmanager.android.service.QualityRestorer
import com.ldacmanager.android.service.ReadinessTicket
import com.ldacmanager.android.service.RestorationPolicy
import com.ldacmanager.android.service.ObservationSettings

/**
 * Publish only accepted refresh snapshots. A codec read can advance a matching pending restoration,
 * but the restoration acquires its own profile and checks the device again before writing.
 */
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
    private val restoration = QualityRestorer.get(application)
    private val restorer = restoration.coordinator

    private class Snapshot(
        val devices: List<ConnectedDevice>,
        val started: Long,
        val reads: Map<String, Long>,
        val tickets: Map<String, ReadinessTicket>
    )

    private val refreshes = RefreshCoordinator<Snapshot>(::fetchDevices, ::publishDevices)
    private var launchedAssociation: Pair<String, Any>? = null
    private val manualRequests = mutableMapOf<String, Any>()
    private var restoreOnNextSnapshot = false
    private var receiverRegistered = false

    private val session = connection.session
    private val removePermissionListener = session.onLoss(::permissionLost)
    private val presence = restoration.presence
    private val stopListening = presence.listen(::refreshChanged)
    private val observation = ObservationSettings(
        session, companion.directory::associatedForObservation,
        companion::startObserving, companion::stopObserving,
        { preference, cleanup ->
            repository.saveDevice(preference, cleanup)
            _state.update { it.copy(preferences = repository.getDevices()) }
        },
        { address ->
            presence.adapter.forget(address)
            restorer.cancel(address)
        }, ::displayMessage, DiagnosticLogger::log
    )

    private val audioReceiver = AudioConnectionReceiver(
        permitted = ::checkPermission,
        onConnected = { address, delivered ->
            // Assisted snapshots need a connection identity before fetch starts.
            if (restorer.policy == RestorationPolicy.BASELINE) refreshChanged()
            presence.adapter.audio(address, true, delivered)
            if (restorer.policy == RestorationPolicy.READINESS_ASSISTED) refreshChanged()
        },
        onDisconnected = { address ->
            manualRequests.remove(address)
            _state.update { it.disconnected(address) }
            presence.adapter.audio(address, false)
            refreshChanged()
        }
    )

    init {
        refresh()
    }

    fun permissionResult(granted: Boolean) {
        if (!granted) {
            session.revoke()
            if (!repository.permissionRecoveryPending || _state.value.hasBluetoothPermission) permissionLost()
            showMessage("Nearby devices access denied. Bluetooth controls are paused.")
        } else refresh()
    }

    private fun permissionLost() {
        repository.permissionRecoveryPending = true
        refreshes.invalidate()
        manualRequests.clear()
        launchedAssociation = null
        unregisterAudioReceiver()
        if (_state.value.hasBluetoothPermission) DiagnosticLogger.log("Bluetooth access lost")
        _state.value = AppState(preferences = repository.getDevices())
    }

    fun checkPermission(): Boolean {
        if (connection.hasPermission()) return true
        if (!repository.permissionRecoveryPending || _state.value.hasBluetoothPermission) permissionLost()
        return false
    }

    fun refresh() {
        if (checkPermission()) refreshes.request()
    }

    fun refreshChanged() {
        if (checkPermission()) refreshes.request(changed = true)
    }

    @SuppressLint("MissingPermission")
    private fun fetchDevices(done: (Result<Snapshot>) -> Unit) {
        val started = SystemClock.elapsedRealtimeNanos()
        val tickets = restorer.pendingTickets(presence.adapter::generation)
        val reads = mutableMapOf<String, Long>()
        val token = session.current() ?: return
        if (!_state.value.hasBluetoothPermission) {
            val recovering = repository.permissionRecoveryPending
            if (!observation.reconcile(repository.getDevices(), recovering, repository::needsCleanup)) return
            // Registration is independent of profile availability. A failed refresh
            // must not cause another registration on the next startup.
            if (recovering) repository.permissionRecoveryPending = false
            restoreOnNextSnapshot = recovering
        }
        if (!session.valid(token)) return

        _state.update {
            it.copy(
                hasBluetoothPermission = true,
                preferences = repository.getDevices(),
                loading = true
            )
        }

        try {
            registerAudioReceiver()
        } catch (e: Exception) {
            done(Result.failure(e))
            return
        }

        connection.withProfile(
            action = { proxy ->
                if (!session.valid(token)) return@withProfile emptyList<ConnectedDevice>()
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
                            reads[address] = SystemClock.elapsedRealtimeNanos()
                        } catch (e: Exception) {
                            error = codecError(e)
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
            onResult = { if (session.valid(token)) done(it.map { devices -> Snapshot(devices, started, reads, tickets) }) }
        )
    }

    private fun publishDevices(result: Result<Snapshot>) {
        result.onSuccess { snapshot ->
            val devices = snapshot.devices
            for (device in devices) {
                if (!checkPermission()) return
                // Only published refreshes survive coalescing and generation invalidation.
                val read = snapshot.reads[device.address]
                if (read != null && device.codec != null) {
                    restorer.observeUi(
                        device.address, snapshot.started, read, device.codec.type,
                        snapshot.tickets[device.address], presence.adapter.generation(device.address)
                    )
                }
                val saved = repository.getDevice(device.address) ?: continue
                if (!saved.automatic) continue
                if (!device.associated) {
                    observation.set(saved, false)
                    DiagnosticLogger.device(device.address, "Companion association missing: automatic restoration off")
                    displayMessage("Automatic restoration is off. Associate ${device.name} again.")
                } else if (restoreOnNextSnapshot) {
                    restorer.schedule(device.address, this) { refreshChanged() }
                }
            }
            if (!checkPermission()) return
            restoreOnNextSnapshot = false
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
        }.onFailure { error ->
            if (!checkPermission()) return
            val cause = if (error !is BluetoothDisabled && connection.isDisabled()) BluetoothDisabled() else error
            _state.update { it.refreshFailed(cause) }
            showMessage("Bluetooth check failed: ${DiagnosticText.failure(cause)}")
        }
    }

    @SuppressLint("MissingPermission")
    internal fun associate(
        address: String,
        gate: ChooserGate,
        request: Any,
        onChooser: (IntentSender) -> Unit
    ) {
        val permission = session.current() ?: return
        connection.getConnectedDevices { result ->
            if (!session.valid(permission) || !gate.current(request)) return@getConnectedDevices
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
                    onChooser = { sender ->
                        if (session.valid(permission) && gate.claim(request)) {
                            launchedAssociation = address to permission
                            onChooser(sender)
                        }
                    },
                    onError = { if (session.valid(permission) && gate.claim(request)) showMessage(it) }
                )
            }

            result.onFailure {
                showMessage("Association failed: ${DiagnosticText.failure(it)}")
            }
        }
    }

    fun associationResult(success: Boolean) {
        val launched = launchedAssociation
        launchedAssociation = null
        if (!checkPermission()) return
        if (launched != null && session.valid(launched.second)) {
            if (!success) showMessage("Association cancelled")
            else if (runCatching { companion.isAssociated(launched.first) }.getOrDefault(false)) {
                showMessage("Device associated")
            }
        }
        if (success) refreshChanged()
    }

    @SuppressLint("MissingPermission")
    fun applyQuality(
        address: String,
        quality: LdacQuality
    ) {
        val permission = session.current() ?: return
        val token = restorer.beginManual(address)
        manualRequests[address] = token
        _state.update {
            it.copy(loading = true, message = null, pendingQuality = it.pendingQuality + (address to quality))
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

                if (!session.valid(permission)) return@withProfile false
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
                if (!session.valid(permission)) return@withProfile
                if (manualRequests[address] === token) {
                    manualRequests.remove(address)
                    _state.update { it.copy(pendingQuality = it.pendingQuality - address) }
                }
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

                    DiagnosticLogger.device(address, message)
                    displayMessage(message)
                    refreshChanged()
                }

                result.onFailure {
                    showMessage(
                        "Quality change failed: ${DiagnosticText.failure(it)}"
                    )
                }
            }
        )
    }

    fun setAutomatic(
        address: String,
        enabled: Boolean
    ) {
        if (enabled && !checkPermission()) return
        val device = _state.value.devices.firstOrNull { it.address == address }
        val saved = repository.getDevice(address)
        if (enabled && device == null) return
        val previous = saved ?: device?.let {
            DevicePreferences(address, it.name, it.codec?.quality ?: LdacQuality.HIGH)
        } ?: return
        observation.set(previous, enabled) {
            restorer.schedule(address, this) { refreshChanged() }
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
        stopListening()
        removePermissionListener()
        refreshes.dispose()
        restorer.detach(this)
        unregisterAudioReceiver()
        super.onCleared()
    }

    private fun unregisterAudioReceiver() {
        if (receiverRegistered) {
            getApplication<Application>()
                .unregisterReceiver(audioReceiver)

            receiverRegistered = false
        }
    }

    private fun showMessage(message: String) {
        DiagnosticLogger.log(message)
        displayMessage(message)
    }

    // UI messages can contain a friendly device name. Never persist them implicitly.
    private fun displayMessage(message: String) {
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
