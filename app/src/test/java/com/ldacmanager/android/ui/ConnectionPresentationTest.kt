package com.ldacmanager.android.ui

import com.ldacmanager.android.bluetooth.*
import org.junit.Assert.*
import org.junit.Test

class ConnectionPresentationTest {
    private val a = ConnectedDevice("A", "First", true)
    private val b = ConnectedDevice("B", "Second", true)
    private var state = AppState(devices = listOf(a, b), hasBluetoothPermission = true)
    private lateinit var finish: (Result<List<ConnectedDevice>>) -> Unit
    private val refresh = RefreshCoordinator<List<ConnectedDevice>>({ finish = it }) { result ->
        result.onSuccess { state = state.copy(devices = it) }
            .onFailure { state = state.refreshFailed(it).copy(message = "Bluetooth check failed", loading = false) }
    }

    @Test fun disabledAdapterClearsCards() {
        refresh.request()
        finish(Result.failure(BluetoothDisabled()))
        assertEquals(ScreenMode.EMPTY, state.mode)
    }

    @Test fun disconnectRejectsOldSnapshotEvenIfFollowUpTimesOut() {
        refresh.request()
        state = state.disconnected("A")
        refresh.request(changed = true)
        finish(Result.success(listOf(a, b)))
        finish(Result.failure(ProfileTimeout()))
        assertEquals(listOf(b), state.devices)
    }

    @Test fun temporaryAcquisitionFailureRetainsCards() {
        refresh.request()
        finish(Result.failure(ProfileUnavailable("temporary")))
        assertEquals(listOf(a, b), state.devices)
        assertFalse(refresh.running)
    }

    @Test fun codecErrorsNeverEchoFrameworkDetails() {
        val secret = "AA:BB:CC:DD:EE:FF java.lang.Method.getCodecStatus()\n at private.path"
        val errors = listOf(SecurityException(secret), CodecUnavailable(secret),
            java.lang.reflect.InvocationTargetException(NoSuchMethodException(secret)),
            IllegalStateException("Device association required"), CodecUnavailable(secret, "AAC"),
            IllegalArgumentException(secret))
        val descriptions = errors.map(::codecError)
        assertEquals(6, descriptions.distinct().size)
        assertTrue(descriptions.none { "AA:" in it || "java." in it || "private.path" in it })
        assertTrue(descriptions[2].contains("Android implementation"))
    }

    @Test fun inactiveAndUnavailableOfferOffOnlyForExistingAutomation() {
        val aac = a.copy(codec = CodecInfo("AAC", 1, 0, 0, 0, 0, 0))
        assertTrue(aac.canDisableOnly(true))
        assertTrue(a.canDisableOnly(true))
        assertFalse(aac.canDisableOnly(false))
        assertFalse(a.copy(associated = false).canDisableOnly(true))
        assertFalse(aac.copy(codec = aac.codec!!.copy(type = 4)).canDisableOnly(true))
    }

}
