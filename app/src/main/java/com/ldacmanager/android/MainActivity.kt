package com.ldacmanager.android

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.ViewModelProvider
import androidx.compose.runtime.*
import com.ldacmanager.android.ui.MainViewModel
import com.ldacmanager.android.ui.ManagerScreen
import com.ldacmanager.android.ui.theme.LDACManagerTheme
import com.ldacmanager.android.ui.DiagnosticsScreen

class MainActivity : ComponentActivity() {

    private lateinit var viewModel: MainViewModel

    private val permissionLauncher =
        registerForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) { granted ->
            viewModel.permissionResult(granted)
        }

    private val associationLauncher =
        registerForActivityResult(
            ActivityResultContracts.StartIntentSenderForResult()
        ) { result ->
            if (!viewModel.checkPermission()) return@registerForActivityResult
            if (result.resultCode == RESULT_OK) {
                viewModel.showMessage("Device associated")
                viewModel.refreshChanged()
            } else {
                viewModel.showMessage("Association cancelled")
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        viewModel = ViewModelProvider(this)[
            MainViewModel::class.java
        ]

        enableEdgeToEdge()

        setContent {
            LDACManagerTheme {

                val state by viewModel.state.collectAsState()
                val logs by viewModel.logs.collectAsState()

                var showDiagnostics by remember {
                    mutableStateOf(false)
                }

                if (showDiagnostics) {

                    DiagnosticsScreen(
                        logs = logs,
                        onBack = {
                            showDiagnostics = false
                        },
                        onClear = viewModel::clearLogs
                    )

                } else {

                    ManagerScreen(
                        state = state,

                        onPermission = {
                            permissionLauncher.launch(
                                Manifest.permission.BLUETOOTH_CONNECT
                            )
                        },

                        onSettings = {
                            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.fromParts("package", packageName, null)))
                        },

                        onRefresh = viewModel::refresh,

                        onAssociate = { address ->
                            viewModel.associate(address) { sender ->
                                associationLauncher.launch(
                                    IntentSenderRequest.Builder(sender)
                                        .build()
                                )
                            }
                        },

                        onQuality = viewModel::applyQuality,

                        onAutomatic = viewModel::setAutomatic,

                        onDiagnostics = {
                            showDiagnostics = true
                        },

                        onDismissMessage = viewModel::clearMessage
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()

        if (::viewModel.isInitialized) {
            viewModel.refresh()
        }
    }
}
