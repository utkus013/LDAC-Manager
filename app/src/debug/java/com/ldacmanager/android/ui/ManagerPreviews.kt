package com.ldacmanager.android.ui

import android.view.WindowInsetsController
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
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
                   permission: Boolean = true, saved: LdacQuality = LdacQuality.BALANCED) {
    // PreviewActivity may be showing the opposite appearance to the emulator.
    val view = LocalView.current
    SideEffect {
        val bars = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
            WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
        view.windowInsetsController?.setSystemBarsAppearance(if (dark) 0 else bars, bars)
    }
    LDACManagerTheme(dark) {
        ManagerScreen(AppState(devices, listOf(DevicePreferences(buds.address, buds.name, saved, true)),
            hasBluetoothPermission = permission), {}, {}, {}, {}, { _, _ -> }, { _, _ -> }, {}, {})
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
