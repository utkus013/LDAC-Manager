package com.ldacmanager.android.ui

import com.ldacmanager.android.bluetooth.CodecInfo
import com.ldacmanager.android.bluetooth.ConnectedDevice
import com.ldacmanager.android.data.LdacQuality
import org.junit.Assert.*
import org.junit.Test

class DevicePresentationTest {
    private val ldac = CodecInfo("LDAC", 4, 1000000, 8, 4, 2, 1001)
    private val device = ConnectedDevice("sample", "Headphones", true, ldac)

    @Test fun earfunNameIsCaseInsensitiveAndTrimmed() {
        listOf("EarFun Air Pro 4i", "  EARFUN air pro 4I ", "EarFun-Air-Pro-4i").forEach {
            assertEquals(Artwork.EARFUN_4I, artworkFor(it))
        }
    }

    @Test fun similarModelsDoNotReceiveDedicatedArt() {
        listOf("EarFun Air Pro 4", "EarFun Air Pro 4i Plus", "EarFun Air Pro 4ii", "Air Pro 4i").forEach {
            assertNotEquals(Artwork.EARFUN_4I, artworkFor(it))
        }
    }

    @Test fun fallbackBudsAndAudio() {
        assertEquals(Artwork.BUDS, artworkFor("Galaxy Buds Pro"))
        assertEquals(Artwork.BUDS, artworkFor("My Earbuds"))
        assertEquals(Artwork.AUDIO, artworkFor("Living room speaker"))
        assertEquals(Artwork.AUDIO, artworkFor(""))
    }

    @Test fun labelsUseConfiguredModeAndNominalRates() {
        assertEquals(listOf("High quality", "Balanced", "Connection priority", "Adaptive"),
            LdacQuality.entries.map { it.label })
        assertEquals(listOf("990 / 909 kbps", "660 / 606 kbps", "330 / 303 kbps", "Best effort"),
            LdacQuality.entries.map { it.subtitle })
        assertEquals(LdacQuality.BALANCED, ldac.quality)
    }

    @Test fun specsExcludeUnknownFields() {
        assertEquals("96 kHz · 32-bit · Stereo", ldac.specs)
        assertEquals("96 kHz · Mono", ldac.copy(bitsPerSample = 0, channelMode = 1).specs)
        assertEquals("", ldac.copy(sampleRate = 0, bitsPerSample = 0, channelMode = 0).specs)
    }

    @Test fun currentQualityWinsOverSaved() {
        assertEquals("Saved: High quality · Configured: Balanced",
            qualityNote(ldac.quality, LdacQuality.HIGH, null))
    }

    @Test fun noMismatchForMatchingOrMissingPreference() {
        assertNull(qualityNote(ldac.quality, LdacQuality.BALANCED, null))
        assertNull(qualityNote(ldac.quality, null, null))
    }

    @Test fun pendingDoesNotImplySuccess() {
        assertEquals("Applying Adaptive…", qualityNote(ldac.quality, LdacQuality.HIGH, LdacQuality.ADAPTIVE))
    }

    @Test fun missingConfigurationIsExplicit() {
        assertEquals(DeviceMode.UNAVAILABLE, device.copy(codec = null).mode)
        assertEquals("Configured quality unavailable · Saved: Balanced",
            qualityNote(null, LdacQuality.BALANCED, null))
    }

    @Test fun onlyLdacHasControls() {
        assertEquals(DeviceMode.LDAC, device.mode)
        for (type in listOf(0,1,2,3,99)) {
            assertEquals(DeviceMode.OTHER_CODEC, device.copy(codec = ldac.copy(type = type)).mode)
        }
    }

    @Test fun associationRequiredBeforeCodecControls() {
        assertEquals(DeviceMode.ASSOCIATE, device.copy(associated = false).mode)
    }

    @Test fun permissionTakesPriorityOverStaleContent() {
        assertEquals(ScreenMode.PERMISSION, AppState(devices = listOf(device), loading = true).mode)
    }

    @Test fun initialLoadingIsDistinctFromDisconnected() {
        val state = AppState(hasBluetoothPermission = true)
        assertEquals(ScreenMode.EMPTY, state.mode)
        assertEquals(ScreenMode.LOADING, state.copy(loading = true).mode)
    }

    @Test fun refreshKeepsMultipleDevices() {
        val state = AppState(devices = listOf(device, device.copy(address = "other", codec = null)),
            loading = true, hasBluetoothPermission = true)
        assertEquals(ScreenMode.DEVICES, state.mode)
        assertEquals(listOf(DeviceMode.LDAC, DeviceMode.UNAVAILABLE), state.devices.map { it.mode })
    }
}
