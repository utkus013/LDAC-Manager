package com.ldacmanager.android.ui

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.tooling.preview.Preview
import com.ldacmanager.android.bluetooth.CodecInfo
import com.ldacmanager.android.bluetooth.ConnectedDevice
import com.ldacmanager.android.data.DevicePreferences
import com.ldacmanager.android.data.LdacQuality
import com.ldacmanager.android.ui.theme.LDACManagerTheme

private val balanced = CodecInfo("LDAC", 4, 1000000, 8, 4, 2, 1001)
private val buds = ConnectedDevice("sample", "EarFun Air Pro 4i", true, balanced)

@Composable
private fun Sample(dark: Boolean = true, devices: List<ConnectedDevice> = listOf(buds),
                   permission: Boolean = true, dynamic: Boolean = false, black: Boolean = false,
                   loading: Boolean = false, saved: LdacQuality = LdacQuality.BALANCED) {
    LDACManagerTheme(dark, dynamic, black) {
        ManagerScreen(AppState(devices, listOf(DevicePreferences(buds.address, buds.name, saved, true)),
            loading = loading, hasBluetoothPermission = permission), {}, {}, {}, {}, { _, _ -> }, { _, _ -> }, {}, {})
    }
}

@Preview @Composable fun ConnectedDark() = Sample()
@Preview @Composable fun ConnectedLight() = Sample(dark = false)
@Preview @Composable fun Disconnected() = Sample(devices = emptyList())
@Preview @Composable fun OtherCodec() = Sample(devices = listOf(
    buds.copy(codec = CodecInfo("AAC", 1, 0, 1, 1, 2, 0))))
@Preview @Composable fun PermissionRequired() = Sample(devices = emptyList(), permission = false)
@Preview @Composable fun Associate() = Sample(devices = listOf(buds.copy(associated = false, codec = null)))
@Preview(widthDp = 320, heightDp = 640, fontScale = 1.6f)
@Composable fun LargeText() {
    CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 1.6f)) {
        Box(Modifier.widthIn(max = 320.dp)) {
            Sample(saved = LdacQuality.HIGH, devices = listOf(
                buds.copy(name = "Personal Studio Wireless Headphones"),
                ConnectedDevice("second", "Galaxy Buds Pro", true, null)))
        }
    }
}

@Preview @Composable fun PureBlack() = Sample(black = true)
@Preview @Composable fun DynamicMain() = Sample(dynamic = true)
@Preview @Composable fun Refreshing() = Sample(loading = true)

@Composable
private fun SettingsSample(dark: Boolean, dynamic: Boolean = false) {
    LDACManagerTheme(dark, dynamic) {
        SettingsScreen(UiPreferences(dynamicColors = dynamic), AppState(hasBluetoothPermission = true),
            {}, {}, {}, {}, remember { SnackbarHostState() })
    }
}

@Preview @Composable fun SettingsDark() = SettingsSample(true)
@Preview @Composable fun SettingsLight() = SettingsSample(false)
@Preview @Composable fun DynamicSettings() = SettingsSample(true, true)
@Preview @Composable fun SettingsLarge() {
    CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 2f)) {
        SettingsSample(true)
    }
}

private val samples = listOf(
    "[18:31:51] Device 1 · Timing ms BT verified a=1 retry=0 rec=0 writes=1 same=0 profiles=2[2,1] ui=LDAC@454 n=2 op=4 try=455 wait=451 bt=457 ldac=454 req=458-460 v=3504-3506 r2v=3046 end=3507 fast@455 due=3504",
    "[18:31:51] Device 1 · Automatic restoration verified",
    "[18:31:48] Device 1 · Requested 990 / 909 kbps",
    "[18:31:48] Device 1 · Scheduling restoration",
    "[18:31:48] Companion event: CONNECTED",
    "[18:31:47] Companion service started"
)

@Preview @Composable fun DiagnosticSample() {
    LDACManagerTheme(true) { History(samples, null, {}, {}, {}) }
}
@Preview @Composable fun EmptyHistory() {
    LDACManagerTheme(false) { History(emptyList(), null, {}, {}, {}) }
}
@Preview @Composable fun AboutSample() {
    LDACManagerTheme(true) { AboutScreen({}, remember { SnackbarHostState() }) }
}
@Preview @Composable fun PrivacySample() {
    LDACManagerTheme(false) { PrivacyScreen(true, {}, {}, {}, remember { SnackbarHostState() }) }
}
