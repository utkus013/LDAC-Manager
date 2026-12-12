package com.ldacmanager.android.ui

import androidx.compose.foundation.clickable
import androidx.compose.ui.graphics.graphicsLayer
import com.ldacmanager.android.LocalBackProgress
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun PageHeader(title: String, back: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically) {
        IconButton(back, Modifier.size(48.dp).semantics { contentDescription = "Back" }) {
            val progress = LocalBackProgress.current
            Box(Modifier.graphicsLayer { translationX = -8.dp.toPx() * progress.value }) {
                LineIcon(Symbol.BACK)
            }
        }
        Spacer(Modifier.width(12.dp))
        DotHeading(title, listOf(title.uppercase()))
    }
}

@Composable
private fun PageBody(title: String, back: () -> Unit, host: SnackbarHostState,
                     content: @Composable ColumnScope.() -> Unit) {
    Scaffold(contentWindowInsets = WindowInsets.safeDrawing, snackbarHost = { SnackbarHost(host) }) { pad ->
        Box(Modifier.padding(pad).fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 560.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
                PageHeader(title, back)
                content()
            }
        }
    }
}

@Composable
private fun Section(title: String, body: @Composable ColumnScope.() -> Unit) {
    Text(title.uppercase(), Modifier.padding(start = 16.dp, top = 17.dp, bottom = 9.dp)
        .semantics { heading() }, style = MaterialTheme.typography.labelMedium, letterSpacing = .6.sp)
    Panel(body)
}

@Composable
private fun Setting(
    symbol: Symbol, label: String, summary: String, checked: Boolean? = null,
    divider: Boolean = false, enabled: Boolean = true, action: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    if (divider) HorizontalDivider(Modifier.padding(horizontal = 19.dp), thickness = .5.dp)
    val interaction = if (checked == null)
        Modifier.clickable(enabled = enabled, role = Role.Button, onClick = action)
    else Modifier.toggleable(checked, role = Role.Switch, enabled = enabled) { action() }
    val ink = if (enabled) colors.onSurface else colors.onSurfaceVariant
    Row(Modifier.fillMaxWidth().then(interaction).heightIn(min = 66.dp)
        .padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        LineIcon(symbol, ink)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium,
                color = ink, lineHeight = 21.sp)
            Text(summary, style = MaterialTheme.typography.bodyMedium, letterSpacing = 0.sp,
                color = colors.onSurfaceVariant)
        }
        Spacer(Modifier.width(8.dp))
        if (checked != null) PreferenceSwitch(checked, enabled) else LineIcon(Symbol.NEXT, ink)
    }
}

@Composable
internal fun PreferenceSwitch(checked: Boolean, enabled: Boolean) {
    val colors = MaterialTheme.colorScheme
    Switch(checked, onCheckedChange = null, enabled = enabled, colors = SwitchDefaults.colors(
        checkedTrackColor = colors.primary, checkedThumbColor = colors.onPrimary,
        uncheckedTrackColor = colors.surfaceContainerHigh, uncheckedThumbColor = colors.outline,
        uncheckedBorderColor = colors.outline,
        disabledCheckedTrackColor = colors.onSurfaceVariant,
        disabledCheckedThumbColor = colors.surface))
}

@Composable
internal fun SettingsScreen(
    settings: UiPreferences, state: AppState, update: (UiPreferences) -> Unit,
    navigate: (Page) -> Unit, refresh: () -> Unit, back: () -> Unit, host: SnackbarHostState
) {
    var selecting by rememberSaveable { mutableStateOf(false) }
    PageBody("Settings", back, host) {
        Section("Appearance") {
            Setting(Symbol.PALETTE, "Theme", settings.theme.label) { selecting = true }
            Setting(Symbol.DYNAMIC, "Dynamic colors", "Use system color palette", settings.dynamicColors,
                divider = true) { update(settings.copy(dynamicColors = !settings.dynamicColors)) }
            Setting(Symbol.BLACK, "Pure black dark theme", "Use true black background in dark mode.",
                settings.pureBlack, divider = true) { update(settings.copy(pureBlack = !settings.pureBlack)) }
        }
        Section("Interaction") {
            Setting(Symbol.HAPTIC, "Haptic feedback", "Vibrate for key actions", settings.haptics) {
                update(settings.copy(haptics = !settings.haptics))
            }
        }
        Section("Diagnostics") {
            Setting(Symbol.REFRESH, "Refresh devices", when {
                !state.hasBluetoothPermission -> "Nearby devices access required"
                state.refreshing -> "Refreshing connected devices…"
                else -> "Refresh connected audio devices"
            }, enabled = state.hasBluetoothPermission && !state.loading, action = refresh)
            if (state.refreshing) LinearProgressIndicator(Modifier.fillMaxWidth().height(2.dp))
            Setting(Symbol.LOGS, "Diagnostic history", "View and manage logs", divider = true) {
                navigate(Page.DIAGNOSTICS)
            }
        }
        Section("About") {
            Setting(Symbol.INFO, "About", VERSION_LABEL) { navigate(Page.ABOUT) }
            Setting(Symbol.PRIVACY, "Permissions & privacy", "App permissions and data usage", divider = true) {
                navigate(Page.PRIVACY)
            }
        }
    }
    if (selecting) ThemeDialog(settings.theme, { selecting = false }) {
        selecting = false
        if (it != settings.theme) update(settings.copy(theme = it))
    }
}

@Composable
internal fun ThemeDialog(current: ThemeMode, dismiss: () -> Unit, choose: (ThemeMode) -> Unit) {
    // Keep the list and Cancel together without the dialog's message-to-action gap.
    AlertDialog(onDismissRequest = dismiss, title = { Text("Theme") }, confirmButton = {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End) {
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).selectableGroup()) {
                ThemeMode.entries.forEach { mode ->
                    Row(Modifier.fillMaxWidth().selectable(mode == current, role = Role.RadioButton) {
                        choose(mode)
                    }.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(mode == current, onClick = null)
                        Spacer(Modifier.width(14.dp))
                        Text(mode.label, style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
            TextButton(dismiss) { Text("Cancel") }
        }
    })
}

@Composable
private fun Paragraph(text: String) {
    Text(text, Modifier.padding(horizontal = 18.dp, vertical = 16.dp),
        style = MaterialTheme.typography.bodyLarge, letterSpacing = 0.sp)
}

@Composable
internal fun AboutScreen(back: () -> Unit, host: SnackbarHostState) {
    PageBody("About", back, host) {
        Spacer(Modifier.height(22.dp))
        Panel {
            Wordmark(Modifier.padding(start = 18.dp, top = 22.dp))
            Text(VERSION_LABEL, Modifier.padding(start = 18.dp, top = 14.dp),
                style = MaterialTheme.typography.titleMedium)
            Paragraph("LDAC Manager restores your preferred LDAC audio quality when a compatible Bluetooth audio device connects.")
        }
        Section("Android 12 and newer") {
            Paragraph("LDAC Manager sets the configured quality preference. Android and your audio device control the actual transmission bitrate and connection stability.")
            HorizontalDivider(Modifier.padding(horizontal = 18.dp))
            Paragraph("Behavior may vary with the Android version, device manufacturer and Bluetooth audio hardware.")
        }
        Text("LDAC is a trademark of Sony Corporation. LDAC Manager is an independent app and is not affiliated with Sony or EarFun.",
            Modifier.padding(18.dp), style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun PrivacyScreen(
    granted: Boolean, grant: () -> Unit, appSettings: () -> Unit, back: () -> Unit, host: SnackbarHostState
) {
    PageBody("Privacy", back, host) {
        Section("Permissions & privacy") {
            Text(if (granted) "Nearby devices access granted" else "Nearby devices access required",
                Modifier.padding(start = 18.dp, end = 18.dp, top = 18.dp),
                color = if (granted) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.titleMedium)
            Paragraph("Bluetooth access lets the app identify connected audio devices, read available codec information and request your preferred LDAC quality.")
            if (!granted) Button(grant, Modifier.padding(horizontal = 18.dp).heightIn(min = 48.dp)) {
                Text("Grant permission")
            }
            TextButton(appSettings, Modifier.padding(start = 8.dp, bottom = 8.dp).heightIn(min = 48.dp)) {
                Text("Open app settings")
            }
        }
        Section("Companion association") {
            Paragraph("Pairing connects your device to Android. A separate companion association authorizes access to device information and helps Android notify the app about connections.")
        }
        Section("Background restoration") {
            Paragraph("Automatic restoration responds to connection events. The app does not continuously scan or poll Bluetooth devices. Manufacturer background restrictions may affect restoration.")
        }
        Section("Local data") {
            Paragraph("Your saved devices, quality and restoration preferences, appearance and interaction settings, and sanitized diagnostic history are stored locally. Clear the history from Diagnostics.")
            HorizontalDivider(Modifier.padding(horizontal = 18.dp))
            Paragraph("Android backup rules exclude these preferences and diagnostics from cloud backup and device transfer. Manufacturer implementations can vary.")
        }
        Section("Network access") {
            Paragraph("LDAC Manager does not request Internet permission or send diagnostic history or preferences to an external service.")
        }
    }
}
