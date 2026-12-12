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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import com.ldacmanager.android.bluetooth.ChooserGate
import androidx.compose.runtime.*
import com.ldacmanager.android.ui.*
import com.ldacmanager.android.ui.theme.LDACManagerTheme
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import android.view.HapticFeedbackConstants

class MainActivity : ComponentActivity() {

    private val chooser = ChooserGate()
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
            viewModel.associationResult(result.resultCode == RESULT_OK)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        viewModel = ViewModelProvider(this)[
            MainViewModel::class.java
        ]

        enableEdgeToEdge()

        setContent {
            val repository = remember { UiPreferencesRepository(applicationContext) }
            var preferences by remember { mutableStateOf<UiPreferences?>(null) }
            LaunchedEffect(repository) { preferences = repository.load() }
            val settings = preferences ?: return@setContent
            LDACManagerTheme(settings.dark(isSystemInDarkTheme()), settings.dynamicColors, settings.pureBlack) {
                Pages(settings) { updated ->
                    preferences = updated
                    repository.save(updated)
                }
            }
        }
    }

    @Composable
    private fun Pages(settings: UiPreferences, update: (UiPreferences) -> Unit) {
        val state by viewModel.state.collectAsState()
        var page by rememberSaveable { mutableStateOf(Page.MAIN) }
        val holder = rememberSaveableStateHolder()
        val view = LocalView.current
        val host = remember { SnackbarHostState() }
        val back = { page = page.parent }
        var progress by remember { mutableFloatStateOf(0f) }
        PredictiveBackHandler(enabled = page != Page.MAIN) { events ->
            try {
                events.collect { progress = it.progress }
                back()
            } finally {
                progress = 0f
            }
        }

        fun feedback(changed: Boolean) {
            if (feedbackEnabled(settings.haptics, changed)) {
                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            }
        }
        val grant = { permissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT) }
        val appSettings = {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", packageName, null)))
        }
        val refresh = {
            if (viewModel.state.value.requestRefresh(viewModel::refresh)) feedback(true)
        }
        LaunchedEffect(page, state.message) {
            if (page == Page.SETTINGS || page == Page.PRIVACY) state.message?.let {
                host.showSnackbar(it, withDismissAction = true)
                viewModel.clearMessage()
            }
        }
        Box(Modifier.graphicsLayer {
            scaleX = 1f - progress * .04f
            scaleY = scaleX
            alpha = 1f - progress * .2f
        }) {
            holder.SaveableStateProvider(page.name) {
                when (page) {
                    Page.MAIN -> ManagerScreen(
                        state = state,
                        onPermission = grant,
                        onSettings = appSettings,
                        onRefresh = refresh,
                        onAssociate = { address ->
                            val request = chooser.begin()
                            viewModel.associate(address, chooser, request) { sender ->
                                if (lifecycle.currentState == Lifecycle.State.RESUMED &&
                                    !isFinishing && !isDestroyed
                                ) {
                                    associationLauncher.launch(
                                        IntentSenderRequest.Builder(sender).build()
                                    )
                                }
                            }
                        },
                        onQuality = { address, quality ->
                            val current = state.devices.firstOrNull { it.address == address }?.codec?.quality
                            viewModel.applyQuality(address, quality)
                            feedback(current != quality)
                        },
                        onAutomatic = { address, enabled ->
                            viewModel.setAutomatic(address, enabled)
                            feedback(true)
                        },
                        onOpenSettings = { page = Page.SETTINGS },
                        onDismissMessage = viewModel::clearMessage
                    )
                    Page.SETTINGS -> SettingsScreen(settings, state, {
                        update(it)
                        feedback(it.haptics && it != settings)
                    }, { page = it }, refresh, back, host)
                    Page.DIAGNOSTICS -> {
                        val logs by viewModel.logs.collectAsState()
                        DiagnosticsScreen(logs, back, viewModel::clearLogs)
                    }
                    Page.ABOUT -> AboutScreen(back, host)
                    Page.PRIVACY -> PrivacyScreen(state.hasBluetoothPermission, grant, appSettings, back, host)
                }
            }
        }
    }

    override fun onPause() {
        chooser.invalidate()
        super.onPause()
    }

    override fun onResume() {
        super.onResume()

        if (::viewModel.isInitialized) {
            viewModel.refresh()
        }
    }
}
