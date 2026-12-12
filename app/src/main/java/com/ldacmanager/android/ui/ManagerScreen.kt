package com.ldacmanager.android.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ldacmanager.android.bluetooth.ConnectedDevice
import com.ldacmanager.android.data.DevicePreferences
import com.ldacmanager.android.data.LdacQuality

private val cardShape = RoundedCornerShape(27.dp)
private val choiceShape = RoundedCornerShape(23.dp)
private val sectionGap = 22.dp
private val gutter = 18.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManagerScreen(
    state: AppState,
    onPermission: () -> Unit,
    onSettings: () -> Unit,
    onRefresh: () -> Unit,
    onAssociate: (String) -> Unit,
    onQuality: (String, LdacQuality) -> Unit,
    onAutomatic: (String, Boolean) -> Unit,
    onOpenSettings: () -> Unit,
    onDismissMessage: () -> Unit
) {
    val host = remember { SnackbarHostState() }
    LaunchedEffect(state.message) {
        state.message?.let {
            host.showSnackbar(it, withDismissAction = true)
            onDismissMessage()
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(host) }
    ) { padding ->
        val pull = rememberPullToRefreshState()
        BoxWithConstraints(Modifier.fillMaxSize().padding(padding)
            .pullToRefresh(isRefreshing = state.refreshing, state = pull,
                enabled = state.hasBluetoothPermission && state.pendingQuality.isEmpty(),
                onRefresh = onRefresh), contentAlignment = Alignment.TopCenter) {
            val viewport = maxHeight
            Column(
                Modifier.widthIn(max = 560.dp).fillMaxWidth()
                    .verticalScroll(rememberScrollState()).heightIn(min = viewport)
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Header(onOpenSettings)
                Box(Modifier.fillMaxWidth().height(30.dp), contentAlignment = Alignment.Center) {
                    if (state.pendingQuality.isNotEmpty()) {
                        LinearProgressIndicator(Modifier.fillMaxWidth().height(2.dp))
                    }
                }
                when (state.mode) {
                    ScreenMode.DEVICES -> state.devices.forEachIndexed { index, device ->
                        if (index > 0) Spacer(Modifier.height(32.dp))
                        key(device.address) {
                            DeviceSection(
                                device, state.preferences.firstOrNull { it.address == device.address },
                                state.pendingQuality[device.address], state.loading,
                                { onAssociate(device.address) }, { onQuality(device.address, it) },
                                { onAutomatic(device.address, it) }
                            )
                        }
                    }
                    else -> Box(
                        Modifier.fillMaxWidth().heightIn(min = (viewport - 136.dp).coerceAtLeast(0.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (state.mode == ScreenMode.LOADING) {
                            Text("Refreshing connected devices…", style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else EmptyState(state.mode == ScreenMode.PERMISSION, onPermission, onSettings)
                    }
                }
            }
            PullToRefreshDefaults.Indicator(
                state = pull, isRefreshing = state.refreshing, modifier = Modifier.align(Alignment.TopCenter).padding(top = 54.dp),
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun Header(openSettings: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = gutter, end = 3.dp, top = 12.dp, bottom = 3.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { Wordmark() }
        IconButton(openSettings, Modifier.size(48.dp).semantics { contentDescription = "Settings" }) {
            Gear()
        }
    }
}

@Composable
private fun EmptyState(permission: Boolean, grant: () -> Unit, settings: () -> Unit) {
    Column(Modifier.padding(horizontal = gutter, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        DeviceDrawing(null, Modifier.width(if (permission) 132.dp else 188.dp))
        Spacer(Modifier.height(24.dp))
        Text(if (permission) "Bluetooth access required" else "No audio device connected",
            Modifier.widthIn(max = 260.dp).semantics { heading() },
            textAlign = TextAlign.Center, style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(12.dp))
        Text(if (permission) "Allow Nearby devices access to manage Bluetooth audio. Automatic restoration is paused until access is restored."
            else "Connect an LDAC-compatible audio device to manage audio quality.",
            Modifier.widthIn(max = 280.dp), textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (permission) {
            Spacer(Modifier.height(22.dp))
            Button(grant, Modifier.heightIn(min = 48.dp)) { Text("Grant permission") }
            Text("If no permission prompt appears, open app settings and allow Nearby devices access.",
                Modifier.padding(top = 16.dp).widthIn(max = 280.dp),
                textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton(settings, Modifier.heightIn(min = 48.dp)) { Text("Open app settings") }
        }
    }
}

@Composable
internal fun Panel(content: @Composable ColumnScope.() -> Unit) {
    Surface(Modifier.fillMaxWidth(), shape = cardShape, color = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface) {
        Column(content = content)
    }
}

@Composable
private fun DeviceSection(
    device: ConnectedDevice, preference: DevicePreferences?, pending: LdacQuality?, loading: Boolean,
    associate: () -> Unit, choose: (LdacQuality) -> Unit, automatic: (Boolean) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Panel {
        Overview(device)
        if (device.mode != DeviceMode.LDAC) {
            HorizontalDivider(Modifier.padding(horizontal = gutter))
            Column(Modifier.padding(gutter), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(when (device.mode) {
                    DeviceMode.ASSOCIATE -> "Associate this device to let LDAC Manager read its codec and manage audio quality."
                    DeviceMode.OTHER_CODEC -> "Enable LDAC in your Bluetooth settings to manage its quality preference."
                    else -> device.error?.takeIf { it.isNotBlank() } ?: "Codec information unavailable. Try Refresh in the settings menu."
                }, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                if (device.mode == DeviceMode.ASSOCIATE) {
                    Button(associate, Modifier.heightIn(min = 48.dp)) { Text("Associate device") }
                }
            }
        }
    }
    if (device.mode != DeviceMode.LDAC) {
        if (device.canDisableOnly(preference?.automatic == true)) {
            Spacer(Modifier.height(sectionGap))
            RestorationCard(true, !loading, false, change = { if (!it) automatic(false) },
                subtitle = "Restoration requires active LDAC.")
        }
        return
    }
    val current = device.codec?.quality
    val note = qualityNote(current, preference?.quality, pending)
    Text("AUDIO QUALITY", Modifier.padding(start = gutter, top = sectionGap, bottom = 10.dp)
        .semantics { heading() }, style = MaterialTheme.typography.labelMedium, letterSpacing = .6.sp)
    Panel {
        Column(Modifier.selectableGroup().padding(2.dp)) {
            LdacQuality.entries.forEachIndexed { i, quality ->
                if (i > 0 && quality != current && LdacQuality.entries[i - 1] != current)
                    HorizontalDivider(Modifier.padding(horizontal = 20.dp), thickness = .5.dp)
                Choice(quality, quality == current, !loading) { choose(quality) }
            }
        }
    }
    note?.let {
        Text(it, Modifier.padding(horizontal = gutter).padding(top = 10.dp).semantics {
            liveRegion = LiveRegionMode.Polite
        }, style = MaterialTheme.typography.bodyMedium)
    }
    Spacer(Modifier.height(sectionGap))
    RestorationCard(preference?.automatic == true, !loading, note == null && current != null && preference?.quality == current, automatic)
}

@Composable
private fun Overview(device: ConnectedDevice) {
    val colors = MaterialTheme.colorScheme
    val artwork = remember(device.name) { artworkFor(device.name) }
    val fontScale = LocalDensity.current.fontScale
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 16.dp)) {
        val stack = maxWidth < 288.dp || fontScale > 1.4f
        val info: @Composable () -> Unit = {
            Text(device.name, Modifier.semantics { heading() }, textAlign = if (stack) TextAlign.Center else TextAlign.Start,
                style = MaterialTheme.typography.titleMedium,
                fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).background(colors.tertiary, CircleShape))
                Spacer(Modifier.width(7.dp))
                Text("Connected", style = MaterialTheme.typography.bodyMedium)
            }
            device.codec?.let { codec ->
                Spacer(Modifier.height(20.dp))
                Text(codec.name, Modifier.background(colors.onSurface, RoundedCornerShape(4.dp))
                    .padding(horizontal = 7.dp, vertical = 1.dp), color = colors.surface,
                    style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                if (codec.specs.isNotEmpty()) Text(codec.specs, Modifier.padding(top = 7.dp),
                    style = MaterialTheme.typography.bodyMedium, letterSpacing = 0.sp)
            }
        }
        if (stack) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                DeviceDrawing(artwork, Modifier.width(112.dp))
                Spacer(Modifier.height(10.dp))
                info()
            }
        } else {
            val artWidth = (maxWidth * .37f).coerceAtMost(144.dp)
            Row(Modifier.fillMaxWidth().heightIn(min = 136.dp), verticalAlignment = Alignment.CenterVertically) {
                DeviceDrawing(artwork, Modifier.width(artWidth))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) { info() }
            }
        }
    }
}

@Composable
private fun Choice(quality: LdacQuality, selected: Boolean, enabled: Boolean, choose: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val background = if (selected) colors.secondaryContainer else colors.surfaceContainer
    val ink = if (selected) colors.onSecondaryContainer else colors.onSurface
    Row(Modifier.fillMaxWidth().clip(choiceShape).background(background)
        .selectable(selected, enabled = enabled, role = Role.RadioButton, onClick = choose)
        .heightIn(min = 68.dp).padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically) {
        QualitySymbol(quality, ink)
        Spacer(Modifier.width(20.dp))
        Column(Modifier.weight(1f)) {
            Text(quality.label, color = ink, style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Medium, lineHeight = 21.sp)
            Text(quality.subtitle, color = if (selected) ink else colors.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium, letterSpacing = 0.sp)
        }
        Spacer(Modifier.width(8.dp))
        RadioButton(selected = selected, onClick = null, enabled = enabled,
            colors = RadioButtonDefaults.colors(ink, ink, ink, ink))
    }
}

@Composable
private fun RestorationCard(
    checked: Boolean, enabled: Boolean, matches: Boolean, change: (Boolean) -> Unit,
    subtitle: String = "Restore quality on connection"
) {
    val colors = MaterialTheme.colorScheme
    Panel {
        Row(Modifier.fillMaxWidth().toggleable(checked, enabled = enabled, role = Role.Switch,
            onValueChange = change).padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Automatic restoration", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, letterSpacing = 0.sp,
                    color = colors.onSurfaceVariant)
            }
            Spacer(Modifier.width(8.dp))
            PreferenceSwitch(checked, enabled)
        }
        if (!checked || matches) {
            Row(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 17.dp, top = 3.dp),
                verticalAlignment = Alignment.CenterVertically) {
                if (checked) {
                    val success = colors.tertiary
                    Canvas(Modifier.size(19.dp)) {
                        val u = size.width / 20
                        drawCircle(success, 9*u, style = Stroke(1.5f*u))
                        drawLine(success, Offset(6*u,10*u), Offset(9*u,13*u), 1.6f*u, StrokeCap.Round)
                        drawLine(success, Offset(9*u,13*u), Offset(14*u,7*u), 1.6f*u, StrokeCap.Round)
                    }
                    Spacer(Modifier.width(10.dp))
                }
                Text(if (checked) "Quality matches preference" else "Automatic restoration disabled",
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (checked) colors.onSurface else colors.onSurfaceVariant)
            }
        }
    }
}
