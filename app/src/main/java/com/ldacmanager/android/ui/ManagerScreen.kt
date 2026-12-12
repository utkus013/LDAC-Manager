package com.ldacmanager.android.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ldacmanager.android.bluetooth.ConnectedDevice
import com.ldacmanager.android.data.LdacQuality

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
    onDiagnostics: () -> Unit,
    onDismissMessage: () -> Unit
) {
    val snackbarHostState = remember {
        SnackbarHostState()
    }

    LaunchedEffect(state.message) {
        state.message?.let {
            snackbarHostState.showSnackbar(it)
            onDismissMessage()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("LDAC Manager") },
                actions = {
                    TextButton(onClick = onDiagnostics) {
                        Text("Logs")
                    }
                    TextButton(onClick = onRefresh) {
                        Text("Refresh")
                    }
                }
            )
        },
        snackbarHost = {
            SnackbarHost(snackbarHostState)
        }
    ) { padding ->

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {

            if (state.loading) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (!state.hasBluetoothPermission) {

                Text(
                    "Bluetooth access required",
                    style = MaterialTheme.typography.titleLarge
                )

                Text(
                    "Allow Nearby Devices access to manage " +
                            "your Bluetooth audio devices. Automatic restoration is paused " +
                            "without access. If no prompt appears, open Settings and allow Nearby devices under Permissions."
                )

                Button(onClick = onPermission) {
                    Text("Grant permission")
                }
                TextButton(onClick = onSettings) { Text("Open app settings") }

            } else if (state.devices.isEmpty()) {

                Text(
                    "No connected audio devices",
                    style = MaterialTheme.typography.titleLarge
                )

                Text(
                    "Connect your Bluetooth earbuds " +
                            "or headphones and refresh."
                )

            } else {

                state.devices.forEach { device ->

                    DeviceCard(
                        device = device,
                        loading = state.loading,
                        automatic = state.preferences.firstOrNull {
                            it.address == device.address
                        }?.automatic ?: false,
                        onAssociate = {
                            onAssociate(device.address)
                        },
                        onQuality = { quality ->
                            onQuality(device.address, quality)
                        },
                        onAutomatic = { enabled ->
                            onAutomatic(device.address, enabled)
                        }
                    )

                }
            }

            Text(
                "LDAC Manager · v0.9.3-B",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun DeviceCard(
    device: ConnectedDevice,
    loading: Boolean,
    automatic: Boolean,
    onAssociate: () -> Unit,
    onQuality: (LdacQuality) -> Unit,
    onAutomatic: (Boolean) -> Unit
) {
    ElevatedCard(
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {

            Text(
                device.name,
                style = MaterialTheme.typography.headlineSmall
            )

            Text(
                if (device.associated) {
                    "Connected · Associated"
                } else {
                    "Connected · Association required"
                },
                color = MaterialTheme.colorScheme.primary
            )

            if (!device.associated) {

                Text(
                    "Associate this device to enable codec control."
                )

                Button(onClick = onAssociate) {
                    Text("Associate device")
                }

            } else {

                val codec = device.codec

                if (codec == null) {
                    Text(
                        device.error ?: "Codec information unavailable"
                    )
                } else {

                    HorizontalDivider()

                    Text(
                        "Active codec",
                        style = MaterialTheme.typography.labelLarge
                    )

                    Text(
                        codec.name,
                        style = MaterialTheme.typography.displaySmall
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement =
                            Arrangement.SpaceBetween
                    ) {
                        CodecMetric(
                            "Sample rate",
                            codec.sampleRateLabel
                        )

                        CodecMetric(
                            "Bit depth",
                            codec.bitDepthLabel
                        )

                        CodecMetric(
                            "Channels",
                            codec.channelModeLabel
                        )
                    }

                    HorizontalDivider()

                    if (codec.isLdac) {

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    "Automatic restoration",
                                    style = MaterialTheme.typography.titleMedium
                                )

                                Text(
                                    "Apply saved quality on connection",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }

                            Switch(
                                checked = automatic,
                                onCheckedChange = onAutomatic,
                                enabled = !loading
                            )
                        }

                        HorizontalDivider()

                        Text(
                            "LDAC quality",
                            style = MaterialTheme.typography.titleMedium
                        )

                        LdacQuality.entries.forEach { quality ->

                            val selected = codec.quality == quality

                            OutlinedCard(
                                onClick = { onQuality(quality) },
                                enabled = !loading,
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.outlinedCardColors(
                                    containerColor = if (selected) {
                                        MaterialTheme.colorScheme
                                            .secondaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surface
                                    }
                                )
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment =
                                        Alignment.CenterVertically
                                ) {

                                    RadioButton(
                                        selected = selected,
                                        onClick = null
                                    )

                                    Spacer(Modifier.width(12.dp))

                                    Column {
                                        Text(
                                            quality.title,
                                            style = MaterialTheme
                                                .typography.titleMedium
                                        )

                                        Text(
                                            quality.description,
                                            style = MaterialTheme
                                                .typography.bodySmall
                                        )
                                    }
                                }
                            }
                        }

                    } else {
                        Text(
                            "Enable LDAC in your Bluetooth settings " +
                                    "to manage its quality preference."
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CodecMetric(
    label: String,
    value: String
) {
    Column {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall
        )

        Text(
            value,
            style = MaterialTheme.typography.titleMedium
        )
    }
}
