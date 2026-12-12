package com.ldacmanager.android.util

import com.ldacmanager.android.bluetooth.ProfileUnavailable
import org.junit.Assert.*
import org.junit.Test

class DiagnosticTextTest {
    @Test fun hidesCommonHardwareFormats() {
        for (id in listOf("AB:CD:EF:12:34:56", "ab:cd:ef:12:34:56", "ab-cd-ef-12-34-56",
            "aabb.ccdd.eeff", "AABBCCDDEEFF", "01234567-89ab-cdef-0123-456789abcdef")) {
            assertFalse(DiagnosticText.sanitize("Bluetooth $id connected").contains(id))
        }
    }

    @Test fun associationAndHardwareIdsAreRemoved() {
        for (prefix in listOf("associationId=", "Association ID: ", "association #",
            "association_id=", "serialNumber=", "deviceId=", "hardware id: ")) {
            assertFalse(DiagnosticText.sanitize(prefix + "93821").contains("93821"))
        }
    }

    @Test fun failuresDiscardArbitraryExceptionTextAndPaths() {
        val details = "EarFun serial=SECRET /data/user/0/private AA:BB:CC:DD:EE:FF"
        assertEquals("Bluetooth profile acquisition failed", DiagnosticText.failure(ProfileUnavailable(details)))
        assertEquals("Permission or access denied", DiagnosticText.failure(SecurityException(details)))
        assertFalse(DiagnosticText.sanitize("IOException: $details\n at example.Main(file:3)").contains("SECRET"))
        assertFalse(DiagnosticText.failure(IllegalStateException(details)).contains("EarFun"))
    }

    @Test fun preservesCodecTimingAndCallbackContext() {
        for (text in listOf("Restoration attempt 4: LDAC inactive (AAC)", "Requested 990 / 909 kbps",
            "Companion association: appeared", "Companion event: CONNECTED",
            "Verified LDAC after 1500 ms", "Automatic restoration verified after recovery")) {
            assertEquals(text, DiagnosticText.sanitize(text))
        }
    }
}
