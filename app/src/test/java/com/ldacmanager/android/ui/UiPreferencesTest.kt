package com.ldacmanager.android.ui

import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color
import com.ldacmanager.android.data.LdacQuality
import com.ldacmanager.android.ui.theme.resolveScheme
import org.junit.Assert.*
import org.junit.Test

class UiPreferencesTest {
    @Test fun newInstall() {
        assertEquals(UiPreferences(ThemeMode.SYSTEM, false, false, true),
            UiPreferences.decode(emptyMap<String, Any>()))
    }

    @Test fun deviceSettingsDoNotSeedAppearance() {
        val device = mapOf("automatic" to true, "quality" to 1001)
        assertEquals(UiPreferences(), UiPreferences.decode(device))
        assertTrue(device.keys.intersect(UiPreferences().values().keys).isEmpty())
    }

    @Test fun allModesRoundTrip() {
        for (mode in ThemeMode.entries) {
            val settings = UiPreferences(mode, dynamicColors = true, pureBlack = true, haptics = false)
            assertEquals(settings, UiPreferences.decode(settings.values()))
        }
    }

    @Test fun invalidTypesFallBackIndependently() {
        val values = mapOf("theme" to "invalid", "dynamic" to "true", "black" to true, "haptics" to 1)
        assertEquals(UiPreferences(pureBlack = true), UiPreferences.decode(values))
    }

    @Test fun missingSettingsKeepDefaults() {
        assertEquals(UiPreferences(haptics = false), UiPreferences.decode(mapOf("haptics" to false)))
    }

    @Test fun systemFollowsBothAppearances() {
        assertFalse(UiPreferences().dark(false))
        assertTrue(UiPreferences().dark(true))
    }

    @Test fun overridesSystem() {
        assertFalse(UiPreferences(ThemeMode.LIGHT).dark(true))
        assertTrue(UiPreferences(ThemeMode.DARK).dark(false))
    }

    @Test fun disabledDynamicNeverQueriesPalette() {
        var reads = 0
        val scheme = resolveScheme(true, false, false) { reads++; darkColorScheme() }
        assertEquals(0, reads)
        assertEquals(Color(0xff0c0c0d), scheme.background)
    }

    @Test fun invalidDynamicPaletteFallsBack() {
        val scheme = resolveScheme(false, true, false) { error("no palette") }
        assertEquals(Color(0xfff5f5f5), scheme.background)
    }

    @Test fun lightKeepsBlackPreferenceDormant() {
        val settings = UiPreferences(ThemeMode.LIGHT, pureBlack = true)
        val scheme = resolveScheme(settings.dark(true), false, settings.pureBlack) { error("unused") }
        assertEquals(Color(0xfff5f5f5), scheme.background)
        assertTrue(UiPreferences.decode(settings.values()).pureBlack)
    }

    @Test fun blackAndDynamicKeepCardsAndSuccess() {
        val source = darkColorScheme(primary = Color.Cyan)
        val scheme = resolveScheme(true, true, true) { source }
        assertEquals(Color.Black, scheme.background)
        assertEquals(Color.Black, scheme.surface)
        assertEquals(Color.Cyan, scheme.primary)
        assertEquals(source.surfaceContainer, scheme.surfaceContainer)
        assertNotEquals(Color.Black, scheme.surfaceContainer)
        assertEquals(Color(0xff8bd5aa), scheme.tertiary)
    }

    @Test fun settingsDestinationsReturnThroughSettings() {
        for (page in listOf(Page.ABOUT, Page.PRIVACY, Page.DIAGNOSTICS)) {
            assertEquals(Page.SETTINGS, page.parent)
            assertEquals(Page.MAIN, page.parent.parent)
        }
    }

    @Test fun feedbackRequiresUserChangeAndPreference() {
        assertFalse(feedbackEnabled(false, true))
        assertFalse(feedbackEnabled(true, false))
        assertTrue(feedbackEnabled(true, true))
    }

    @Test fun refreshIsPermissionAndBusyGated() {
        var count = 0
        val allowed = AppState(hasBluetoothPermission = true)
        assertFalse(AppState().requestRefresh { count++ })
        assertFalse(allowed.copy(loading = true).requestRefresh { count++ })
        assertTrue(allowed.requestRefresh { count++ })
        assertEquals(1, count)
    }

    @Test fun refreshLifecycleStopsOnErrorOrRevocation() {
        val busy = AppState(loading = true, hasBluetoothPermission = true)
        assertTrue(busy.refreshing)
        assertFalse(busy.copy(loading = false).refreshing)
        assertFalse(busy.copy(loading = false, message = "Bluetooth unavailable").refreshing)
        assertFalse(busy.copy(hasBluetoothPermission = false).refreshing)
        assertFalse(busy.copy(pendingQuality = mapOf("sample" to LdacQuality.HIGH)).refreshing)
    }

    @Test fun repeatedManualRefreshCoalescesWithoutFollowup() {
        var requests = 0
        lateinit var finish: (Result<Unit>) -> Unit
        val refresh = RefreshCoordinator<Unit>({ requests++; finish = it }, {})
        val state = AppState(hasBluetoothPermission = true)
        repeat(3) { state.requestRefresh { refresh.request() } }
        assertEquals(1, requests)
        finish(Result.failure(IllegalStateException()))
        assertFalse(refresh.running)
        assertEquals(1, requests)
    }
}
